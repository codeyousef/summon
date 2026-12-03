package codes.yousef.summon.adaptive.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Declared type of an action parameter. Values are carried as JSON primitives. */
@Serializable
sealed interface ParamType {
    /** Free text up to [maxLength] characters. */
    @Serializable
    @SerialName("text")
    data class Text(
        /** Longest accepted value. */
        val maxLength: Int = 200
    ) : ParamType

    /** Whole number within the optional bounds. */
    @Serializable
    @SerialName("integer")
    data class Integer(
        /** Smallest accepted value, if bounded. */
        val min: Long? = null,
        /** Largest accepted value, if bounded. */
        val max: Long? = null
    ) : ParamType

    /** Decimal number within the optional bounds. */
    @Serializable
    @SerialName("decimal")
    data class Decimal(
        /** Smallest accepted value, if bounded. */
        val min: Double? = null,
        /** Largest accepted value, if bounded. */
        val max: Double? = null
    ) : ParamType

    /** True or false. */
    @Serializable
    @SerialName("flag")
    data object Flag : ParamType

    /** One of [options]. */
    @Serializable
    @SerialName("choice")
    data class Choice(
        /** Accepted values. */
        val options: List<String>
    ) : ParamType
}

/**
 * One parameter an action accepts.
 *
 * @property name Parameter name.
 * @property type Declared type.
 * @property required Whether callers must supply it.
 * @property description Human-readable meaning, shown to macro compilers.
 */
@Serializable
data class ParamSpec(
    val name: String,
    val type: ParamType,
    val required: Boolean = true,
    val description: String = ""
)

/**
 * Serializable description of a semantic action: everything except its handler.
 * This is what the UI ranks and what macro compilers see.
 *
 * @property id Unique, stable id (lowercase letters, digits, `.`, `_`, `-`).
 * @property label Short button label.
 * @property description What the action does.
 * @property tags Search and grouping tags.
 * @property requiredPermissions Permissions a user must hold to see or run it.
 * @property parameters Accepted parameters.
 */
@Serializable
data class ActionDescriptor(
    val id: String,
    val label: String,
    val description: String = "",
    val tags: Set<String> = emptySet(),
    val requiredPermissions: Set<String> = emptySet(),
    val parameters: List<ParamSpec> = emptyList()
) {
    init {
        require(isValidActionId(id)) { "Invalid action id '$id'" }
        require(label.isNotBlank()) { "Action '$id' needs a label" }
        require(parameters.map { it.name }.toSet().size == parameters.size) { "Action '$id' has duplicate parameters" }
    }
}

/** Values passed to an action handler. */
class ActionInvocation(
    /** The action being run. */
    val actionId: String,
    /** Validated parameter values. */
    val params: Map<String, JsonPrimitive>,
    /** Slot the action was launched from, if any. */
    val slotId: String?
) {
    /** Text parameter [name], or null. */
    fun string(name: String): String? = params[name]?.takeIf { it.isString }?.content

    /** Integer parameter [name], or null. */
    fun long(name: String): Long? = params[name]?.longOrNull

    /** Decimal parameter [name], or null. */
    fun double(name: String): Double? = params[name]?.doubleOrNull

    /** Flag parameter [name], or null. */
    fun boolean(name: String): Boolean? = params[name]?.booleanOrNull
}

/**
 * A registered action: its [descriptor] plus the developer's [handler].
 */
class AdaptiveAction(
    /** Serializable metadata. */
    val descriptor: ActionDescriptor,
    /** Runs the action with validated parameters. */
    val handler: suspend (ActionInvocation) -> Unit
) {
    /** Shortcut for [ActionDescriptor.id]. */
    val id: String get() = descriptor.id
}

/** Declares an [AdaptiveAction]. */
fun adaptiveAction(
    id: String,
    label: String,
    description: String = "",
    tags: Set<String> = emptySet(),
    requiredPermissions: Set<String> = emptySet(),
    parameters: List<ParamSpec> = emptyList(),
    handler: suspend (ActionInvocation) -> Unit
): AdaptiveAction = AdaptiveAction(
    ActionDescriptor(id, label, description, tags, requiredPermissions, parameters),
    handler
)

internal fun isValidActionId(id: String): Boolean =
    id.length in 1..64 && id.all { it in 'a'..'z' || it in '0'..'9' || it in "._-" }
