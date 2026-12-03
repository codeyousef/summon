package codes.yousef.summon.adaptive.ui

import codes.yousef.summon.adaptive.compiler.CompileOutcome
import codes.yousef.summon.adaptive.compiler.CompileRequest
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.display.Text
import codes.yousef.summon.components.input.Button
import codes.yousef.summon.components.input.ButtonVariant
import codes.yousef.summon.components.input.Form
import codes.yousef.summon.components.input.TextField
import codes.yousef.summon.components.layout.Row
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.attribute
import codes.yousef.summon.runtime.DisposableEffect
import codes.yousef.summon.runtime.remember
import codes.yousef.summon.state.MutableState
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.launch

/** Observable state of an [AdaptiveCommandBar]; create one outside the composition to hoist it. */
class CommandBarState {
    internal val openState: MutableState<Boolean> = mutableStateOf(false)
    internal val textState: MutableState<String> = mutableStateOf("")
    internal val noticeState: MutableState<String?> = mutableStateOf(null)
    internal val busyState: MutableState<Boolean> = mutableStateOf(false)

    /** Current request text; set it to prefill the input. */
    var text: String
        get() = textState.value
        set(value) {
            textState.value = value
        }

    /** True while the input is shown. */
    val isOpen: Boolean get() = openState.value

    /** Inline message from the last request (e.g. why it is unsupported). */
    val notice: String? get() = noticeState.value

    /** True while a request is compiling. */
    val isBusy: Boolean get() = busyState.value

    /** Opens the input. */
    fun open() {
        openState.value = true
    }

    /** Closes the input and clears it. */
    fun close() {
        openState.value = false
        textState.value = ""
        noticeState.value = null
    }
}

/** Remembers a [CommandBarState]. */
@Composable
fun rememberCommandBarState(): CommandBarState = remember { CommandBarState() }

/**
 * Single-line, non-conversational command palette for requesting a custom button or workflow.
 * Opens with Cmd/Ctrl+K or the "+ Custom Action" button. A successful request becomes a pinned,
 * deterministic button in [slotId] and the palette closes; an unsupported request shows a short
 * inline notice. There is no chat history and no streamed text.
 *
 * @param slotId Slot that receives created buttons.
 * @param state Hoistable palette state.
 * @param placeholder Input placeholder.
 * @param enableShortcut Whether Cmd/Ctrl+K opens the palette.
 * @param inputModifier Modifier for the text input (styling, test tags).
 */
@Composable
fun AdaptiveCommandBar(
    slotId: String,
    state: CommandBarState = rememberCommandBarState(),
    placeholder: String = "Describe a button or workflow…",
    enableShortcut: Boolean = true,
    inputModifier: Modifier = Modifier()
) {
    val environment = requireAdaptiveEnvironment()
    val compiler = environment.compiler ?: return
    if (enableShortcut) DisposableEffect(state) { installCommandShortcut(state::open) }
    if (!state.isOpen) {
        Button(onClick = state::open, label = "+ Custom Action", variant = ButtonVariant.TERTIARY)
        return
    }
    fun submit() {
        val text = state.textState.value.trim()
        if (text.isEmpty() || state.isBusy) return
        if (text.length > CompileRequest.MAX_REQUEST_LENGTH) {
            state.noticeState.value = "Keep requests under ${CompileRequest.MAX_REQUEST_LENGTH} characters."
            return
        }
        state.busyState.value = true
        state.noticeState.value = null
        environment.scope.launch {
            try {
                when (val outcome = compiler.compile(CompileRequest.FromText(text, slotId), environment.permissions)) {
                    is CompileOutcome.Compiled -> {
                        environment.engine.saveMacro(outcome.macro, environment.permissions)
                        environment.engine.pin(slotId, outcome.macro.itemId)
                        state.close()
                    }
                    is CompileOutcome.Unsupported -> state.noticeState.value = outcome.userMessage
                    is CompileOutcome.Failed -> state.noticeState.value = "Couldn't create that action. Try rephrasing."
                }
            } finally {
                state.busyState.value = false
            }
        }
    }
    Form(onSubmit = { submit() }, modifier = Modifier().attribute("role", "search").attribute("data-adaptive-command-bar", slotId)) {
        Row {
            TextField(
                value = state.textState.value,
                onValueChange = { state.textState.value = it },
                placeholder = placeholder,
                isEnabled = !state.isBusy,
                modifier = inputModifier.attribute("aria-label", "Custom action request")
            )
            Button(onClick = { submit() }, label = if (state.isBusy) "Creating…" else "Create", disabled = state.isBusy)
            Button(onClick = state::close, label = "Cancel", variant = ButtonVariant.TERTIARY)
        }
        state.notice?.let { Text(it, modifier = Modifier().attribute("role", "alert")) }
    }
}

/**
 * Registers a global Cmd/Ctrl+K listener that calls [onTrigger]. Returns the function that
 * removes it. No-op on the JVM.
 */
internal expect fun installCommandShortcut(onTrigger: () -> Unit): () -> Unit
