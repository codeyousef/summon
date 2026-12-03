package codes.yousef.summon.adaptive.compiler

import codes.yousef.summon.adaptive.model.ActionDescriptor
import codes.yousef.summon.adaptive.model.ActionRegistry
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.model.MacroSource
import codes.yousef.summon.adaptive.model.MacroSpec
import codes.yousef.summon.adaptive.model.MacroValidator
import codes.yousef.summon.adaptive.model.MacroViolation
import codes.yousef.summon.core.time.EpochClock
import kotlinx.coroutines.CancellationException
import kotlin.random.Random

/**
 * Turns a [CompileRequest] into a [MacroDraft] using only actions from the supplied catalog.
 * Compilers run offline (at most once per request), never in the render or click path.
 */
interface MacroCompiler {
    /** Name used in diagnostics. */
    val name: String

    /** True if this compiler can run in the current environment. */
    suspend fun isAvailable(): Boolean

    /** Compiles [request] against [catalog], which contains only actions the user may run. */
    suspend fun compile(request: CompileRequest, catalog: List<ActionDescriptor>): CompileResult
}

/**
 * Tries [compilers] in order, validating every draft, and falls back to the next compiler when
 * one is unavailable, fails, or proposes an invalid macro. The catalog each compiler sees is
 * stripped to actions the user may run. Routines are saved verbatim: a compiler may only choose
 * the label, and a draft that alters the recorded steps is rejected. An `Unsupported` answer is final: the user sees its
 * reason and [onFeatureRequest] receives a backlog event.
 *
 * @param registry Registered actions.
 * @param validator Validation applied to every draft.
 * @param compilers Compilers in priority order; end with [DeterministicCompiler].
 * @param onFeatureRequest Receives requests the catalog cannot fulfil.
 * @param clock Time source for events.
 * @param newMacroId Generates macro ids.
 */
class CompilerChain(
    private val registry: ActionRegistry,
    private val validator: MacroValidator,
    private val compilers: List<MacroCompiler>,
    private val onFeatureRequest: (FeatureRequestEvent) -> Unit = {},
    private val clock: EpochClock = EpochClock.System,
    private val newMacroId: () -> String = { randomMacroId() }
) {
    init {
        require(compilers.isNotEmpty()) { "A compiler chain needs at least one compiler" }
    }

    /** Compiles [request] for a user holding [permissions]. */
    suspend fun compile(request: CompileRequest, permissions: AdaptivePermissions): CompileOutcome {
        val catalog = permissions.permitted(registry.descriptors)
        val reasons = mutableListOf<String>()
        var lastViolations = emptyList<MacroViolation>()
        for (compiler in compilers) {
            val result = try {
                if (!compiler.isAvailable()) {
                    reasons += "${compiler.name}: unavailable"
                    continue
                }
                compiler.compile(request, catalog)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                CompileResult.Failed(error.message ?: "compiler error")
            }
            when (result) {
                is CompileResult.Compiled -> {
                    if (request is CompileRequest.FromRoutine && result.draft.steps != request.steps) {
                        reasons += "${compiler.name}: changed the recorded routine steps"
                        continue
                    }
                    val macro = toMacro(result.draft, request)
                    val violations = validator.violations(macro, permissions)
                    if (violations.isEmpty()) return CompileOutcome.Compiled(macro, compiler.name)
                    lastViolations = violations
                    reasons += "${compiler.name}: ${violations.joinToString("; ") { it.message }}"
                }
                is CompileResult.Unsupported -> {
                    if (request is CompileRequest.FromRoutine) {
                        // A routine only needs a label; let the next compiler (ultimately deterministic) name it.
                        reasons += "${compiler.name}: declined the routine"
                        continue
                    }
                    val event = FeatureRequestEvent(
                        text = (request as CompileRequest.FromText).text,
                        slotId = request.slotId,
                        userMessage = result.userMessage,
                        missingCapability = result.missingCapability,
                        timestampMillis = clock.nowMillis()
                    )
                    onFeatureRequest(event)
                    return CompileOutcome.Unsupported(result.userMessage, event)
                }
                is CompileResult.Failed -> reasons += "${compiler.name}: ${result.reason}"
            }
        }
        return CompileOutcome.Failed(reasons, lastViolations)
    }

    private fun toMacro(draft: MacroDraft, request: CompileRequest) = MacroSpec(
        id = newMacroId(),
        label = draft.label.trim(),
        slotId = request.slotId,
        steps = draft.steps,
        source = when (request) {
            is CompileRequest.FromRoutine -> MacroSource.ROUTINE
            is CompileRequest.FromText -> MacroSource.REQUEST
        }
    )
}

private fun randomMacroId(): String {
    val alphabet = "abcdefghijklmnopqrstuvwxyz0123456789"
    return (1..16).map { alphabet[Random.nextInt(alphabet.length)] }.joinToString("")
}
