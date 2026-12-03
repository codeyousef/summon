package codes.yousef.summon.ssr.middleware

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SsrPipelineTest {
    private val userKey = RequestAttributeKey<String>("user")

    @Test
    fun middlewareRunsInOrderAndRendersWithInjectedContext() = runTest {
        val order = mutableListOf<String>()
        val pipeline = SsrPipeline(
            SsrMiddleware { _, next -> order += "a:before"; next().also { order += "a:after" } },
            provideAttribute(userKey) { it.cookies["session"]?.let { session -> "user-$session" } },
            SsrMiddleware { _, next -> order += "b"; next() }
        )
        val response = pipeline.handle(SsrRequest(path = "/invoices", cookies = mapOf("session" to "42"))) { call ->
            order += "render"
            "<p>${call.context[userKey]}</p>"
        }
        assertEquals(listOf("a:before", "b", "render", "a:after"), order)
        assertEquals(200, response.status)
        assertEquals("<p>user-42</p>", response.body)
        assertEquals("text/html; charset=utf-8", response.headers.first { it.first == "Content-Type" }.second)
    }

    @Test
    fun redirectShortCircuitsBeforeRendering() = runTest {
        var rendered = false
        val pipeline = SsrPipeline(redirectWhen("/login") { it.request.cookies["session"] == null })
        val response = pipeline.handle(SsrRequest(path = "/invoices")) { rendered = true; "" }
        assertFalse(rendered)
        assertEquals(302, response.status)
        assertEquals("/login", response.location)
    }

    @Test
    fun middlewareCanSetHeadersCookiesAndStatus() = runTest {
        val pipeline = SsrPipeline(
            responseHeader("Cache-Control", "no-store"),
            SsrMiddleware { call, next ->
                call.headers.setCookie(ResponseCookie("theme", "dark", maxAgeSeconds = 3600))
                if (call.request.path == "/missing") call.status = 404
                next()
            }
        )
        val response = pipeline.handle(SsrRequest(path = "/missing")) { "not found page" }
        assertEquals(404, response.status)
        assertTrue(response.headers.contains("Cache-Control" to "no-store"))
        assertTrue(response.headers.contains("Set-Cookie" to "theme=dark; Max-Age=3600; Path=/; Secure; HttpOnly; SameSite=Lax"))
    }

    @Test
    fun outerMiddlewareCanAdjustTheRenderedResponse() = runTest {
        val pipeline = SsrPipeline(SsrMiddleware { _, next -> next().let { it.copy(headers = it.headers + ("X-Rendered" to "1")) } })
        val response = pipeline.handle(SsrRequest(path = "/")) { "ok" }
        assertTrue(response.headers.contains("X-Rendered" to "1"))
    }

    @Test
    fun headerInjectionIsRejected() {
        val headers = ResponseHeaders()
        assertFailsWith<IllegalArgumentException> { headers["X-Test"] = "a\r\nSet-Cookie: x=1" }
        assertFailsWith<IllegalArgumentException> { headers["Bad Name"] = "v" }
        assertFailsWith<IllegalArgumentException> { ResponseCookie("id", "a;b") }
        assertFailsWith<IllegalArgumentException> { ResponseCookie("id", "v", secure = false, sameSite = ResponseCookie.SameSite.None) }
        assertFailsWith<IllegalArgumentException> { ResponseCookie("id", "v", path = "/; Domain=evil.test") }
        assertFailsWith<IllegalArgumentException> { ResponseCookie("id", "v", domain = "a.test; Secure") }
    }

    @Test
    fun requestLookupsIgnoreHeaderCase() {
        val request = SsrRequest(path = "/", headers = mapOf("Accept-Language" to listOf("ar")), queryParameters = mapOf("page" to listOf("2")))
        assertEquals("ar", request.header("accept-language"))
        assertEquals("2", request.queryParameter("page"))
    }
}
