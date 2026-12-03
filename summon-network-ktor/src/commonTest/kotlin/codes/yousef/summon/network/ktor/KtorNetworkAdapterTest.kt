package codes.yousef.summon.network.ktor

import codes.yousef.summon.effects.HttpError
import codes.yousef.summon.effects.HttpMethod
import codes.yousef.summon.effects.HttpRequest
import codes.yousef.summon.network.defaultHeader
import codes.yousef.summon.network.withInterceptors
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class KtorNetworkAdapterTest {
    @Test
    fun mapsRequestsAndResponsesBetweenSummonAndKtor() = runTest {
        var seen: io.ktor.client.request.HttpRequestData? = null
        var sentBody: String? = null
        val engine = MockEngine { request ->
            seen = request
            sentBody = request.body.toByteArray().decodeToString()
            respond("""{"queued":3}""", HttpStatusCode.Accepted, headersOf("Content-Type", "application/json"))
        }
        val adapter = KtorNetworkAdapter(HttpClient(engine))
        val response = adapter.execute(
            HttpRequest(
                url = "https://invoices.example/api/reminders",
                method = HttpMethod.POST,
                headers = mapOf("Content-Type" to "application/json", "X-Tenant" to "acme"),
                body = """{"minAmount":500}"""
            )
        )
        assertEquals(io.ktor.http.HttpMethod.Post, seen!!.method)
        assertEquals("acme", seen!!.headers["X-Tenant"])
        assertEquals("application/json", seen!!.body.contentType?.toString())
        assertEquals("""{"minAmount":500}""", sentBody)
        assertEquals(202, response.status)
        assertEquals("""{"queued":3}""", response.body)
        assertEquals("application/json", response.headers["Content-Type"])
    }

    @Test
    fun composesWithSummonInterceptors() = runTest {
        val engine = MockEngine { request -> respond(request.headers["Authorization"].orEmpty()) }
        val adapter = KtorNetworkAdapter(HttpClient(engine)).withInterceptors(defaultHeader("Authorization") { "Bearer t-1" })
        assertEquals("Bearer t-1", adapter.execute(HttpRequest("https://invoices.example/me")).body)
    }

    @Test
    fun transportFailuresAndOversizedBodiesUseSummonErrors() = runTest {
        val failing = KtorNetworkAdapter(HttpClient(MockEngine { error("connection reset") }))
        assertFailsWith<HttpError.NetworkError> { failing.execute(HttpRequest("https://invoices.example/")) }

        val large = KtorNetworkAdapter(HttpClient(MockEngine { respond("x".repeat(100)) }))
        assertFailsWith<HttpError.ResponseTooLarge> {
            large.execute(HttpRequest("https://invoices.example/", responseByteLimit = 10))
        }
    }

    @Test
    fun defaultAdapterUsesThePlatformEngine() {
        ktorNetworkAdapter()
    }
}
