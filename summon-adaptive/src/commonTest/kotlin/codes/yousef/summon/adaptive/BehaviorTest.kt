package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.behavior.AdaptiveContext
import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.behavior.BehaviorLog
import codes.yousef.summon.adaptive.engine.ContextualScorer
import codes.yousef.summon.adaptive.engine.ScoringConfig
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class BehaviorTest {
    @Test
    fun behaviorLogIsABoundedRingBuffer() {
        val log = BehaviorLog(capacity = 3)
        (1..5).forEach { log.append(click("a$it", it.toLong())) }
        assertEquals(listOf("a3", "a4", "a5"), log.events().map { it.itemId })
        log.replaceWith((1..10).map { click("b$it", it.toLong()) })
        assertEquals(listOf("b8", "b9", "b10"), log.events().map { it.itemId })
    }

    @Test
    fun defaultCapacityIsTwoThousand() {
        val log = BehaviorLog()
        repeat(2_500) { log.append(click("a", it.toLong())) }
        assertEquals(2_000, log.size)
    }

    @Test
    fun scopesMapToDistinctOpaqueKeys() {
        val keys = listOf(AdaptiveScope("acme", "ali"), AdaptiveScope("acm", "eali"), AdaptiveScope("acme.ali", "x"), AdaptiveScope("acme", "ali2"))
            .map { it.storageKey }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(keys.all { key -> key.length <= 128 && key.all { it.isLetterOrDigit() || it in "._-" } })
        assertTrue(AdaptiveScope("t".repeat(45), "u".repeat(45)).storageKey.length <= 128)
        assertTrue(AdaptiveScope("株".repeat(15), "u").storageKey.length <= 128)
        kotlin.test.assertFailsWith<IllegalArgumentException> { AdaptiveScope("株".repeat(16), "u") }
    }

    @Test
    fun contextHashesAreStableAndIgnoreAttributeOrder() {
        val a = AdaptiveContext("/invoices", mapOf("view" to "all", "team" to "ar"))
        val b = AdaptiveContext("/invoices", mapOf("team" to "ar", "view" to "all"))
        assertEquals(a.contextHash, b.contextHash)
        assertEquals(a.routeHash, AdaptiveContext("/invoices").routeHash)
        assertNotEquals(a.contextHash, AdaptiveContext("/invoices").contextHash)
        assertNotEquals(AdaptiveContext("ab", mapOf("c" to "")).contextHash, AdaptiveContext("a", mapOf("bc" to "")).contextHash)
    }

    @Test
    fun scoresDecayAndFavourTheCurrentContext() {
        val scorer = ContextualScorer(ScoringConfig(halfLifeMillis = 1_000, timeOfDayWeight = 0.0, explorationBonus = 0.0), TimeZone.UTC)
        val other = AdaptiveContext("/customers")
        val events = listOf(click("recent", 2_000), click("old", 1_000), click("elsewhere", 2_000, context = other))
        val scores = scorer.score(listOf("recent", "old", "elsewhere", "never"), events, invoicesContext, 2_000, emptyMap())
        assertEquals(2.0, scores.getValue("recent"), 1e-9, "a fresh click in the same context counts 1 + context weight")
        assertEquals(1.0, scores.getValue("old"), 1e-9, "one half-life halves the weight")
        assertEquals(1.0, scores.getValue("elsewhere"), 1e-9)
        assertEquals(0.0, scores.getValue("never"))
    }

    @Test
    fun newItemsGetABoundedDecayingExplorationBonus() {
        val scorer = ContextualScorer(ScoringConfig(explorationBonus = 0.5, explorationWindowMillis = 1_000), TimeZone.UTC)
        fun bonus(age: Long) = scorer.score(listOf("new"), emptyList(), invoicesContext, 10_000 + age, mapOf("new" to 10_000L)).getValue("new")
        assertEquals(0.5, bonus(0), 1e-9)
        assertEquals(0.25, bonus(500), 1e-9)
        assertEquals(0.0, bonus(1_000))
    }

    @Test
    fun clicksNearTheCurrentHourCountMore() {
        val scorer = ContextualScorer(ScoringConfig(halfLifeMillis = Long.MAX_VALUE / 4, contextMatchWeight = 0.0, routeMatchWeight = 0.0, timeOfDayWeight = 1.0, explorationBonus = 0.0), TimeZone.UTC)
        val hour = 3_600_000L
        val now = 10 * hour
        val scores = scorer.score(listOf("near", "far"), listOf(click("near", 9 * hour), click("far", 2 * hour)), invoicesContext, now, emptyMap())
        assertTrue(scores.getValue("near") > scores.getValue("far"))
    }
}
