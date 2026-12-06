package codes.yousef.summon.components.feedback

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.DisposableEffect
import codes.yousef.summon.runtime.LocalPlatformRenderer
import codes.yousef.summon.runtime.remember
import codes.yousef.summon.runtime.renderBoundary
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * An asynchronously loaded value that composables can [read] synchronously inside a [Suspense].
 *
 * Reading a resource that has not settled starts loading (once) and suspends rendering of the
 * nearest [Suspense], which shows its fallback until the value arrives. Reading a failed resource
 * throws the failure, which the nearest [ErrorBoundary] can catch.
 */
class SuspenseResource<T> internal constructor(
    private val scope: CoroutineScope?,
    private val loader: (suspend () -> T)?,
    initial: Outcome<T>
) {
    internal sealed interface Outcome<out T> {
        data object Idle : Outcome<Nothing>
        data class Loading(val job: Job) : Outcome<Nothing>
        data class Ready<T>(val value: T) : Outcome<T>
        data class Failed(val error: Throwable) : Outcome<Nothing>
    }

    private var outcome: Outcome<T> = initial
    private val settledListeners = mutableListOf<() -> Unit>()

    // Read by read() and bumped by refresh(), so readers recompose (and re-suspend) on refresh.
    private val generation = mutableStateOf(0)

    /** True once the value or a failure is available. */
    val isSettled: Boolean get() = outcome is Outcome.Ready || outcome is Outcome.Failed

    /**
     * Returns the loaded value, throws the load failure, or suspends the enclosing [Suspense]
     * while loading.
     */
    fun read(): T {
        generation.value
        return readOutcome()
    }

    private fun readOutcome(): T = when (val current = outcome) {
        is Outcome.Ready -> current.value
        is Outcome.Failed -> throw current.error
        is Outcome.Loading -> throw SuspendedRender(this)
        Outcome.Idle -> {
            start()
            throw SuspendedRender(this)
        }
    }

    /**
     * Discards the current outcome and loads again. Composables that read this resource recompose,
     * so the enclosing [Suspense] shows its fallback until the new value arrives.
     */
    fun refresh() {
        if (loader == null) return
        (outcome as? Outcome.Loading)?.job?.cancel()
        outcome = Outcome.Idle
        generation.value += 1
    }

    /** Runs [listener] once the resource settles (immediately if it already has). */
    internal fun onSettled(listener: () -> Unit) {
        if (isSettled) listener() else settledListeners += listener
    }

    internal fun cancel() {
        scope?.cancel()
    }

    private fun start() {
        val activeScope = scope ?: return
        val load = loader ?: return
        outcome = Outcome.Loading(activeScope.launch {
            val result = try {
                Outcome.Ready(load())
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                Outcome.Failed(error)
            }
            outcome = result
            val listeners = settledListeners.toList()
            settledListeners.clear()
            listeners.forEach { it() }
        })
    }

    /** Factories for [SuspenseResource]. */
    companion object {
        /** A resource that is already resolved, e.g. data prefetched during SSR. */
        fun <T> ready(value: T): SuspenseResource<T> = SuspenseResource(null, null, Outcome.Ready(value))

        /** A resource that loads with [loader] in [scope] on first read. */
        fun <T> load(scope: CoroutineScope, loader: suspend () -> T): SuspenseResource<T> =
            SuspenseResource(scope, loader, Outcome.Idle)
    }
}

/** Thrown by [SuspenseResource.read] to unwind rendering to the nearest [Suspense]. */
internal class SuspendedRender(val resource: SuspenseResource<*>) : RuntimeException("Rendering suspended")

/**
 * Remembers a [SuspenseResource] owned by the composition: loading is cancelled when the
 * composition leaves or any of [keys] changes.
 */
@Composable
fun <T> rememberSuspenseResource(vararg keys: Any?, loader: suspend () -> T): SuspenseResource<T> {
    val resource = remember(*keys) {
        SuspenseResource.load(CoroutineScope(SupervisorJob() + Dispatchers.Default), loader)
    }
    DisposableEffect(resource) { { resource.cancel() } }
    return resource
}

/**
 * Shows [fallback] while any [SuspenseResource] read by [content] is still loading, then
 * renders [content] once the data is available.
 *
 * During server rendering, resources that are not yet resolved render the fallback; resolve them
 * ahead of time (see [SuspenseResource.ready]) to server-render the content itself.
 * Errors thrown by [content] are not handled here; wrap with [ErrorBoundary] for that.
 */
@Composable
fun Suspense(
    fallback: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val revision = remember { mutableStateOf(0) }
    revision.value
    LocalPlatformRenderer.current.renderBoundary(content) { error ->
        val suspension = error as? SuspendedRender ?: throw error
        suspension.resource.onSettled { revision.value += 1 }
        fallback()
    }
}
