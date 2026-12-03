package codes.yousef.summon.query

import codes.yousef.summon.core.time.EpochClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class QueryClientTest {
    private class FakeSignals : RevalidationSignals {
        var focus: () -> Unit = {}
        var reconnect: () -> Unit = {}
        var unsubscribed = false
        override fun subscribe(onFocus: () -> Unit, onReconnect: () -> Unit): () -> Unit {
            focus = onFocus
            reconnect = onReconnect
            return { unsubscribed = true }
        }
    }

    private fun TestScope.client(
        options: QueryOptions = QueryOptions(),
        signals: RevalidationSignals = RevalidationSignals.None
    ) = QueryClient(
        scope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob()),
        clock = EpochClock { testScheduler.currentTime },
        defaultOptions = options,
        signals = signals
    )

    private val key = QueryKey("invoices", "overdue")

    @Test
    fun concurrentFetchesForOneKeyShareOneRequest() = runTest {
        val client = client()
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val fetcher: suspend () -> Int = { calls++; gate.await(); 42 }
        val first = async { client.fetchQuery(key, fetcher = fetcher) }
        val second = async { client.fetchQuery(key, fetcher = fetcher) }
        runCurrent()
        gate.complete(Unit)
        assertEquals(42, first.await())
        assertEquals(42, second.await())
        assertEquals(1, calls)
    }

    @Test
    fun freshDataIsServedFromCacheAndStaleDataIsRefetched() = runTest {
        val client = client(QueryOptions(staleTimeMillis = 1_000))
        var calls = 0
        val fetcher: suspend () -> Int = { ++calls }
        assertEquals(1, client.fetchQuery(key, client.defaultOptions, fetcher = fetcher))
        advanceTimeBy(999)
        assertEquals(1, client.fetchQuery(key, client.defaultOptions, fetcher = fetcher))
        advanceTimeBy(1)
        assertEquals(2, client.fetchQuery(key, client.defaultOptions, fetcher = fetcher))
    }

    @Test
    fun watchExposesLoadingThenSuccessState() = runTest {
        val client = client()
        val gate = CompletableDeferred<String>()
        val observer = client.watch(key) { gate.await() }
        runCurrent()
        assertTrue(observer.state.value.isLoading)
        gate.complete("ok")
        advanceUntilIdle()
        val state = observer.state.value
        assertTrue(state.isSuccess)
        assertFalse(state.isFetching)
        assertEquals("ok", state.data)
        observer.close()
    }

    @Test
    fun failedFetchWithoutDataIsAnErrorAndFailedRefetchKeepsData() = runTest {
        val client = client()
        var fail = true
        val observer = client.watch(key) { if (fail) error("boom") else "data" }
        advanceUntilIdle()
        assertTrue(observer.state.value.isError)
        assertEquals("boom", observer.state.value.error?.message)

        fail = false
        observer.refetch()
        advanceUntilIdle()
        assertTrue(observer.state.value.isSuccess)

        fail = true
        observer.refetch()
        advanceUntilIdle()
        val state = observer.state.value
        assertTrue(state.isSuccess, "data stays available after a failed refetch")
        assertEquals("data", state.data)
        assertEquals("boom", state.error?.message)
        observer.close()
    }

    @Test
    fun invalidationRefetchesObservedQueriesByPrefixOnly() = runTest {
        val client = client(QueryOptions(staleTimeMillis = 60_000))
        var overdueCalls = 0
        var customerCalls = 0
        val overdue = client.watch(key) { ++overdueCalls }
        val customers = client.watch(QueryKey("customers")) { ++customerCalls }
        advanceUntilIdle()
        client.invalidateQueries(QueryKey("invoices"))
        advanceUntilIdle()
        assertEquals(2, overdueCalls)
        assertEquals(1, customerCalls)
        overdue.close()
        customers.close()
    }

    @Test
    fun invalidatedUnobservedQueryRefetchesOnNextFetch() = runTest {
        val client = client(QueryOptions(staleTimeMillis = 60_000))
        var calls = 0
        client.fetchQuery(key, client.defaultOptions) { ++calls }
        client.invalidateQueries(key)
        advanceUntilIdle()
        assertEquals(1, calls, "unobserved queries are not refetched eagerly")
        assertEquals(2, client.fetchQuery(key, client.defaultOptions) { ++calls })
    }

    @Test
    fun windowFocusAndReconnectRevalidateStaleObservedQueries() = runTest {
        val signals = FakeSignals()
        val client = client(QueryOptions(staleTimeMillis = 1_000), signals)
        var calls = 0
        val observer = client.watch(key, client.defaultOptions) { ++calls }
        advanceUntilIdle()
        signals.focus()
        advanceUntilIdle()
        assertEquals(1, calls, "fresh data is not refetched on focus")
        advanceTimeBy(1_000)
        signals.focus()
        advanceUntilIdle()
        assertEquals(2, calls)
        advanceTimeBy(1_000)
        signals.reconnect()
        advanceUntilIdle()
        assertEquals(3, calls)
        observer.close()
        client.close()
        assertTrue(signals.unsubscribed)
    }

    @Test
    fun focusRevalidationRespectsPerQueryOptOut() = runTest {
        val signals = FakeSignals()
        val client = client(signals = signals)
        var calls = 0
        val observer = client.watch(key, QueryOptions(refetchOnWindowFocus = false)) { ++calls }
        advanceUntilIdle()
        signals.focus()
        advanceUntilIdle()
        assertEquals(1, calls)
        observer.close()
    }

    @Test
    fun intervalPollsOnlyWhileObserved() = runTest {
        val client = client()
        var calls = 0
        val observer = client.watch(key, QueryOptions(refetchIntervalMillis = 100)) { ++calls }
        advanceTimeBy(350)
        runCurrent()
        assertEquals(4, calls)
        observer.close()
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(4, calls)
    }

    @Test
    fun unobservedQueriesAreEvictedAfterGcTime() = runTest {
        val client = client(QueryOptions(gcTimeMillis = 500))
        val observer = client.watch(key, client.defaultOptions) { "x" }
        advanceUntilIdle()
        observer.close()
        advanceTimeBy(499)
        runCurrent()
        assertEquals("x", client.getQueryData<String>(key))
        advanceTimeBy(1)
        runCurrent()
        assertNull(client.getQueryState<String>(key))
    }

    @Test
    fun reobservingBeforeGcTimeKeepsTheEntry() = runTest {
        val client = client(QueryOptions(gcTimeMillis = 500, staleTimeMillis = 60_000))
        client.watch(key, client.defaultOptions) { "x" }.close()
        advanceTimeBy(100)
        val again = client.watch(key, client.defaultOptions) { "y" }
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals("x", client.getQueryData<String>(key))
        again.close()
    }

    @Test
    fun successfulMutationInvalidatesRelatedQueries() = runTest {
        val client = client(QueryOptions(staleTimeMillis = 60_000))
        var listCalls = 0
        val list = client.watch(QueryKey("invoices")) { ++listCalls }
        advanceUntilIdle()
        val succeeded = mutableListOf<String>()
        val remind = client.mutation<String, Int>(
            invalidates = { _, _ -> listOf(QueryKey("invoices")) },
            onSuccess = { variables, _ -> succeeded += variables }
        ) { id -> id.length }
        assertEquals(5, remind.mutateAsync("INV-1"))
        advanceUntilIdle()
        assertEquals(MutationStatus.SUCCESS, remind.state.value.status)
        assertEquals(listOf("INV-1"), succeeded)
        assertEquals(2, listCalls)
        list.close()
    }

    @Test
    fun failedMutationReportsErrorAndDoesNotInvalidate() = runTest {
        val client = client(QueryOptions(staleTimeMillis = 60_000))
        var listCalls = 0
        val list = client.watch(QueryKey("invoices")) { ++listCalls }
        advanceUntilIdle()
        val errors = mutableListOf<Throwable>()
        val mutation = client.mutation<Unit, Unit>(
            invalidates = { _, _ -> listOf(QueryKey("invoices")) },
            onError = { _, error -> errors += error }
        ) { error("rejected") }
        assertFailsWith<IllegalStateException> { mutation.mutateAsync(Unit) }
        advanceUntilIdle()
        assertEquals(MutationStatus.ERROR, mutation.state.value.status)
        assertEquals(1, errors.size)
        assertEquals(1, listCalls)
        list.close()
    }

    @Test
    fun setQueryDataUpdatesObservers() = runTest {
        val client = client(QueryOptions(staleTimeMillis = 60_000))
        val observer = client.watch(key) { 1 }
        advanceUntilIdle()
        client.setQueryData(key, 7)
        assertEquals(7, observer.state.value.data)
        observer.close()
    }

    @Test
    fun dehydratedServerDataHydratesClientWithoutRefetch() = runTest {
        val serializer = ListSerializer(String.serializer())
        val server = client()
        server.fetchQuery(key, serializer = serializer) { listOf("Acme Corp", "Globex") }
        val payload = server.dehydrate()

        val browser = client(QueryOptions(staleTimeMillis = 60_000))
        browser.hydrate(payload)
        var calls = 0
        val observer = browser.watch(key, browser.defaultOptions, serializer) { calls++; emptyList() }
        advanceUntilIdle()
        assertEquals(listOf("Acme Corp", "Globex"), observer.state.value.data)
        assertEquals(0, calls)
        observer.close()
    }

    @Test
    fun malformedHydrationEntriesAreIgnored() = runTest {
        val browser = client()
        browser.hydrate(kotlinx.serialization.json.Json.parseToJsonElement("""{"not-a-key":{"data":1,"updatedAt":0},"[\"k\"]":{"data":1}}"""))
        val observer = browser.watch(QueryKey("k"), serializer = Int.serializer()) { 5 }
        advanceUntilIdle()
        assertEquals(5, observer.state.value.data)
        observer.close()
    }

    @Test
    fun synchronouslyCompletingFetchesDoNotStickInFlight() = runTest {
        val client = QueryClient(scope = CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined), clock = EpochClock { testScheduler.currentTime }, signals = RevalidationSignals.None)
        var calls = 0
        val observer = client.watch(key) { ++calls }
        observer.refetch()
        observer.refetch()
        assertEquals(3, calls)
        assertEquals(3, observer.state.value.data)
        observer.close()
    }

    @Test
    fun invalidationDuringAFetchTriggersAFreshFetch() = runTest {
        val client = client(QueryOptions(staleTimeMillis = 60_000))
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val observer = client.watch(key) { calls++; if (calls == 1) gate.await(); "v$calls" }
        runCurrent()
        client.invalidateQueries(key)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(2, calls, "the pre-invalidation response is not accepted as fresh")
        assertEquals("v2", observer.state.value.data)
        assertFalse(observer.state.value.isInvalidated)
        observer.close()
    }

    @Test
    fun optimisticWriteDuringAFetchIsNotOverwritten() = runTest {
        val client = client(QueryOptions(staleTimeMillis = 60_000))
        val gate = CompletableDeferred<Unit>()
        val observer = client.watch(key) { gate.await(); "server" }
        runCurrent()
        client.setQueryData(key, "optimistic")
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals("optimistic", observer.state.value.data)
        observer.close()
    }

    @Test
    fun setQueryDataKeepsTheQueryOptions() = runTest {
        val signals = FakeSignals()
        val client = client(signals = signals)
        var calls = 0
        val observer = client.watch(key, QueryOptions(staleTimeMillis = 60_000)) { ++calls }
        advanceUntilIdle()
        client.setQueryData(key, 99)
        signals.focus()
        advanceUntilIdle()
        assertEquals(1, calls, "fresh data with a 60 s stale time is not refetched on focus")
        assertEquals(99, observer.state.value.data)
        observer.close()
    }

    @Test
    fun queryKeysMatchByPrefixAndRoundTrip() {
        assertTrue(QueryKey("a", "b").startsWith(QueryKey("a")))
        assertFalse(QueryKey("a").startsWith(QueryKey("a", "b")))
        assertFalse(QueryKey("ab").startsWith(QueryKey("a")))
        val tricky = QueryKey("a,\"b", "]")
        assertEquals(tricky, QueryKey.decode(tricky.encode()))
        assertNull(QueryKey.decode("[]"))
    }
}
