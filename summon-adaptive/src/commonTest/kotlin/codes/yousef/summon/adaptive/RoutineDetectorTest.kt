package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.engine.RoutineDetector
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoutineDetectorTest {
    private val detector = RoutineDetector()
    private val routine = listOf("filter.overdue", "sort.highest", "export.csv")

    private fun repetitions(count: Int, gapBetweenRuns: Long = 5_000) = buildList {
        var t = 0L
        repeat(count) {
            routine.forEach { add(click(it, t)); t += 2_000 }
            t += gapBetweenRuns
        }
    }

    @Test
    fun threeStepRoutineIsDetectedAfterThreeRepetitions() {
        assertTrue(detector.detect(repetitions(2)).isEmpty(), "two repetitions are not enough")
        val candidates = detector.detect(repetitions(3))
        assertEquals(routine, candidates.single().steps, "sub-sequences of the routine are not reported separately")
        assertEquals(3, candidates.single().occurrences)
        assertEquals("toolbar", candidates.single().slotId)
    }

    @Test
    fun repetitionsAcrossSessionsCountButStepsAcrossAGapDoNot() {
        val acrossSessions = repetitions(3, gapBetweenRuns = 10 * 60_000)
        assertEquals(routine, detector.detect(acrossSessions).single().steps)

        val split = buildList {
            var t = 0L
            repeat(3) {
                add(click("filter.overdue", t)); t += 2_000
                add(click("sort.highest", t)); t += 90_000
                add(click("export.csv", t)); t += 5 * 60_000
            }
        }
        assertEquals(listOf(listOf("filter.overdue", "sort.highest")), detector.detect(split).map { it.steps })
    }

    @Test
    fun savedOrDismissedRoutinesAndSingleActionRepeatsAreIgnored() {
        assertTrue(detector.detect(repetitions(3), excluded = setOf(routine)).none { it.steps == routine })
        val mashing = (0 until 9).map { click("print", it * 1_000L) }
        assertTrue(detector.detect(mashing).isEmpty())
    }

    @Test
    fun ineligibleItemsAreSkipped() {
        val events = repetitions(3).flatMap { listOf(it, click("macro:x", it.timestampMillis + 1)) }
        val candidates = detector.detect(events) { !it.startsWith("macro:") }
        assertEquals(routine, candidates.first().steps)
    }

    @Test
    fun detectionIsDeterministicRegardlessOfInputOrder() {
        val events = repetitions(4)
        assertEquals(detector.detect(events), detector.detect(events.shuffled(kotlin.random.Random(7))))
    }
}

class RoutineDetectorExclusionTest {
    @Test
    fun partsOfADismissedRoutineAreNotSuggestedInstead() {
        val routine = listOf("filter.overdue", "sort.highest", "export.csv")
        var t = 0L
        val events = buildList { repeat(3) { routine.forEach { add(click(it, t)); t += 2_000 } } }
        assertTrue(RoutineDetector().detect(events, excluded = setOf(routine)).isEmpty())
    }
}
