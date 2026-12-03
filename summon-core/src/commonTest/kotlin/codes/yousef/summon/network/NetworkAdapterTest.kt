package codes.yousef.summon.network

import codes.yousef.summon.effects.HttpRequest
import codes.yousef.summon.effects.HttpResponse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class NetworkAdapterTest {
    private val echo = NetworkAdapter { request ->
        HttpResponse(200, "OK", request.headers, request.url)
    }

    @Test
    fun interceptorsWrapTheTransportInOrder() = runTest {
        val trace = mutableListOf<String>()
        val adapter = echo.withInterceptors(
            NetworkInterceptor { request, proceed -> trace += "outer"; proceed(request).also { trace += "outer-done" } },
            NetworkInterceptor { request, proceed -> trace += "inner"; proceed(request.copy(url = request.url + "?v=2")) }
        )
        val response = adapter.execute(HttpRequest("/api/invoices"))
        assertEquals("/api/invoices?v=2", response.body)
        assertEquals(listOf("outer", "inner", "outer-done"), trace)
    }

    @Test
    fun interceptorsCanShortCircuitAndMapResponses() = runTest {
        val cached = HttpResponse(200, "OK", emptyMap(), "cached")
        val adapter = echo.withInterceptors(
            NetworkInterceptor { request, proceed -> if (request.url == "/hit") cached else proceed(request) },
            NetworkInterceptor { request, proceed -> proceed(request).copy(status = 299) }
        )
        assertEquals("cached", adapter.execute(HttpRequest("/hit")).body)
        assertEquals(299, adapter.execute(HttpRequest("/miss")).status)
    }

    @Test
    fun defaultHeaderAddsOnlyMissingHeaders() = runTest {
        var token: String? = "t-1"
        val adapter = echo.withInterceptors(defaultHeader("Authorization") { token?.let { "Bearer $it" } })
        assertEquals("Bearer t-1", adapter.execute(HttpRequest("/")).headers["Authorization"])
        val explicit = adapter.execute(HttpRequest("/", headers = mapOf("authorization" to "Basic x")))
        assertEquals(mapOf("authorization" to "Basic x"), explicit.headers)
        token = null
        assertEquals(emptyMap(), adapter.execute(HttpRequest("/")).headers)
    }

    @Test
    fun noInterceptorsReturnsTheSameAdapter() {
        assertEquals(echo, echo.withInterceptors(emptyList()))
    }
}

class CustomTransportInjectionTest {
    /** An in-memory "protocol" a host app might inject instead of WebSockets. */
    private class LoopbackFactory : MessageTransportFactory {
        val opened = mutableListOf<String>()
        override fun open(url: String): MessageTransport {
            opened += url
            val channel = kotlinx.coroutines.flow.MutableSharedFlow<String>(replay = 8)
            return object : MessageTransport {
                override val incoming = channel
                override suspend fun send(message: String) { channel.emit("echo:$message") }
                override fun close() = Unit
            }
        }
    }

    /** Application code that depends only on the factory abstraction. */
    private suspend fun syncInvoices(factory: MessageTransportFactory): String {
        val transport = factory.open("custom://invoices")
        transport.send("sync")
        return transport.incoming.first().also { transport.close() }
    }

    @Test
    fun applicationCodeRunsOverAnInjectedTransport() = runTest {
        val factory = LoopbackFactory()
        assertEquals("echo:sync", syncInvoices(factory))
        assertEquals(listOf("custom://invoices"), factory.opened)
    }
}
