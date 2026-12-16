package com.lvsmsmch.aichat.utils.updaters

import com.lvsmsmch.aichat.cache.database.DEFAULT_DISCOVER_CACHE_ID
import com.lvsmsmch.aichat.cache.database.DiscoverSectionDbo
import com.lvsmsmch.aichat.cache.database.DiscoverSectionsCacheRepository
import com.lvsmsmch.aichat.cache.database.UserRecommendationsCacheRepository
import com.lvsmsmch.aichat.character.database.CharacterCategory
import com.lvsmsmch.aichat.character.database.CharacterDbo
import com.lvsmsmch.aichat.character.database.CharacterRepository
import com.lvsmsmch.aichat.user.database.UserRepository
import com.lvsmsmch.aichat.utils.logger
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Кэш Discover на юзера + дефолтный набор новорегов ("__default").
 *
 * Что лежит в кэше:
 * 1) ПОЛНЫЕ списки вкладок — [MAIN_LIST_SIZE] персонажей в каждом:
 *    most_popular (всего времени, totalChats), trending (сейчас,
 *    trendingScore), for_you (персонализация по истории чатов; без истории —
 *    микс trending+popular). Первые [HEAD_SIZE] позиций этих трёх списков НЕ
 *    пересекаются между собой; дальше дубли допустимы.
 * 2) Секции вкладки All — ключи с префиксом [ALL_PREFIX], по
 *    [ALL_SECTION_SIZE] персонажа: три главные + категории. Внутри экрана All
 *    ВСЕ персонажи уникальны (сначала most_popular, потом trending, for_you,
 *    затем категории). Most popular тут не статичен: 4 случайных из топ-20.
 */
fun configureDiscoverSectionsUpdater(
    databaseScope: CoroutineScope,
    userRepository: UserRepository,
    characterRepository: CharacterRepository,
    userCacheRepository: UserRecommendationsCacheRepository,
    discoverSectionsRepository: DiscoverSectionsCacheRepository,
    updateIntervalMinutes: Long = 20,
): Job {
    val parentJob = SupervisorJob()
    val updaterScope = CoroutineScope(databaseScope.coroutineContext + parentJob)

    updaterScope.launch {
        while (isActive) {
            try {
                logger.info("Discover sections: rebuild started")
                val all = characterRepository.getAllPublicCharacters()
                val scores = balancedCharacterPopularity()
                val day = java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString()
                // 16.12: порядок — по настоящей активности, случайность только
                // тасует близких; новички вкраплены, а не стоят стеной (см. DiscoverRanking)
                val ranking = DiscoverRanking(all, scores, day)
                // Новичков вкрапляем не здесь, а в момент сборки ленты — ПОСЛЕ
                // того, как из пула выкинуты уже показанные выше персонажи.
                // Иначе (так было до вечера 16.12) сильная голова категории
                // уходила в Most popular/Trending, и вкрапленные на 5-е, 11-е,
                // 17-е места новички с нулём сообщений всплывали в самый верх
                val newcomers = ranking.newcomers(all)
                val popularPool = all.sortedByDescending(ranking::popularKey)
                val trendingPool = all.sortedByDescending(ranking::trendingKey)
                val mixedPool = interleave(trendingPool, popularPool)
                val newcomersByCategory = newcomers.groupBy { it.category }
                val byCategory = all.sortedByDescending(ranking::categoryKey)
                    .groupBy { it.category }

                // personalized = есть настоящие рекомендации; иначе секцию For you
                // не отдаём вовсе — она появится, когда наберётся история чатов
                fun buildFor(
                    personalPool: List<CharacterDbo>,
                    personalized: Boolean,
                ): List<DiscoverSectionDbo> =
                    (buildMainLists(personalPool, trendingPool, popularPool, newcomers) +
                        buildAllScreen(
                            personalPool, trendingPool, popularPool, byCategory,
                            newcomers, newcomersByCategory,
                        ))
                        .filterNot { !personalized && it.key.removePrefix(ALL_PREFIX) == KEY_FOR_YOU }

                discoverSectionsRepository.upsert(
                    DEFAULT_DISCOVER_CACHE_ID,
                    buildFor(mixedPool, personalized = false),
                )

                val byId = all.associateBy { it.id }
                var updated = 0
                val monthAgo = com.lvsmsmch.aichat.utils.UtcTimestamp.now().subtractDays(30)
                userRepository.getActiveUsersSince(monthAgo).chunked(50).forEach { batch ->
                    batch.forEach { user ->
                        val recommended = userCacheRepository.getCachedRecommendations(user.id)
                            .mapNotNull { byId[it] }
                        val personalPool = recommended.ifEmpty { mixedPool }
                        discoverSectionsRepository.upsert(
                            user.id,
                            buildFor(personalPool, personalized = recommended.isNotEmpty()),
                        )
                        updated++
                    }
                    delay(50)
                }
                logger.info("Discover sections: rebuilt for $updated users + default")
                delay(TimeUnit.MINUTES.toMillis(updateIntervalMinutes))
            } catch (e: CancellationException) {
                logger.debug("Discover sections updater cancelled")
                break
            } catch (e: Throwable) {
                // Throwable, а не Exception: 16.12 OutOfMemoryError при старте
                // убил этот цикл молча, и главная не пересчитывалась до рестарта
                logger.error("Discover sections updater error: ${e.message}", e)
                delay(TimeUnit.MINUTES.toMillis(10))
            }
        }
    }

    return parentJob
}

