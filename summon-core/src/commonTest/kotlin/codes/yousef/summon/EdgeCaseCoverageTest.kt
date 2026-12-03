package codes.yousef.summon

import codes.yousef.summon.components.feedback.SuspenseResource
import codes.yousef.summon.core.time.EpochClock
import codes.yousef.summon.core.time.ManualEpochClock
import codes.yousef.summon.hydration.PublicStateSlices
import codes.yousef.summon.hydration.readHydratedPublicState
import codes.yousef.summon.query.QueryClient
import codes.yousef.summon.query.QueryKey
import codes.yousef.summon.query.QueryOptions
import codes.yousef.summon.query.QueryState
import codes.yousef.summon.query.QueryStatus
import codes.yousef.summon.query.RevalidationSignals
import codes.yousef.summon.query.dehydrate
import codes.yousef.summon.query.hydrate
import codes.yousef.summon.query.hydrateQueries
import codes.yousef.summon.query.withQueries
import codes.yousef.summon.security.PublicHydrationState
import codes.yousef.summon.ssr.middleware.RequestAttributeKey
import codes.yousef.summon.ssr.middleware.RequestContext
import codes.yousef.summon.ssr.middleware.ResponseCookie
import codes.yousef.summon.ssr.middleware.ResponseHeaders
import codes.yousef.summon.ssr.middleware.SsrMiddleware
import codes.yousef.summon.ssr.middleware.SsrPipeline
import codes.yousef.summon.ssr.middleware.SsrRequest
import codes.yousef.summon.ssr.middleware.SsrResponse
import codes.yousef.summon.state.mutableStateOf
import codes.yousef.summon.state.snapshot.AppStateSnapshot
import codes.yousef.summon.state.snapshot.SnapshotEntry
import codes.yousef.summon.state.snapshot.SnapshotSlice
import codes.yousef.summon.state.snapshot.StateSnapshotRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EdgeCaseCoverageTest {
    @Test
    fun cookiesRenderEveryAttributeVariant() {
        assertEquals("a=1; Path=/; SameSite=Strict", ResponseCookie("a", "1", secure = false, httpOnly = false, sameSite = ResponseCookie.SameSite.Strict).toHeaderValue())
        assertEquals("a=1; Max-Age=0; Path=/app; Domain=example.com; Secure; HttpOnly; SameSite=None",
            ResponseCookie("a", "1", maxAgeSeconds = 0, path = "/app", domain = "example.com", sameSite = ResponseCookie.SameSite.None).toHeaderValue())
        assertFailsWith<IllegalArgumentException> { ResponseCookie("", "1") }
        assertFailsWith<IllegalArgumentException> { ResponseCookie("a b", "1") }
        assertFailsWith<IllegalArgumentException> { ResponseCookie("a", "1", path = "relative") }
        assertFailsWith<IllegalArgumentException> { ResponseCookie("a", "1", domain = "") }
    }

    @Test
    fun responseHeadersAndRequestsBehaveCaseInsensitively() = runTest {
        val headers = ResponseHeaders()
        headers.append("X-A", "1")
        headers.append("x-a", "2")
        assertEquals("1", headers["X-A"])
        assertEquals(2, headers.all.size)
        headers["X-A"] = "3"
        assertEquals(listOf("X-A" to "3"), headers.all)
        headers.remove("x-a")
        assertNull(headers["X-A"])
        assertFailsWith<IllegalArgumentException> { headers.append("", "v") }
        assertFailsWith<IllegalArgumentException> { headers.append("Bad:Name", "v") }

        val request = SsrRequest(path = "/")
        assertNull(request.header("missing"))
        assertNull(request.queryParameter("missing"))
        assertNull(SsrResponse(200, emptyList(), "").location)

        val key = RequestAttributeKey<String>("k")
        val context = RequestContext()
        assertFalse(key in context)
        context[key] = "v"
        assertTrue(key in context)
        assertEquals("RequestAttributeKey(k)", key.toString())

        val response = SsrPipeline(SsrMiddleware { call, _ -> call.respond(503, "maintenance") }).handle(request) { error("not rendered") }
        assertEquals(503, response.status)
        assertEquals("text/plain; charset=utf-8", response.headers.first { it.first == "Content-Type" }.second)
        val preset = SsrPipeline(SsrMiddleware { call, next -> call.headers["Content-Type"] = "application/xhtml+xml"; next() }).handle(request) { "x" }
        assertEquals("application/xhtml+xml", preset.headers.single { it.first == "Content-Type" }.second)
        assertFailsWith<IllegalArgumentException> { SsrPipeline(SsrMiddleware { call, _ -> call.redirect("/x", 200) }).handle(request) { "" } }
    }

    @Test
    fun queryOptionsStatesAndRemovalEdgeCases() = runTest {
        assertFailsWith<IllegalArgumentException> { QueryOptions(staleTimeMillis = -1) }
        assertFailsWith<IllegalArgumentException> { QueryOptions(gcTimeMillis = -1) }
        assertFailsWith<IllegalArgumentException> { QueryOptions(refetchIntervalMillis = 0) }
        assertFailsWith<IllegalArgumentException> { QueryKey(emptyList()) }
        assertEquals("QueryKey(a, b)", QueryKey("a", "b").toString())
        assertFalse(QueryState<Int>().isLoading)
        assertTrue(QueryState<Int>(isFetching = true).isLoading)
        assertTrue(QueryState<Int>(status = QueryStatus.ERROR).isError)

        val client = QueryClient(
            scope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob()),
            clock = EpochClock { testScheduler.currentTime },
            signals = RevalidationSignals.None
        )
        assertFailsWith<IllegalStateException> { client.fetchQuery<Int>(QueryKey("boom")) { error("down") } }
        assertEquals(QueryStatus.ERROR, client.getQueryState<Int>(QueryKey("boom"))?.status)
        client.setQueryData(QueryKey("a", "1"), 1)
        client.setQueryData(QueryKey("a", "2"), 2)
        client.setQueryData(QueryKey("b"), 3)
        client.removeQueries(QueryKey("a"))
        assertNull(client.getQueryData<Int>(QueryKey("a", "1")))
        assertEquals(3, client.getQueryData<Int>(QueryKey("b")))
        val unserialized = client.watch(QueryKey("c")) { 9 }
        advanceUntilIdle()
        assertEquals(buildJsonObject { }, client.dehydrate(), "queries without serializers are not dehydrated")
        unserialized.close()
        client.hydrate(JsonPrimitive("not an object"))
        client.hydrate(buildJsonObject { put("[\"x\"]", JsonPrimitive(1)) })
        client.hydrate(buildJsonObject { put("[\"x\"]", buildJsonObject { put("data", 1) }) })
        PublicStateSlices.Empty.withQueries(client).hydrateQueries(client)
        client.close()
    }

    @Test
    fun slicesAndDocumentReadsOnTheJvmOrNode() {
        assertNull(PublicStateSlices.Empty["missing"])
        assertTrue(PublicStateSlices.from(PublicHydrationState("not json")).names.isEmpty())
        assertFailsWith<IllegalArgumentException> { PublicStateSlices.Empty.with("", JsonPrimitive(1)) }
        assertFailsWith<IllegalArgumentException> { PublicStateSlices.Empty.with("x".repeat(65), JsonPrimitive(1)) }
        PublicStateSlices.fromDocument()
        readHydratedPublicState()
    }

    @Test
    fun snapshotCodecAndRegistryGuards() {
        assertNull(AppStateSnapshot.fromJson(null))
        assertNull(AppStateSnapshot.fromJson(JsonPrimitive(1)))
        val unsupported = buildJsonObject { put("schemaVersion", 2); put("instanceId", "x"); put("entries", buildJsonObject { }) }
        assertNull(AppStateSnapshot.fromJson(unsupported))
        val snapshot = AppStateSnapshot(instanceId = "a", entries = mapOf("k" to SnapshotEntry(JsonPrimitive(1), 1, "a"), "other" to SnapshotEntry(JsonPrimitive(2), 1, "a")))
        assertEquals(setOf("k"), snapshot.slice(SnapshotSlice.keys("k")).entries.keys)
        assertEquals(2, snapshot.slice(SnapshotSlice.All).entries.size)

        assertFailsWith<IllegalArgumentException> { StateSnapshotRegistry(" ") }
        val registry = StateSnapshotRegistry("a")
        val state = mutableStateOf(1)
        registry.register("k", state, Int.serializer())
        assertFailsWith<IllegalArgumentException> { registry.register("k", mutableStateOf(2), Int.serializer()) }
        assertTrue(registry.restore(AppStateSnapshot(instanceId = "b", entries = mapOf("unknown" to SnapshotEntry(JsonPrimitive(1), 1, "b")))).applied.isEmpty())
        val unregister = registry.register("j", mutableStateOf(0), Int.serializer())
        unregister()
        unregister()
    }

    @Test
    fun suspenseResourcesRefreshAndClocksAdvance() {
        val ready = SuspenseResource.ready(5)
        assertTrue(ready.isSettled)
        ready.refresh()
        assertEquals(5, ready.read(), "a ready resource has no loader to refresh")
        val clock = ManualEpochClock(10)
        clock.advanceBy(5)
        assertEquals(15, clock.nowMillis())
        assertFailsWith<IllegalArgumentException> { clock.advanceBy(-1) }
        assertTrue(EpochClock.System.nowMillis() > 0)
    }
}

