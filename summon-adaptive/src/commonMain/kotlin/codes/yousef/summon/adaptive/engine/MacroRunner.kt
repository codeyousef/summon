package codes.yousef.summon.adaptive.engine

import codes.yousef.summon.adaptive.model.ActionInvocation
import codes.yousef.summon.adaptive.model.ActionRegistry
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.model.MacroSpec
import codes.yousef.summon.adaptive.model.MacroStep
import codes.yousef.summon.adaptive.model.MacroValidator
import codes.yousef.summon.adaptive.model.MacroViolation
import codes.yousef.summon.adaptive.model.ParameterValidator
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonPrimitive

/** Outcome of running an action or macro. */
sealed interface RunResult {
    /** Every step ran. */
    data object Completed : RunResult

    /** Validation failed; nothing ran. */
    data class Rejected(
        /** Why it was rejected. */
        val violations: List<MacroViolation>
    ) : RunResult

    /** Step [step] threw [error]; later steps did not run. */
    data class Failed(
        /** Zero-based index of the failing step. */
        val step: Int,
        /** What the step threw. */
        val error: Throwable
    ) : RunResult
}

/**
 * Executes actions and macros as plain Kotlin. Everything is re-validated against the current
 * registry and permissions immediately before it runs.
 */
class MacroRunner(private val registry: ActionRegistry, private val validator: MacroValidator) {
    /** Runs [macro]'s steps in order for a user holding [permissions]. */
    suspend fun run(macro: MacroSpec, permissions: AdaptivePermissions): RunResult {
        val violations = validator.violations(macro, permissions)
        if (violations.isNotEmpty()) return RunResult.Rejected(violations)
        return execute(macro.steps, macro.slotId)
    }

    /** Runs the single action [actionId] with [params]. */
    suspend fun runAction(
        actionId: String,
        params: Map<String, JsonPrimitive>,
        slotId: String?,
        permissions: AdaptivePermissions
    ): RunResult {
        val action = registry[actionId] ?: return RunResult.Rejected(listOf(MacroViolation.UnknownAction(0, actionId)))
        val missing = permissions.missingFor(action.descriptor)
        if (missing.isNotEmpty()) return RunResult.Rejected(listOf(MacroViolation.Forbidden(0, actionId, missing)))
        val problems = ParameterValidator.violations(action.descriptor.parameters, params)
        if (problems.isNotEmpty()) return RunResult.Rejected(listOf(MacroViolation.InvalidParameters(0, actionId, problems)))
        return execute(listOf(MacroStep(actionId, params)), slotId)
    }

    private suspend fun execute(steps: List<MacroStep>, slotId: String?): RunResult {
        steps.forEachIndexed { index, step ->
            val action = registry[step.actionId] ?: return RunResult.Rejected(listOf(MacroViolation.UnknownAction(index, step.actionId)))
            try {
                action.handler(ActionInvocation(step.actionId, step.params, slotId))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                return RunResult.Failed(index, error)
            }
        }
        return RunResult.Completed
    }
}