const val ALL_PREFIX = "all:"
const val KEY_FOR_YOU = "for_you"
const val KEY_TRENDING = "trending"
const val KEY_MOST_POPULAR = "most_popular"

private const val MAIN_LIST_SIZE = 200
private const val HEAD_SIZE = 10
private const val ALL_SECTION_SIZE = 20
/** Первые позиции секции All — их видно без прокрутки ленты, повторов между секциями тут нет. */
private const val ALL_SECTION_HEAD = 5
private const val POPULAR_RANDOM_POOL = 40
private const val MIN_CATEGORY_CHARACTERS = 3
/** Первый новичок в ленте — на 6-м месте, дальше каждый 6-й (16.12). */
private const val NEWCOMER_START = 5
private const val NEWCOMER_EVERY = 6

/** Полные списки вкладок: первые HEAD_SIZE не пересекаются между тремя. */
/** Новички — через [NEWCOMER_EVERY] мест начиная с [NEWCOMER_START]; см. DiscoverRanking.sprinkle. */
private fun withNewcomers(pool: List<CharacterDbo>, newcomers: List<CharacterDbo>): List<CharacterDbo> =
    if (newcomers.isEmpty()) pool
    else DiscoverRanking.sprinkle(pool, newcomers, startAt = NEWCOMER_START, every = NEWCOMER_EVERY)

private fun buildMainLists(
    forYouPool: List<CharacterDbo>,
    trendingPool: List<CharacterDbo>,
    popularPool: List<CharacterDbo>,
    newcomers: List<CharacterDbo>,
): List<DiscoverSectionDbo> {
    val usedHeads = mutableSetOf<String>()

    fun buildOne(
        key: String,
        pool: List<CharacterDbo>,
        extra: List<CharacterDbo> = emptyList(),
    ): DiscoverSectionDbo {
        val head = withNewcomers(
            pool.filter { it.id !in usedHeads },
            extra.filter { it.id !in usedHeads },
        ).take(HEAD_SIZE)
        usedHeads += head.map { it.id }
        val inSection = head.map { it.id }.toMutableSet()
        val tail = withNewcomers(pool, extra).asSequence()
            .filter { inSection.add(it.id) }
            .take(MAIN_LIST_SIZE - head.size)
            .toList()
        return DiscoverSectionDbo(key, (head + tail).map { it.id })
    }

    // Порядок = приоритет на непересекающиеся головы
    return listOf(
        buildOne(KEY_MOST_POPULAR, popularPool),
        buildOne(KEY_TRENDING, trendingPool, newcomers),
        buildOne(KEY_FOR_YOU, forYouPool),
    )
}

/**
 * Секции экрана All — ленты по [ALL_SECTION_SIZE]. Сначала в ленту идут
 * персонажи, которых на экране ещё не было; уже показанные — только в хвост,
 * когда в пуле не хватает новых (малые категории), и не те, что стоят в
 * голове другой секции. Первые [ALL_SECTION_HEAD] у всех секций разные.
 */
