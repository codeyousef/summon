package codes.yousef.summon.core.time

import codes.yousef.summon.effects.currentTimeMillis

/**
 * Wall-clock source in epoch milliseconds.
 *
 * Time-dependent policies (query staleness, adaptive decay, rate limits) take an [EpochClock]
 * instead of reading the platform clock directly so tests can drive time deterministically.
 */
fun interface EpochClock {
    /** Returns the current time in epoch milliseconds. */
    fun nowMillis(): Long

    /**
     * Platform wall clock. (Not the runtime's callback clock, which is intentionally frozen on
     * WASM because client callbacks never expire.)
     */
    companion object System : EpochClock {
        override fun nowMillis(): Long = currentTimeMillis()
    }
}

/**
 * Manually advanced clock for deterministic tests and simulations.
 *
 * @param startMillis Initial epoch milliseconds.
 */
class ManualEpochClock(startMillis: Long = 0L) : EpochClock {
    private var now = startMillis

    override fun nowMillis(): Long = now

    /** Moves the clock forward by [millis]. */
    fun advanceBy(millis: Long) {
        require(millis >= 0) { "A manual clock cannot move backwards" }
        now += millis
    }
}
