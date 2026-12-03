package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.engine.StabilityConfig
import codes.yousef.summon.adaptive.engine.StabilityGuard
import kotlin.test.Test
import kotlin.test.assertEquals

class StabilityGuardTest {
    private val guard = StabilityGuard(StabilityConfig(cooldownMillis = 30_000, promotionMargin = 0.2))

    private fun arrange(scores: Map<String, Double>, now: Long, nav: Long = 0, pinned: List<String> = emptyList(), hidden: Set<String> = emptySet()) =
        guard.arrange("toolbar", scores, maxVisible = 2, pinned = pinned, hidden = hidden, nowMillis = now, navigationEpoch = nav)

    @Test
    fun firstLayoutIsRankedByScore() {
        val layout = arrange(mapOf("a" to 1.0, "b" to 3.0, "c" to 2.0), now = 0)
        assertEquals(listOf("b", "c"), layout.visible)
        assertEquals(listOf("a"), layout.overflow)
    }

    @Test
    fun closeScoresNeverFlapEvenAfterCooldown() {
        arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to 8.0), now = 0)
        var now = 0L
        repeat(20) { round ->
            now += 31_000
            // c oscillates around b, but never by more than the 20% margin
            val c = if (round % 2 == 0) 10.5 else 8.5
            val layout = arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to c), now)
            assertEquals(setOf("a", "b"), layout.visible.toSet(), "round $round")
        }
    }

    @Test
    fun clearWinnerIsPromotedOnlyAfterCooldownOrNavigation() {
        arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to 1.0), now = 0)
        val frozen = arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to 50.0), now = 10_000)
        assertEquals(listOf("a", "b"), frozen.visible, "no reordering inside the cooldown")

        val navigated = arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to 50.0), now = 11_000, nav = 1)
        assertEquals(listOf("c", "a"), navigated.visible, "navigation ends the cooldown")
    }

    @Test
    fun visibleOrderIsFrozenInsideCooldown() {
        arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to 1.0), now = 0)
        val layout = arrange(mapOf("a" to 1.0, "b" to 20.0, "c" to 1.0), now = 5_000)
        assertEquals(listOf("a", "b"), layout.visible)
        val later = arrange(mapOf("a" to 1.0, "b" to 20.0, "c" to 1.0), now = 40_000)
        assertEquals(listOf("b", "a"), later.visible, "reorders once the cooldown has passed")
    }

    @Test
    fun overflowChurnDoesNotExtendTheCooldown() {
        arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to 1.0, "d" to 0.5), now = 0)
        // Overflow order flips every few seconds as clicks come in; visible items are unchanged.
        var now = 0L
        repeat(10) { round ->
            now += 4_000
            arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to if (round % 2 == 0) 1.0 else 0.2, "d" to 0.5), now)
        }
        val promoted = arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to 50.0, "d" to 0.5), now + 1_000)
        assertEquals(listOf("c", "a"), promoted.visible, "40 s after the last visible change, a clear winner is promoted")
    }

    @Test
    fun aNavigationIsConsumedOnce() {
        arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to 1.0), now = 0)
        arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to 1.0), now = 1_000, nav = 1)
        val later = arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to 50.0), now = 2_000, nav = 1)
        assertEquals(listOf("a", "b"), later.visible, "after the navigation's arrangement, the cooldown applies again")
    }

    @Test
    fun pinnedItemsLeadInUserOrderAndNeverMove() {
        val pins = listOf("c", "a")
        var now = 0L
        repeat(10) { round ->
            now += 31_000
            val scores = mapOf("a" to round.toDouble(), "b" to 100.0 - round, "c" to 0.0, "d" to 50.0)
            val layout = guard.arrange("toolbar", scores, maxVisible = 3, pinned = pins, hidden = emptySet(), nowMillis = now, navigationEpoch = round.toLong())
            assertEquals(pins, layout.visible.take(2), "round $round")
        }
    }

    @Test
    fun hiddenItemsAreForcedIntoOverflowEvenWhenTopRanked() {
        val layout = arrange(mapOf("a" to 100.0, "b" to 1.0, "c" to 0.5), now = 0, hidden = setOf("a"))
        assertEquals(listOf("b", "c"), layout.visible)
        assertEquals(listOf("a"), layout.overflow)
    }

    @Test
    fun vacanciesAreFilledEvenInsideCooldown() {
        arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to 1.0), now = 0)
        val layout = arrange(mapOf("a" to 10.0, "c" to 1.0), now = 1_000)
        assertEquals(listOf("a", "c"), layout.visible)
    }

    @Test
    fun seededLayoutIsKeptOnFirstArrangement() {
        guard.seed("toolbar", codes.yousef.summon.adaptive.engine.SlotLayout(listOf("c", "a"), listOf("b")), nowMillis = 0, navigationEpoch = 0)
        val layout = arrange(mapOf("a" to 10.0, "b" to 9.0, "c" to 1.0), now = 100)
        assertEquals(listOf("c", "a"), layout.visible)
    }
}
