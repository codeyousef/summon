package codes.yousef.summon.adaptive.engine

import kotlinx.serialization.Serializable

/**
 * Arrangement of one slot.
 *
 * @property visible Items shown directly, in order.
 * @property overflow Items in the overflow menu, in order.
 */
@Serializable
data class SlotLayout(val visible: List<String>, val overflow: List<String>)

/**
 * Hysteresis settings.
 *
 * @property cooldownMillis Minimum time between reorderings of a slot, unless the user navigates.
 * @property promotionMargin Fraction by which an overflow item must beat the weakest visible item.
 */
data class StabilityConfig(
    val cooldownMillis: Long = 30_000,
    val promotionMargin: Double = 0.2
) {
    init {
        require(cooldownMillis >= 0) { "cooldownMillis cannot be negative" }
        require(promotionMargin >= 0) { "promotionMargin cannot be negative" }
    }
}

/**
 * Protects muscle memory: turns raw scores into a slot layout that changes rarely and predictably.
 *
 * - Pinned items lead, in the user's order.
 * - Hidden items always go to overflow.
 * - Within the cooldown (and without a navigation) the visible order is frozen; only vacancies
 *   are filled.
 * - An overflow item replaces the weakest visible one only when it scores at least
 *   `1 + promotionMargin` times higher.
 */
class StabilityGuard(private val config: StabilityConfig = StabilityConfig()) {
    private class SlotMemory(val layout: SlotLayout, val changedAtMillis: Long, val navigationEpoch: Long)

    private val memory = mutableMapOf<String, SlotMemory>()

    /**
     * Arranges [scores] (item → score; every candidate the user may see) for [slotId].
     *
     * @param navigationEpoch Increments on each navigation; a change ends the cooldown.
     */
    fun arrange(
        slotId: String,
        scores: Map<String, Double>,
        maxVisible: Int,
        pinned: List<String>,
        hidden: Set<String>,
        nowMillis: Long,
        navigationEpoch: Long
    ): SlotLayout {
        require(maxVisible >= 0) { "maxVisible cannot be negative" }
        val ranked = scores.keys.sortedWith(compareByDescending<String> { scores.getValue(it) }.thenBy { it })
        val pins = pinned.filter { it in scores && it !in hidden }.distinct()
        val shownPins = pins.take(maxVisible)
        val free = maxVisible - shownPins.size
        val candidates = ranked.filter { it !in pins && it !in hidden }

        val previous = memory[slotId]
        val adaptive = if (previous == null) {
            candidates.take(free)
        } else {
            val frozen = config.cooldownMillis > 0 &&
                nowMillis - previous.changedAtMillis < config.cooldownMillis &&
                navigationEpoch == previous.navigationEpoch
            val kept = previous.layout.visible.filter { it in candidates }.take(free)
            val filled = kept + candidates.filter { it !in kept }.take(free - kept.size)
            if (frozen) filled else promote(filled, candidates, scores, free)
        }

        val visible = shownPins + adaptive
        val overflow = pins.drop(maxVisible) + candidates.filter { it !in adaptive } + ranked.filter { it in hidden }
        val layout = SlotLayout(visible, overflow)
        // Only visible changes restart the cooldown; overflow order follows scores freely.
        // A navigation is consumed once: later arrangements in the same epoch respect the cooldown.
        val changedAt = if (previous == null || previous.layout.visible != visible) nowMillis else previous.changedAtMillis
        memory[slotId] = SlotMemory(layout, changedAt, navigationEpoch)
        return layout
    }

    /** Treats [layout] as the current arrangement of [slotId], e.g. one rendered by the server. */
    fun seed(slotId: String, layout: SlotLayout, nowMillis: Long, navigationEpoch: Long) {
        memory[slotId] = SlotMemory(layout, nowMillis, navigationEpoch)
    }

    /** Forgets every slot's arrangement. */
    fun reset() = memory.clear()

    private fun promote(current: List<String>, candidates: List<String>, scores: Map<String, Double>, free: Int): List<String> {
        val visible = current.toMutableList()
        val waiting = candidates.filter { it !in visible }.toMutableList()
        while (waiting.isNotEmpty() && visible.size == free && visible.isNotEmpty()) {
            val weakest = visible.minWith(compareBy<String> { scores.getValue(it) }.thenByDescending { it })
            val challenger = waiting.first()
            if (scores.getValue(challenger) <= scores.getValue(weakest) * (1 + config.promotionMargin)) break
            visible[visible.indexOf(weakest)] = challenger
            waiting.removeAt(0)
            waiting.add(weakest)
            waiting.sortWith(compareByDescending<String> { scores.getValue(it) }.thenBy { it })
        }
        val position = current.withIndex().associate { it.value to it.index }
        return visible.sortedWith(
            compareByDescending<String> { scores.getValue(it) }.thenBy { position[it] ?: Int.MAX_VALUE }.thenBy { it }
        )
    }
}
