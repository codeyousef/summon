package codes.yousef.summon.adaptive.compiler

import codes.yousef.summon.core.time.EpochClock

/**
 * Fixed-window rate limiter keyed by caller (e.g. tenant and user).
 *
 * @param limit Requests allowed per window.
 * @param windowMillis Window length.
 * @param clock Time source.
 */
class FixedWindowRateLimiter(
    private val limit: Int = 20,
    private val windowMillis: Long = 24 * 60 * 60 * 1000L,
    private val clock: EpochClock = EpochClock.System
) {
    private class Window(val startMillis: Long, var used: Int)

    private val windows = mutableMapOf<String, Window>()

    init {
        require(limit > 0 && windowMillis > 0) { "limit and windowMillis must be positive" }
    }

    /** Consumes one request for [key]; returns false when the window's budget is spent. */
    fun tryAcquire(key: String): Boolean {
        val now = clock.nowMillis()
        val window = windows[key]?.takeIf { now - it.startMillis < windowMillis } ?: Window(now, 0).also { windows[key] = it }
        if (window.used >= limit) return false
        window.used += 1
        return true
    }

    /** Requests [key] may still make in the current window. */
    fun remaining(key: String): Int {
        val window = windows[key]?.takeIf { clock.nowMillis() - it.startMillis < windowMillis } ?: return limit
        return limit - window.used
    }
}
