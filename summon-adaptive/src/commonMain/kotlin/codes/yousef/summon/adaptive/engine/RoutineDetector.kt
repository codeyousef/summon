package codes.yousef.summon.adaptive.engine

import codes.yousef.summon.adaptive.behavior.ActionEvent

/**
 * A repeated sequence of actions worth offering as a one-click shortcut.
 *
 * @property steps Action ids in order.
 * @property occurrences How many times the sequence was performed.
 * @property slotId Slot where the sequence usually starts.
 */
data class RoutineCandidate(val steps: List<String>, val occurrences: Int, val slotId: String)

/**
 * Detection settings.
 *
 * @property minLength Shortest sequence considered.
 * @property maxLength Longest sequence considered.
 * @property minRepetitions Repetitions before a sequence is offered.
 * @property maxGapMillis Largest pause between steps of one session.
 */
data class RoutineConfig(
    val minLength: Int = 2,
    val maxLength: Int = 4,
    val minRepetitions: Int = 3,
    val maxGapMillis: Long = 60_000
) {
    init {
        require(minLength >= 2 && maxLength >= minLength) { "Routine lengths must satisfy 2 <= min <= max" }
        require(minRepetitions >= 2) { "minRepetitions must be at least 2" }
        require(maxGapMillis > 0) { "maxGapMillis must be positive" }
    }
}

/**
 * Finds repeated action sequences in recent behavior. Sessions are split at pauses longer than
 * [RoutineConfig.maxGapMillis]; occurrences are counted without overlap inside each session.
 * A sequence fully contained in a longer qualifying sequence that repeats as often is not
 * reported separately, even when that longer sequence was already saved or dismissed.
 */
class RoutineDetector(private val config: RoutineConfig = RoutineConfig()) {
    /**
     * Returns candidates, most valuable first.
     *
     * @param events Behavior events, oldest first.
     * @param excluded Sequences already saved or dismissed.
     * @param isEligible Filters items that may appear in a routine (e.g. excludes macros).
     */
    fun detect(
        events: List<ActionEvent>,
        excluded: Set<List<String>> = emptySet(),
        isEligible: (String) -> Boolean = { true }
    ): List<RoutineCandidate> {
        val sessions = sessions(events.filter { isEligible(it.itemId) })
        val counts = mutableMapOf<List<String>, Int>()
        val startSlots = mutableMapOf<List<String>, MutableMap<String, Int>>()
        for (session in sessions) {
            val ids = session.map { it.itemId }
            for (length in config.minLength..config.maxLength) {
                countNonOverlapping(ids, length).forEach { (sequence, starts) ->
                    counts[sequence] = (counts[sequence] ?: 0) + starts.size
                    val slots = startSlots.getOrPut(sequence) { mutableMapOf() }
                    starts.forEach { index -> slots[session[index].slotId] = (slots[session[index].slotId] ?: 0) + 1 }
                }
            }
        }
        val qualifying = counts.filter { (sequence, count) ->
            count >= config.minRepetitions && sequence.toSet().size > 1
        }
        return qualifying
            .filter { (sequence, count) ->
                sequence !in excluded &&
                    qualifying.none { (other, otherCount) -> other.size > sequence.size && otherCount >= count && other.containsRun(sequence) }
            }
            .map { (sequence, count) ->
                val slot = startSlots.getValue(sequence).entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).first().key
                RoutineCandidate(sequence, count, slot)
            }
            .sortedWith(
                compareByDescending<RoutineCandidate> { it.steps.size }
                    .thenByDescending { it.occurrences }
                    .thenBy { it.steps.joinToString("\u0000") }
            )
    }

    private fun sessions(events: List<ActionEvent>): List<List<ActionEvent>> {
        val result = mutableListOf<MutableList<ActionEvent>>()
        events.sortedBy { it.timestampMillis }.forEach { event ->
            val current = result.lastOrNull()
            if (current == null || event.timestampMillis - current.last().timestampMillis > config.maxGapMillis) {
                result += mutableListOf(event)
            } else {
                current += event
            }
        }
        return result
    }

    /** Start indexes of non-overlapping occurrences of every sequence of [length] in [ids]. */
    private fun countNonOverlapping(ids: List<String>, length: Int): Map<List<String>, List<Int>> {
        val nextFree = mutableMapOf<List<String>, Int>()
        val starts = mutableMapOf<List<String>, MutableList<Int>>()
        for (index in 0..ids.size - length) {
            val sequence = ids.subList(index, index + length)
            if (index >= (nextFree[sequence] ?: 0)) {
                val key = sequence.toList()
                starts.getOrPut(key) { mutableListOf() } += index
                nextFree[key] = index + length
            }
        }
        return starts
    }

    private fun List<String>.containsRun(run: List<String>): Boolean =
        (0..size - run.size).any { start -> run.indices.all { this[start + it] == run[it] } }
}
