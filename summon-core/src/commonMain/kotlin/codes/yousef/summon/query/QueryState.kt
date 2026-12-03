package codes.yousef.summon.query

/** Lifecycle of a query's data. */
enum class QueryStatus {
    /** No data and no error yet. */
    PENDING,
    /** Data is available (it may be refetching in the background). */
    SUCCESS,
    /** The last fetch failed and no data is available. */
    ERROR
}

/**
 * Immutable snapshot of a query.
 *
 * @property status Data lifecycle.
 * @property data Latest successful data, kept while refetching or after a failed refetch.
 * @property error Failure of the most recent fetch, cleared by the next success.
 * @property updatedAtMillis Epoch millis of the last successful fetch, or null.
 * @property isFetching True while a request is in flight.
 * @property isInvalidated True after an explicit invalidation until the next success.
 */
data class QueryState<out T>(
    val status: QueryStatus = QueryStatus.PENDING,
    val data: T? = null,
    val error: Throwable? = null,
    val updatedAtMillis: Long? = null,
    val isFetching: Boolean = false,
    val isInvalidated: Boolean = false
) {
    /** True while the first fetch is running and no data exists yet. */
    val isLoading: Boolean get() = status == QueryStatus.PENDING && isFetching

    /** True when the query failed without data to show. */
    val isError: Boolean get() = status == QueryStatus.ERROR

    /** True when data is available. */
    val isSuccess: Boolean get() = status == QueryStatus.SUCCESS
}

/**
 * Caching and revalidation policy for a query.
 *
 * @property staleTimeMillis How long fetched data counts as fresh. Fresh data is not refetched
 *   when a new observer mounts or a revalidation trigger fires.
 * @property gcTimeMillis How long an unobserved query stays cached before it is evicted.
 * @property refetchIntervalMillis Poll interval while observed, or null to disable polling.
 * @property refetchOnWindowFocus Refetch stale observed queries when the window regains focus.
 * @property refetchOnReconnect Refetch stale observed queries when the network comes back.
 */
data class QueryOptions(
    val staleTimeMillis: Long = 0,
    val gcTimeMillis: Long = 5 * 60_000,
    val refetchIntervalMillis: Long? = null,
    val refetchOnWindowFocus: Boolean = true,
    val refetchOnReconnect: Boolean = true
) {
    init {
        require(staleTimeMillis >= 0) { "staleTimeMillis cannot be negative" }
        require(gcTimeMillis >= 0) { "gcTimeMillis cannot be negative" }
        require(refetchIntervalMillis == null || refetchIntervalMillis > 0) { "refetchIntervalMillis must be positive" }
    }
}
