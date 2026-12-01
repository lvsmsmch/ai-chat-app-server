package com.lvsmsmch.aichat.analytics

import java.time.Instant
import kotlin.test.*

class ProductAnalyticsTest {
    private val now = Instant.parse("2026-12-01T10:00:00Z")
    private fun event(properties: Map<String,String> = emptyMap()) = ProductEvent("id", "screen_view", now.toString(), properties=properties)
    @Test fun `search can be attributed without accepting a forged user identity`() {
        assertTrue(AnalyticsPolicy.valid(event(mapOf("query" to "Lara", "result_count" to "1")),now))
        assertFalse(AnalyticsPolicy.valid(event(mapOf("user_id" to "someone-else")),now))
        assertFalse(AnalyticsPolicy.valid(event(mapOf("password" to "private")),now))
        assertFalse(AnalyticsPolicy.valid(event(mapOf("message_text" to "private")),now))
    }
    @Test fun `bad timestamps and oversized events are rejected`() {
        assertFalse(AnalyticsPolicy.valid(event().copy(occurredAt="invalid"),now))
        assertFalse(AnalyticsPolicy.valid(event().copy(occurredAt=now.minusSeconds(15*86400L).toString()),now))
        assertFalse(AnalyticsPolicy.valid(event().copy(occurredAt=now.plusSeconds(301).toString()),now))
        assertFalse(AnalyticsPolicy.valid(event(mapOf("query" to "x".repeat(301))),now))
    }
    @Test fun `Google test ranges are labelled without treating every account as a bot`() {
        assertTrue(AnalyticsPolicy.googleTest("66.249.1.2"))
        assertFalse(AnalyticsPolicy.googleTest("166.249.1.2"))
    }
    @Test fun `a small clique cannot produce a global ranking`() {
        assertTrue(BalancedPopularity.scores((1..19).map { BalancedPopularity.Signal("u$it","pushed") }).isEmpty())
    }
    @Test fun `repeated activity never creates additional votes`() {
        val crowd = (1..20).map { BalancedPopularity.Signal("u$it", "shared") }
        val baseline = BalancedPopularity.scores(crowd)
        assertEquals(baseline, BalancedPopularity.scores(crowd + List(10000) { crowd.first() }))
    }
    @Test fun `one person's many interests share a single vote budget`() {
        val many = (1..100).flatMap { item -> (1..20).map { user -> BalancedPopularity.Signal("u$user","song$item") } }
        val scores = BalancedPopularity.scores(many)
        assertEquals(1.0, scores.values.sum(),0.00001)
        assertEquals(0.01, scores.getValue("song1"),0.00001)
    }
    @Test fun `an entity needs independent supporters as well as a large audience`() {
        val signals = (1..20).map { BalancedPopularity.Signal("u$it","different$it") } +
            (1..4).map { BalancedPopularity.Signal("u$it","pushed") }
        assertFalse("pushed" in BalancedPopularity.scores(signals))
    }
    @Test fun `cold start is stable and has no insertion-order preference`() {
        assertEquals(BalancedPopularity.prior("day:item"),BalancedPopularity.prior("day:item"))
        val values=(1..200).map { BalancedPopularity.prior("day:item$it") }
        assertTrue(values.all { it in 0.0..1.0 })
        assertTrue(values.count { it<0.5 } in 70..130)
    }
}
