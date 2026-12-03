package codes.yousef.summon.components.feedback

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.LocalPlatformRenderer
import codes.yousef.summon.runtime.remember
import codes.yousef.summon.runtime.renderBoundary
import codes.yousef.summon.state.MutableState
import codes.yousef.summon.state.mutableStateOf

/**
 * Holds the error captured by an [ErrorBoundary] and lets callers reset it.
 *
 * Keep it in the composition with [rememberErrorBoundaryState], or hoist it to reset the boundary
 * from outside (for example after the user retries a failed action).
 */
class ErrorBoundaryState internal constructor(private val revision: MutableState<Int>) {
    /** The captured error, or null while the boundary renders its content. */
    var error: Throwable? = null
        internal set

    /** Clears the captured error and renders the boundary's content again. */
    fun reset() {
        error = null
        revision.value += 1
    }

    /** Subscribes the calling composition to resets. */
    internal fun observe() {
        revision.value
    }
}

/** Remembers an [ErrorBoundaryState] for the current composition. */
@Composable
fun rememberErrorBoundaryState(): ErrorBoundaryState = remember { ErrorBoundaryState(mutableStateOf(0)) }

/**
 * Catches exceptions thrown while composing [content] and renders [fallback] instead, so one
 * failing subtree does not take down the whole page.
 *
 * Anything [content] rendered before it failed is discarded. The fallback receives the error and
 * a `reset` function that clears it and retries [content]. Suspension from a nested
 * [SuspenseResource.read] is not an error: it passes through to the nearest [Suspense].
 *
 * @param state Hoistable boundary state.
 * @param onError Called once each time a new error is captured (logging, telemetry).
 * @param fallback UI rendered while an error is captured.
 * @param content Guarded content.
 */
@Composable
fun ErrorBoundary(
    state: ErrorBoundaryState = rememberErrorBoundaryState(),
    onError: (Throwable) -> Unit = {},
    fallback: @Composable (error: Throwable, reset: () -> Unit) -> Unit,
    content: @Composable () -> Unit
) {
    state.observe()
    LocalPlatformRenderer.current.renderBoundary(
        content = {
            state.error?.let { throw it }
            content()
        },
        fallback = { error ->
            if (error is SuspendedRender) throw error
            if (state.error !== error) {
                state.error = error
                onError(error)
            }
            fallback(error, state::reset)
        }
    )
}
