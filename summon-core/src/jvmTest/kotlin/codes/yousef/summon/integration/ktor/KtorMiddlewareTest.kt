package codes.yousef.summon.integration.ktor

import codes.yousef.summon.components.display.Text
import codes.yousef.summon.ssr.middleware.RequestAttributeKey
import codes.yousef.summon.ssr.middleware.SsrPipeline
import codes.yousef.summon.ssr.middleware.provideAttribute
import codes.yousef.summon.ssr.middleware.redirectWhen
import codes.yousef.summon.ssr.middleware.requestAttribute
import codes.yousef.summon.ssr.middleware.responseHeader
import io.ktor.client.request.cookie
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KtorMiddlewareTest {
    private val user = RequestAttributeKey<String>("user")
    private val pipeline = SsrPipeline(
        provideAttribute(user) { request -> request.cookies["session"]?.let { "Dana (session $it)" } },
        redirectWhen("/login") { call -> call.request.path.startsWith("/app") && user !in call.context },
        responseHeader("Cache-Control", "private, no-store")
    )

    @Test
    fun middlewareContextReachesComposablesAndRedirectsShortCircuit() = testApplication {
        routing {
            get("/{...}") {
                call.respondSummonPipeline(pipeline) { Text("Signed in as ${requestAttribute(user) ?: "guest"}") }
            }
        }
        val client = createClient { followRedirects = false }

        val page = client.get("/app/invoices") { cookie("session", "42") }
        assertEquals(HttpStatusCode.OK, page.status)
        assertContains(page.bodyAsText(), "Signed in as Dana (session 42)")
        assertEquals("private, no-store", page.headers["Cache-Control"])
        assertTrue(page.headers["Content-Security-Policy"].orEmpty().contains("default-src 'none'"))

        val anonymous = client.get("/app/invoices")
        assertEquals(HttpStatusCode.Found, anonymous.status)
        assertEquals("/login", anonymous.headers["Location"])

        val public = client.get("/pricing")
        assertContains(public.bodyAsText(), "Signed in as guest")
    }
}
