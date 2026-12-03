package codes.yousef.summon.adaptive.hydration

import codes.yousef.summon.adaptive.behavior.AdaptivePreferences
import codes.yousef.summon.adaptive.engine.SlotLayout
import codes.yousef.summon.hydration.PublicStateSlices
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Server-computed adaptive layouts plus the user's choices, embedded for zero-shift hydration.
 *
 * @property layouts Layout per slot id.
 * @property preferences Pins, hidden items, and macros.
 */
@Serializable
data class AdaptiveHydrationState(
    val layouts: Map<String, SlotLayout>,
    val preferences: AdaptivePreferences
)

/** Name of the public-state slice that carries [AdaptiveHydrationState]. */
const val ADAPTIVE_STATE_SLICE: String = "adaptive"

private val hydrationJson = Json { ignoreUnknownKeys = true }

/** Adds [state] to the public hydration slices. */
fun PublicStateSlices.withAdaptive(state: AdaptiveHydrationState): PublicStateSlices =
    with(ADAPTIVE_STATE_SLICE, hydrationJson.encodeToJsonElement(AdaptiveHydrationState.serializer(), state))

/** The adaptive state carried in the public hydration slices, if present and well formed. */
fun PublicStateSlices.adaptive(): AdaptiveHydrationState? = get(ADAPTIVE_STATE_SLICE)?.let {
    runCatching { hydrationJson.decodeFromJsonElement(AdaptiveHydrationState.serializer(), it) }.getOrNull()
}
