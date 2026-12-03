package codes.yousef.summon.query

import codes.yousef.summon.state.MutableState
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer

/**
 * One cache entry: owns the state, request deduplication, polling, and eviction timing of a
 * single [QueryKey]. Cache-wide policy (lookup, invalidation, revalidation triggers) lives in
 * [QueryClient].
 */
internal class Query<T>(
    val key: QueryKey,
    private val scope: CoroutineScope,
    private val nowMillis: () -> Long,
    private val onEvict: (Query<*>) -> Unit,
    var options: QueryOptions,
    var fetcher: (suspend () -> T)?,
    var serializer: KSerializer<T>?,
    initial: QueryState<T>
) {
    val state: MutableState<QueryState<T>> = mutableStateOf(initial)
    private var inFlight: Deferred<T>? = null
    /** Bumped by writes and invalidations; a fetch started before a bump must not overwrite them. */
    private var generation = 0L
    private var observerCount = 0
    private var pollJob: Job? = null
    private var evictionJob: Job? = null

    val isObserved: Boolean get() = observerCount > 0

    fun isStale(): Boolean {
        val current = state.value
        val updatedAt = current.updatedAtMillis ?: return true
        return current.isInvalidated || nowMillis() - updatedAt >= options.staleTimeMillis
    }

    /** Fetches, joining a request that is already in flight for this key. */
    suspend fun fetch(): T = (inFlight ?: startFetch()).await()

    /** Starts a background fetch when the data is stale. Failures are recorded in [state]. */
    fun refreshIfStale() {
        if (isStale()) refresh()
    }

    /** Starts (or joins) a background fetch. Failures are recorded in [state]. */
    fun refresh() {
        if (fetcher == null) return
        val request = inFlight ?: startFetch()
        scope.launch { runCatching { request.await() } }
    }

    fun setData(data: T) {
        generation += 1
        state.value = state.value.copy(
            status = QueryStatus.SUCCESS,
            data = data,
            error = null,
            updatedAtMillis = nowMillis(),
            isInvalidated = false
        )
    }

    fun invalidate() {
        generation += 1
        state.value = state.value.copy(isInvalidated = true)
    }

    /** Registers an observer; returns the function that unregisters it. */
    fun addObserver(): () -> Unit {
        observerCount += 1
        evictionJob?.cancel()
        evictionJob = null
        if (observerCount == 1) startPolling()
        var removed = false
        return {
            if (!removed) {
                removed = true
                removeObserver()
            }
        }
    }

    fun cancel() {
        pollJob?.cancel()
        evictionJob?.cancel()
        inFlight?.cancel()
    }

    private fun removeObserver() {
        observerCount -= 1
        if (observerCount > 0) return
        pollJob?.cancel()
        pollJob = null
        evictionJob = scope.launch {
            delay(options.gcTimeMillis)
            if (!isObserved) onEvict(this@Query)
        }
    }

    private fun startPolling() {
        val interval = options.refetchIntervalMillis ?: return
        pollJob = scope.launch {
            while (isActive) {
                delay(interval)
                refresh()
            }
        }
    }

    private fun startFetch(): Deferred<T> {
        val load = checkNotNull(fetcher) { "No fetcher registered for $key" }
        state.value = state.value.copy(isFetching = true)
        val startedAt = generation
        lateinit var request: Deferred<T>
        request = scope.async(start = CoroutineStart.LAZY) {
            try {
                val data = load()
                if (generation != startedAt) {
                    // Superseded by a write or invalidation: keep the newer state, refetch if still wanted.
                    state.value = state.value.copy(isFetching = false)
                    if (inFlight === request) inFlight = null
                    if (isObserved && state.value.isInvalidated) refresh()
                    return@async data
                }
                state.value = state.value.copy(
                    status = QueryStatus.SUCCESS,
                    data = data,
                    error = null,
                    updatedAtMillis = nowMillis(),
                    isFetching = false,
                    isInvalidated = false
                )
                data
            } catch (error: CancellationException) {
                state.value = state.value.copy(isFetching = false)
                throw error
            } catch (error: Throwable) {
                val current = state.value
                state.value = current.copy(
                    status = if (current.data == null) QueryStatus.ERROR else current.status,
                    error = error,
                    isFetching = false
                )
                throw error
            } finally {
                if (inFlight === request) inFlight = null
            }
        }
        inFlight = request
        request.start()
        return request
    }
}
