package codes.yousef.summon.adaptive.behavior

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

/**
 * One click on an adaptive item, logged without DOM selectors or raw context values.
 *
 * @property itemId Action id or macro item id.
 * @property slotId Slot it was clicked in.
 * @property contextHash [AdaptiveContext.contextHash] at click time.
 * @property routeHash [AdaptiveContext.routeHash] at click time.
 * @property timestampMillis Epoch millis.
 * @property params Parameters it ran with.
 */
@Serializable
data class ActionEvent(
    val itemId: String,
    val slotId: String,
    val contextHash: Long,
    val routeHash: Long,
    val timestampMillis: Long,
    val params: Map<String, JsonPrimitive> = emptyMap()
)

/**
 * Bounded, chronological log of [ActionEvent]s. Once [capacity] is reached the oldest event is
 * dropped, so storage never grows without bound.
 *
 * @param capacity Maximum retained events.
 */
class BehaviorLog(val capacity: Int = DEFAULT_CAPACITY) {
    private val buffer = arrayOfNulls<ActionEvent>(capacity)
    private var start = 0

    /** Number of retained events. */
    var size: Int = 0
        private set

    init {
        require(capacity > 0) { "capacity must be positive" }
    }

    /** Appends [event], evicting the oldest if full. */
    fun append(event: ActionEvent) {
        if (size == capacity) {
            buffer[start] = event
            start = (start + 1) % capacity
        } else {
            buffer[(start + size) % capacity] = event
            size += 1
        }
    }

    /** Retained events, oldest first. */
    fun events(): List<ActionEvent> = List(size) { buffer[(start + it) % capacity]!! }

    /** Replaces the contents with the newest [capacity] of [events]. */
    fun replaceWith(events: List<ActionEvent>) {
        buffer.fill(null)
        start = 0
        size = 0
        events.takeLast(capacity).forEach(::append)
    }

    /** Defaults for [BehaviorLog]. */
    companion object {
        /** Default retention. */
        const val DEFAULT_CAPACITY: Int = 2_000
    }
}
