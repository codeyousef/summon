package codes.yousef.summon.adaptive.ui

import codes.yousef.summon.adaptive.compiler.CompileOutcome
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.display.Text
import codes.yousef.summon.components.input.Button
import codes.yousef.summon.components.input.ButtonVariant
import codes.yousef.summon.components.layout.Row
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.attribute
import kotlinx.coroutines.launch

/**
 * Non-intrusive chip offering to save the top detected routine as a one-click shortcut.
 * Renders nothing when there is no routine or no compiler chain.
 */
@Composable
fun RoutineSuggestion(modifier: Modifier = Modifier()) {
    val environment = requireAdaptiveEnvironment()
    val engine = environment.engine
    val compiler = environment.compiler ?: return
    val candidate = engine.routineCandidates().firstOrNull() ?: return
    Row(modifier = modifier.attribute("role", "status").attribute("data-adaptive-routine", candidate.steps.joinToString(","))) {
        Text("Save ${candidate.steps.size}-step routine as 1-click button?")
        Button(
            onClick = {
                environment.scope.launch {
                    val outcome = compiler.compile(engine.routineRequest(candidate), environment.permissions)
                    if (outcome is CompileOutcome.Compiled) {
                        engine.saveMacro(outcome.macro, environment.permissions)
                    } else {
                        engine.dismissRoutine(candidate.steps)
                    }
                }
            },
            label = "Save",
            variant = ButtonVariant.PRIMARY
        )
        Button(onClick = { engine.dismissRoutine(candidate.steps) }, label = "Not now", variant = ButtonVariant.TERTIARY)
    }
}
