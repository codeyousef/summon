package codes.yousef.summon.adaptive.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

/** Where a macro came from. */
@Serializable
enum class MacroSource {
    /** Compiled from a routine the engine detected. */
    ROUTINE,

    /** Compiled from a user's natural-language request. */
    REQUEST
}

/**
 * One step of a macro: a registered action with parameters.
 *
 * @property actionId Registered action id.
 * @property params Parameter values, validated against the action's schema.
 */
@Serializable
data class MacroStep(
    val actionId: String,
    val params: Map<String, JsonPrimitive> = emptyMap()
)

/**
 * A compiled, strictly typed shortcut that chains registered actions.
 * It contains no code: only references to developer-registered actions and validated values.
 *
 * @property schemaVersion Format version.
 * @property id Unique macro id.
 * @property label Button label.
 * @property slotId Slot the macro's button belongs to.
 * @property steps Actions to run in order.
 * @property source How it was created.
 */
@Serializable
data class MacroSpec(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val id: String,
    val label: String,
    val slotId: String,
    val steps: List<MacroStep>,
    val source: MacroSource
) {
    /** Id this macro uses as an item in adaptive slots and behavior events. */
    val itemId: String get() = MACRO_ITEM_PREFIX + id

    /** Format constants and item-id helpers. */
    companion object {
        /** The macro format this version reads and writes. */
        const val CURRENT_SCHEMA_VERSION: Int = 1

        /** Prefix distinguishing macro items from action items. */
        const val MACRO_ITEM_PREFIX: String = "macro:"

        /** True if [itemId] refers to a macro rather than an action. */
        fun isMacroItem(itemId: String): Boolean = itemId.startsWith(MACRO_ITEM_PREFIX)
    }
}
