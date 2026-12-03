package codes.yousef.summon.adaptive.compiler

import codes.yousef.summon.adaptive.model.ActionDescriptor
import codes.yousef.summon.adaptive.model.MAX_LABEL_LENGTH
import codes.yousef.summon.adaptive.model.MacroStep

/**
 * Always-available compiler that needs no AI.
 *
 * Routines are chained verbatim under a generated label. Text requests are matched exactly
 * against action labels, ids, and tags; anything else is reported as unsupported, because
 * understanding free text requires a language model.
 */
class DeterministicCompiler : MacroCompiler {
    override val name: String = "deterministic"

    override suspend fun isAvailable(): Boolean = true

    override suspend fun compile(request: CompileRequest, catalog: List<ActionDescriptor>): CompileResult = when (request) {
        is CompileRequest.FromRoutine -> {
            val byId = catalog.associateBy { it.id }
            val labels = request.steps.map { byId[it.actionId]?.label ?: it.actionId }
            CompileResult.Compiled(MacroDraft(routineLabel(labels), request.steps))
        }
        is CompileRequest.FromText -> {
            val wanted = request.text.trim().lowercase()
            val match = catalog.firstOrNull { action ->
                action.label.lowercase() == wanted || action.id == wanted || wanted in action.tags.map(String::lowercase)
            }
            if (match != null && match.parameters.none { it.required }) {
                CompileResult.Compiled(MacroDraft(match.label, listOf(MacroStep(match.id))))
            } else {
                CompileResult.Unsupported(
                    userMessage = "That request needs a feature this app doesn't offer yet — request logged.",
                    missingCapability = null
                )
            }
        }
    }

    private fun routineLabel(labels: List<String>): String {
        val full = labels.joinToString(" → ")
        return if (full.length <= MAX_LABEL_LENGTH) full else full.take(MAX_LABEL_LENGTH - 1) + "…"
    }
}