class SuspenseResourceLifecycleTest {
    @Test
    fun loadingResourcesSuspendSettleFailAndRefresh() = runTest {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())
        var attempt = 0
        val resource = SuspenseResource.load(scope) { attempt++; if (attempt == 1) error("first load fails") else "loaded" }
        assertFalse(resource.isSettled)
        assertFailsWith<RuntimeException> { resource.read() }          // starts loading and suspends
        assertFailsWith<RuntimeException> { resource.read() }          // still loading
        advanceUntilIdle()
        assertTrue(resource.isSettled)
        assertEquals("first load fails", assertFailsWith<IllegalStateException> { resource.read() }.message)
        resource.refresh()
        assertFalse(resource.isSettled)
        assertFailsWith<RuntimeException> { resource.read() }
        advanceUntilIdle()
        assertEquals("loaded", resource.read())
        assertEquals(2, attempt)
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
    }

    @Test
    fun reWatchingAKeyUpdatesItsFetcher() = runTest {
        val client = QueryClient(
            scope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob()),
            clock = EpochClock { testScheduler.currentTime },
            signals = RevalidationSignals.None
        )
        val first = client.watch(QueryKey("k"), serializer = Int.serializer()) { 1 }
        advanceUntilIdle()
        val second = client.watch(QueryKey("k"), QueryOptions(staleTimeMillis = 0), Int.serializer()) { 2 }
        second.refetch()
        advanceUntilIdle()
        assertEquals(2, second.state.value.data)
        first.close(); second.close(); client.close()
    }
}

class SystemClockTest {
    @Test
    fun systemClockIsAWallClockOnEveryPlatform() {
        // Regression: on WASM the clock was the runtime's frozen callback clock (always 0), which
        // froze query staleness and adaptive decay and cooldowns.
        assertTrue(EpochClock.System.nowMillis() > 1_600_000_000_000L)
    }
}
