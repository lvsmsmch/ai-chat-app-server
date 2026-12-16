package com.lvsmsmch.aichat.discover

import com.lvsmsmch.aichat.character.database.CharacterDbo
import com.lvsmsmch.aichat.utils.updaters.DiscoverRanking
import java.time.Instant
import kotlin.test.*

class DiscoverRankingTest {
    private val now = Instant.parse("2026-12-16T12:00:00Z")
    private val old = "2025-09-02T00:00:00Z"

    private fun c(
        id: String,
        messages: Int = 0,
        chats: Int = 0,
        trending: Float = 0f,
        createdAt: String = old,
        category: String = "movies_tv_shows",
    ) = CharacterDbo(
        id = id, createdAt = createdAt, authorId = "a", name = id, description = "", prompt = "",
        initialMessage = "", visibility = 0, category = category, tags = emptyList(),
        totalChats = chats, totalMessages = messages, trendingScore = trending,
    )

    @Test fun `characters without messages never outrank ones people talk to`() {
        val live = (1..20).map { c("live$it", messages = 3 + it, chats = 1) }
        val empty = (1..200).map { c("empty$it") }
        val ranking = DiscoverRanking(live + empty, emptyMap(), "2026-12-16", now.toEpochMilli())
        val popular = (live + empty).sortedByDescending(ranking::popularKey).take(20)
        assertTrue(popular.all { it.id.startsWith("live") }, popular.map { it.id }.toString())
        val trending = (live + empty).sortedByDescending(ranking::trendingKey).take(20)
        assertTrue(trending.all { it.id.startsWith("live") }, trending.map { it.id }.toString())
    }

    @Test fun `current activity lifts a character in trending`() {
        val classic = c("classic", messages = 5000, chats = 400)
        val hot = c("hot", messages = 300, chats = 40, trending = 0.2f)
        val ranking = DiscoverRanking(listOf(classic, hot), mapOf("hot" to 0.05), "2026-12-16", now.toEpochMilli())
        assertEquals("hot", listOf(classic, hot).maxBy(ranking::trendingKey).id)
        assertEquals("classic", listOf(classic, hot).maxBy(ranking::popularKey).id)
    }

    @Test fun `newcomers are sprinkled after the head instead of forming a wall`() {
        val base = (1..30).map { c("p$it", messages = 100 - it) }
        val fresh = (1..10).map { c("n$it", createdAt = "2026-12-10T00:00:00Z") }
        val mixed = DiscoverRanking.sprinkle(base + fresh, fresh, startAt = 5, every = 6)
        assertEquals(40, mixed.size)
        assertEquals(mixed.map { it.id }.toSet().size, mixed.size)
        assertEquals((1..5).map { "p$it" }, mixed.take(5).map { it.id })
        val newcomerSlots = mixed.withIndex().filter { it.value.id.startsWith("n") }.map { it.index }
        assertEquals(listOf(5, 11, 17, 23, 29), newcomerSlots.take(5))
    }

    @Test fun `only recent characters count as newcomers`() {
        val ranking = DiscoverRanking(emptyList(), emptyMap(), "2026-12-16", now.toEpochMilli())
        assertTrue(ranking.isNewcomer(c("x", createdAt = "2026-12-01T00:00:00Z")))
        assertFalse(ranking.isNewcomer(c("y", createdAt = "2026-11-01T00:00:00Z")))
        assertFalse(ranking.isNewcomer(c("z", createdAt = "garbage")))
    }
}
