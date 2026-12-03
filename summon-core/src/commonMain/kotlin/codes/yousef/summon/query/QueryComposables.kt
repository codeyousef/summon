package codes.yousef.summon.query

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.CompositionLocal
import codes.yousef.summon.runtime.DisposableEffect
import codes.yousef.summon.runtime.ProvideCompositionLocal
import codes.yousef.summon.runtime.remember
import codes.yousef.summon.state.State
import kotlinx.serialization.KSerializer

/** The [QueryClient] available to the composition; null when none is provided. */
val LocalQueryClient = CompositionLocal.compositionLocalOf<QueryClient?>(null)

/** Makes [client] available to [rememberQuery] and [rememberMutation] in [content]. */
@Composable
fun QueryClientProvider(client: QueryClient, content: @Composable () -> Unit) {
    ProvideCompositionLocal(LocalQueryClient, client, content)
}

private fun requireQueryClient(): QueryClient =
    checkNotNull(LocalQueryClient.current) { "No QueryClient provided; wrap the tree in QueryClientProvider" }

/**
 * Observes the query for [key] while this composable is in the composition.
 *
 * Data is fetched when missing or stale, shared with every other observer of the same key, and
 * revalidated on focus, reconnect, and interval per [options]. Pass a [serializer] to let server
 * rendered data hydrate into the client cache.
 */
@Composable
fun <T> rememberQuery(
    key: QueryKey,
    options: QueryOptions? = null,
    serializer: KSerializer<T>? = null,
    fetcher: suspend () -> T
): State<QueryState<T>> {
    val client = requireQueryClient()
    val observer = remember(client, key) {
        client.watch(key, options ?: client.defaultOptions, serializer, fetcher)
    }
    DisposableEffect(observer) { { observer.close() } }
    return observer.state
}

/** Remembers a [Mutation] bound to the provided [QueryClient]. */
@Composable
fun <V, R> rememberMutation(
    invalidates: (variables: V, result: R) -> List<QueryKey> = { _, _ -> emptyList() },
    onSuccess: (variables: V, result: R) -> Unit = { _, _ -> },
    onError: (variables: V, error: Throwable) -> Unit = { _, _ -> },
    perform: suspend (V) -> R
): Mutation<V, R> {
    val client = requireQueryClient()
    return remember(client) { client.mutation(invalidates, onSuccess, onError, perform) }
}
