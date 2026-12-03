package codes.yousef.summon.adaptive.hydration

import codes.yousef.summon.adaptive.engine.AdaptiveEngine
import codes.yousef.summon.hydration.PublicStateSlices

/**
 * Hydrates this engine from the adaptive slice embedded in the current document, if present.
 * Call before the first client composition, then [AdaptiveEngine.restore] local data.
 *
 * @return True when server state was found and applied.
 */
fun AdaptiveEngine.hydrateFromDocument(): Boolean {
    val state = PublicStateSlices.fromDocument().adaptive() ?: return false
    hydrate(state)
    return true
}
