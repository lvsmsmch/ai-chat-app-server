package com.lvsmsmch.aichat.utils.updaters

import com.lvsmsmch.aichat.analytics.BalancedPopularity
import com.lvsmsmch.aichat.character.database.CharacterDbo
import kotlin.math.ln

/**
 * Порядок персонажей в подборках главной (16.12).
 *
 * С 01.12 списки сортировались по «дневному хэшу + 0,15 × популярность»:
 * хэш давал до 1,0 балла, а популярность — сотые доли, поэтому Trending,
 * Most popular и ленты категорий на All были почти случайными, и наверх
 * попадали персонажи без единого сообщения.
 *
 * Теперь вес у настоящей активности:
 * - [popularity] — за всё время: сообщения и чаты в логарифме (один
 *   персонаж с тысячами сообщений не забивает шкалу остальным);
 * - [trend] — сейчас: доли уникальных людей за 30 дней ([BalancedPopularity])
 *   и недельный trending_score;
 * - дневной джиттер (до [JITTER]) тасует близких по весу, но не поднимает
 *   пустых над живыми;
 * - новичков (до [NEWCOMER_DAYS] дней) подмешивает [sprinkle] — по одному на
 *   несколько мест после «головы», чтобы у них был шанс набрать аудиторию.
 */
class DiscoverRanking(
    characters: List<CharacterDbo>,
    private val balanced: Map<String, Double>,
    private val day: String,
    nowMillis: Long = System.currentTimeMillis(),
) {
    private val maxMessages = characters.maxOfOrNull { it.totalMessages }?.coerceAtLeast(1) ?: 1
    private val maxChats = characters.maxOfOrNull { it.totalChats }?.coerceAtLeast(1) ?: 1
    private val maxTrending = characters.maxOfOrNull { it.trendingScore }?.takeIf { it > 0f } ?: 1f
    private val maxBalanced = balanced.values.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0
    private val newcomerCutoff = nowMillis - NEWCOMER_DAYS * 86_400_000L

    private fun logShare(value: Int, max: Int): Double =
        if (value <= 0) 0.0 else ln(1.0 + value) / ln(1.0 + max)

    /** Популярность за всё время, 0…1. */
    fun popularity(c: CharacterDbo): Double =
        0.6 * logShare(c.totalMessages, maxMessages) + 0.4 * logShare(c.totalChats, maxChats)

    /** Активность сейчас, 0…1. */
    fun trend(c: CharacterDbo): Double =
        0.6 * ((balanced[c.id] ?: 0.0) / maxBalanced) + 0.4 * (c.trendingScore / maxTrending).toDouble()

    private fun jitter(salt: String, c: CharacterDbo): Double =
        JITTER * BalancedPopularity.prior("$salt:$day:${c.id}")

    fun popularKey(c: CharacterDbo): Double = 0.85 * popularity(c) + 0.15 * trend(c) + jitter("pop", c)

    fun trendingKey(c: CharacterDbo): Double = 0.65 * trend(c) + 0.35 * popularity(c) + jitter("trend", c)

    /** Ленты категорий на All: и «сейчас», и «за всё время». */
    fun categoryKey(c: CharacterDbo): Double = 0.55 * popularity(c) + 0.45 * trend(c) + jitter("cat", c)

    fun isNewcomer(c: CharacterDbo): Boolean =
        runCatching { java.time.Instant.parse(c.createdAt).toEpochMilli() >= newcomerCutoff }.getOrDefault(false)

    /** Новички в случайном (на день) порядке — у всех равный шанс. */
    fun newcomers(characters: List<CharacterDbo>): List<CharacterDbo> =
        characters.filter(::isNewcomer).sortedByDescending { BalancedPopularity.prior("new:$day:${it.id}") }

    companion object {
        const val JITTER = 0.08
        const val NEWCOMER_DAYS = 21L

        /**
         * Вставляет [extra] в [base]: первое — на место [startAt] (с нуля),
         * дальше через каждые [every]. Голова до [startAt] остаётся за самыми
         * сильными. Дубли из [base] убираются, длина — как у [base].
         */
        fun sprinkle(
            base: List<CharacterDbo>,
            extra: List<CharacterDbo>,
            startAt: Int,
            every: Int,
        ): List<CharacterDbo> {
            if (extra.isEmpty() || base.size <= startAt) return base
            val extraIds = extra.mapTo(HashSet()) { it.id }
            val queue = ArrayDeque(extra)
            val headIds = base.take(startAt).mapTo(HashSet()) { it.id }
            val rest = ArrayDeque(base.filter { it.id !in extraIds || it.id in headIds })
            val out = ArrayList<CharacterDbo>(base.size)
            val seen = HashSet<String>()
            while (out.size < base.size && (rest.isNotEmpty() || queue.isNotEmpty())) {
                val slot = out.size
                val newcomerSlot = slot >= startAt && (slot - startAt) % every == 0
                val next = if (newcomerSlot && queue.isNotEmpty()) queue.removeFirst()
                    else if (rest.isNotEmpty()) rest.removeFirst()
                    else queue.removeFirst()
                if (seen.add(next.id)) out.add(next)
            }
            return out
        }
    }
}