private fun buildAllScreen(
    forYouPool: List<CharacterDbo>,
    trendingPool: List<CharacterDbo>,
    popularPool: List<CharacterDbo>,
    byCategory: Map<String, List<CharacterDbo>>,
    newcomers: List<CharacterDbo>,
    newcomersByCategory: Map<String, List<CharacterDbo>>,
): List<DiscoverSectionDbo> {
    val used = mutableSetOf<String>()
    val heads = mutableSetOf<String>()

    fun pick(pool: List<CharacterDbo>, extra: List<CharacterDbo> = emptyList()): List<String> {
        val fresh = withNewcomers(
            pool.filter { it.id !in used },
            extra.filter { it.id !in used },
        ).map { it.id }.distinct()
        val repeats = pool.map { it.id }.distinct().filter { it in used && it !in heads }
        val picked = (fresh + repeats).take(ALL_SECTION_SIZE)
        used += picked
        heads += picked.take(ALL_SECTION_HEAD)
        return picked
    }

    val sections = mutableListOf<DiscoverSectionDbo>()
    // Most popular не статичен: случайные из топ-40 по чатам
    sections += DiscoverSectionDbo(
        ALL_PREFIX + KEY_MOST_POPULAR,
        pick(popularPool.take(POPULAR_RANDOM_POOL).shuffled(Random.Default)),
    )
    sections += DiscoverSectionDbo(ALL_PREFIX + KEY_TRENDING, pick(trendingPool, newcomers))
    sections += DiscoverSectionDbo(ALL_PREFIX + KEY_FOR_YOU, pick(forYouPool))

    // Категории — тоже лентами, новые персонажи вперёд уже показанных
    CharacterCategory.entries.forEach { category ->
        val pool = byCategory[category.code].orEmpty()
        if (pool.size < MIN_CATEGORY_CHARACTERS) return@forEach
        val ids = pick(pool, newcomersByCategory[category.code].orEmpty())
        if (ids.isNotEmpty()) sections += DiscoverSectionDbo(ALL_PREFIX + category.code, ids)
    }
    return sections
}

private fun interleave(a: List<CharacterDbo>, b: List<CharacterDbo>): List<CharacterDbo> {
    val seen = mutableSetOf<String>()
    val out = ArrayList<CharacterDbo>(a.size + b.size)
    for (i in 0 until maxOf(a.size, b.size)) {
        a.getOrNull(i)?.let { if (seen.add(it.id)) out.add(it) }
        b.getOrNull(i)?.let { if (seen.add(it.id)) out.add(it) }
    }
    return out
}

/** User-authored messages only; one vote budget per person across all characters. */
private suspend fun balancedCharacterPopularity(): Map<String, Double> = com.lvsmsmch.aichat.db.Db.dbQuery {
    val conn = org.jetbrains.exposed.sql.transactions.TransactionManager.current().connection.connection as java.sql.Connection
    val signals = conn.prepareStatement("""
        SELECT c.user_id, ch.character_id, least(count(*),3) weight
        FROM chats c JOIN messages m ON m.chat_id=c.id AND m.is_sent_by_user
        CROSS JOIN LATERAL jsonb_array_elements_text(c.character_ids::jsonb) ch(character_id)
        JOIN users u ON u.id=c.user_id
        WHERE m.created_at>=? AND lower(u.username) NOT IN ('alex_writes','nyra','lvsmsmch')
        AND NOT EXISTS(SELECT 1 FROM analytics_events ae WHERE ae.user_id=u.id AND ae.is_test)
        AND EXISTS(SELECT 1 FROM sessions se WHERE se.user_id=u.id)
        AND NOT EXISTS(SELECT 1 FROM sessions se WHERE se.user_id=u.id AND se.ip_address ~ '^(66\.249\.|74\.125\.|64\.233\.)')
        GROUP BY 1,2
    """.trimIndent()).use { statement ->
        statement.setString(1, java.time.Instant.now().minusSeconds(30 * 86400L).toString())
        statement.executeQuery().use { rs -> buildList {
            while (rs.next()) add(com.lvsmsmch.aichat.analytics.BalancedPopularity.Signal(rs.getString(1),rs.getString(2),rs.getDouble(3)))
        } }
    }
    com.lvsmsmch.aichat.analytics.BalancedPopularity.scores(signals)
}
