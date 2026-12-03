package codes.yousef.summon.query

import codes.yousef.summon.core.time.EpochClock
import codes.yousef.summon.state.State
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Query cache with request deduplication, staleness tracking, and revalidation.
 *
 * Share one client per application (see [QueryClientProvider]). The client subscribes to
 * [signals] for window-focus and reconnect revalidation until [close] is called.
 *
 * A client is not thread-safe: confine it to one thread (the browser's main thread, or a single
 * coroutine per server request) and give [scope] a matching dispatcher.
 *
 * Passing `options` to [fetchQuery] or [watch] sets that key's options; omitting them keeps the
 * key's existing options (or [defaultOptions] for a new key).
 *
 * @param scope Scope that owns all fetches; cancelled by [close].
 * @param clock Clock used for staleness.
 * @param defaultOptions Options applied when a query does not supply its own.
 * @param signals Source of focus/reconnect events.
 */
class QueryClient(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val clock: EpochClock = EpochClock.System,
    val defaultOptions: QueryOptions = QueryOptions(),
    signals: RevalidationSignals = platformRevalidationSignals()
) : AutoCloseable {
    private val queries = mutableMapOf<QueryKey, Query<*>>()
    private val hydratedSeeds = mutableMapOf<QueryKey, HydratedQuery>()
    private val unsubscribe = signals.subscribe(
        onFocus = { revalidateObserved { it.refetchOnWindowFocus } },
        onReconnect = { revalidateObserved { it.refetchOnReconnect } }
    )

    /**
     * Returns fresh cached data for [key], or fetches it (joining an in-flight request).
     * Throws the fetch failure.
     */
    suspend fun <T> fetchQuery(
        key: QueryKey,
        options: QueryOptions? = null,
        serializer: KSerializer<T>? = null,
        fetcher: suspend () -> T
    ): T {
        val query = ensureQuery(key, options, serializer, fetcher)
        val current = query.state.value
        @Suppress("UNCHECKED_CAST")
        if (current.isSuccess && !query.isStale()) return current.data as T
        return query.fetch()
    }

    /**
     * Observes [key]: fetches if stale, polls per [options], and keeps the entry from being
     * evicted until [QueryObserver.close].
     */
    fun <T> watch(
        key: QueryKey,
        options: QueryOptions? = null,
        serializer: KSerializer<T>? = null,
        fetcher: suspend () -> T
    ): QueryObserver<T> {
        val query = ensureQuery(key, options, serializer, fetcher)
        val observer = QueryObserver(query, query.addObserver())
        query.refreshIfStale()
        return observer
    }

    /** Current state of [key], or null when it is not cached. */
    fun <T> getQueryState(key: QueryKey): QueryState<T>? {
        @Suppress("UNCHECKED_CAST")
        return (queries[key] as Query<T>?)?.state?.value
    }

    /** Current data of [key], or null when absent. */
    fun <T> getQueryData(key: QueryKey): T? = getQueryState<T>(key)?.data

    /** Replaces the cached data of [key] (e.g. an optimistic update or a mutation response). */
    fun <T> setQueryData(key: QueryKey, data: T) {
        ensureQuery<T>(key, null, null, null).setData(data)
    }

    /**
     * Marks every query whose key starts with [prefix] as stale and refetches the observed ones.
     * Unobserved matches refetch the next time they are observed.
     */
    fun invalidateQueries(prefix: QueryKey) {
        matching(prefix).forEach { query ->
            query.invalidate()
            if (query.isObserved) query.refresh()
        }
    }

    /** Evicts every query whose key starts with [prefix]. */
    fun removeQueries(prefix: QueryKey) {
        matching(prefix).forEach(::evict)
    }

    /** Creates a mutation bound to this client. */
    fun <V, R> mutation(
        invalidates: (variables: V, result: R) -> List<QueryKey> = { _, _ -> emptyList() },
        onSuccess: (variables: V, result: R) -> Unit = { _, _ -> },
        onError: (variables: V, error: Throwable) -> Unit = { _, _ -> },
        perform: suspend (V) -> R
    ): Mutation<V, R> = Mutation(scope, perform) { event ->
        when (event) {
            is Mutation.Outcome.Success -> {
                invalidates(event.variables, event.result).forEach(::invalidateQueries)
                onSuccess(event.variables, event.result)
            }
            is Mutation.Outcome.Failure -> onError(event.variables, event.error)
        }
    }

    /** Stops revalidation and cancels all in-flight work. */
    override fun close() {
        unsubscribe()
        queries.values.forEach(Query<*>::cancel)
        queries.clear()
        scope.cancel()
    }

    internal fun serializableEntries(): List<Pair<Query<*>, KSerializer<*>>> =
        queries.values.mapNotNull { query -> query.serializer?.let { query to it } }

    internal fun seed(key: QueryKey, seed: HydratedQuery) {
        hydratedSeeds[key] = seed
    }

    private fun revalidateObserved(enabled: (QueryOptions) -> Boolean) {
        queries.values.filter { it.isObserved && enabled(it.options) }.forEach(Query<*>::refreshIfStale)
    }

    private fun matching(prefix: QueryKey): List<Query<*>> = queries.values.filter { it.key.startsWith(prefix) }

    private fun evict(query: Query<*>) {
        if (queries[query.key] === query) {
            queries.remove(query.key)
            query.cancel()
        }
    }

    private fun <T> ensureQuery(
        key: QueryKey,
        options: QueryOptions?,
        serializer: KSerializer<T>?,
        fetcher: (suspend () -> T)?
    ): Query<T> {
        @Suppress("UNCHECKED_CAST")
        val existing = queries[key] as Query<T>?
        if (existing != null) {
            if (options != null) existing.options = options
            if (fetcher != null) existing.fetcher = fetcher
            if (serializer != null) existing.serializer = serializer
            return existing
        }
        val query = Query(
            key = key,
            scope = scope,
            nowMillis = clock::nowMillis,
            onEvict = ::evict,
            options = options ?: defaultOptions,
            fetcher = fetcher,
            serializer = serializer,
            initial = initialState(key, serializer)
        )
        queries[key] = query
        return query
    }

    private fun <T> initialState(key: QueryKey, serializer: KSerializer<T>?): QueryState<T> {
        val seed = hydratedSeeds[key] ?: return QueryState()
        val decoder = serializer ?: return QueryState()
        val data = runCatching { Json.decodeFromJsonElement(decoder, seed.data) }.getOrNull() ?: return QueryState()
        hydratedSeeds.remove(key)
        return QueryState(status = QueryStatus.SUCCESS, data = data, updatedAtMillis = seed.updatedAtMillis)
    }
}

/** Server-rendered data for one query, waiting to be adopted by the first matching observer. */
internal data class HydratedQuery(val data: JsonElement, val updatedAtMillis: Long)

/**
 * A live subscription to one query, created by [QueryClient.watch].
 */
class QueryObserver<T> internal constructor(
    private val query: Query<T>,
    private val release: () -> Unit
) : AutoCloseable {
    /** Observable query state. */
    val state: State<QueryState<T>> get() = query.state

    /** Forces a refetch regardless of staleness. */
    fun refetch() = query.refresh()

    /** Stops observing; the entry becomes eligible for eviction after its gc time. */
    override fun close() = release()
}
