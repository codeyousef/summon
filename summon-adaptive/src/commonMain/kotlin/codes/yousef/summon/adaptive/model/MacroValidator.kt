package codes.yousef.summon.adaptive.model

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Checks parameter values against an action's declared schema. */
object ParameterValidator {
    /** Problems with [values] for [specs]; empty when valid. */
    fun violations(specs: List<ParamSpec>, values: Map<String, JsonPrimitive>): List<String> {
        val declared = specs.associateBy { it.name }
        val unknown = (values.keys - declared.keys).map { "Unknown parameter '$it'" }
        val perSpec = specs.mapNotNull { spec ->
            val value = values[spec.name]
            when {
                value == null -> if (spec.required) "Missing parameter '${spec.name}'" else null
                else -> typeViolation(spec, value)
            }
        }
        return unknown + perSpec
    }

    private fun typeViolation(spec: ParamSpec, value: JsonPrimitive): String? {
        val name = spec.name
        return when (val type = spec.type) {
            is ParamType.Text ->
                if (!value.isString) "'$name' must be text"
                else if (value.content.length > type.maxLength) "'$name' exceeds ${type.maxLength} characters"
                else null
            is ParamType.Integer -> {
                val number = if (value.isString) null else value.longOrNull
                when {
                    number == null -> "'$name' must be a whole number"
                    type.min != null && number < type.min -> "'$name' must be at least ${type.min}"
                    type.max != null && number > type.max -> "'$name' must be at most ${type.max}"
                    else -> null
                }
            }
            is ParamType.Decimal -> {
                val number = if (value.isString) null else value.doubleOrNull
                when {
                    number == null || number.isNaN() || number.isInfinite() -> "'$name' must be a number"
                    type.min != null && number < type.min -> "'$name' must be at least ${type.min}"
                    type.max != null && number > type.max -> "'$name' must be at most ${type.max}"
                    else -> null
                }
            }
            ParamType.Flag -> if (value.isString || value.booleanOrNull == null) "'$name' must be true or false" else null
            is ParamType.Choice ->
                if (!value.isString || value.content !in type.options) "'$name' must be one of ${type.options}" else null
        }
    }
}

/** A reason a macro was rejected. */
sealed interface MacroViolation {
    /** Human-readable explanation. */
    val message: String

    /** The macro format is not supported. */
    data class UnsupportedVersion(
        /** The macro's schema version. */
        val version: Int
    ) : MacroViolation {
        override val message: String get() = "Unsupported macro schema version $version"
    }

    /** The macro has no steps, or more than allowed. */
    data class InvalidStepCount(
        /** Steps in the macro. */
        val count: Int,
        /** Allowed maximum. */
        val max: Int
    ) : MacroViolation {
        override val message: String get() = "A macro needs 1 to $max steps, found $count"
    }

    /** The label is blank or too long. */
    data class InvalidLabel(
        /** The rejected label. */
        val label: String
    ) : MacroViolation {
        override val message: String get() = "Macro label must be 1 to $MAX_LABEL_LENGTH characters"
    }

    /** A step references an action that is not registered. */
    data class UnknownAction(
        /** Zero-based step index. */
        val step: Int,
        /** The unknown action id. */
        val actionId: String
    ) : MacroViolation {
        override val message: String get() = "Step ${step + 1} uses unknown action '$actionId'"
    }

    /** The user lacks permissions for a step. */
    data class Forbidden(
        /** Zero-based step index. */
        val step: Int,
        /** The step's action. */
        val actionId: String,
        /** Permissions the user lacks. */
        val missing: Set<String>
    ) : MacroViolation {
        override val message: String get() = "Step ${step + 1} ('$actionId') requires $missing"
    }

    /** A step's parameters do not match the action's schema. */
    data class InvalidParameters(
        /** Zero-based step index. */
        val step: Int,
        /** The step's action. */
        val actionId: String,
        /** Each parameter problem. */
        val problems: List<String>
    ) : MacroViolation {
        override val message: String get() = "Step ${step + 1} ('$actionId'): ${problems.joinToString("; ")}"
    }
}

/** Longest allowed macro label. */
const val MAX_LABEL_LENGTH: Int = 48

/**
 * Gatekeeper every macro passes before it is saved or executed: supported schema, bounded step
 * count, registered actions only, the user's permissions for every step, and typed parameters.
 *
 * @param registry Actions macros may reference.
 * @param maxSteps Upper bound on chain length.
 */
class MacroValidator(private val registry: ActionRegistry, val maxSteps: Int = 10) {
    init {
        require(maxSteps > 0) { "maxSteps must be positive" }
    }

    /** All problems with [macro] for a user holding [permissions]; empty when valid. */
    fun violations(macro: MacroSpec, permissions: AdaptivePermissions): List<MacroViolation> {
        if (macro.schemaVersion != MacroSpec.CURRENT_SCHEMA_VERSION) {
            return listOf(MacroViolation.UnsupportedVersion(macro.schemaVersion))
        }
        val structural = buildList {
            if (macro.steps.isEmpty() || macro.steps.size > maxSteps) add(MacroViolation.InvalidStepCount(macro.steps.size, maxSteps))
            if (macro.label.isBlank() || macro.label.length > MAX_LABEL_LENGTH) add(MacroViolation.InvalidLabel(macro.label))
        }
        val steps = macro.steps.take(maxSteps).flatMapIndexed { index, step ->
            val action = registry[step.actionId]
                ?: return@flatMapIndexed listOf<MacroViolation>(MacroViolation.UnknownAction(index, step.actionId))
            buildList<MacroViolation> {
                val missing = permissions.missingFor(action.descriptor)
                if (missing.isNotEmpty()) add(MacroViolation.Forbidden(index, step.actionId, missing))
                val problems = ParameterValidator.violations(action.descriptor.parameters, step.params)
                if (problems.isNotEmpty()) add(MacroViolation.InvalidParameters(index, step.actionId, problems))
            }
        }
        return structural + steps
    }

    /** True when [macro] has no violations for [permissions]. */
    fun isValid(macro: MacroSpec, permissions: AdaptivePermissions): Boolean = violations(macro, permissions).isEmpty()
}
