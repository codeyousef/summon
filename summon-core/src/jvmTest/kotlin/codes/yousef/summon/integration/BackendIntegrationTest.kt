package codes.yousef.summon.integration

import codes.yousef.summon.components.display.Text
import codes.yousef.summon.integration.ktor.KtorRenderer.Companion.respondSummonHydrated
import codes.yousef.summon.integration.ktor.KtorStreamingSupport
import codes.yousef.summon.integration.quarkus.QuarkusRenderer
import codes.yousef.summon.integration.quarkus.respondSummonPipeline
import codes.yousef.summon.integration.springboot.SpringBootRenderer
import codes.yousef.summon.integration.springboot.WebFluxRenderer
import codes.yousef.summon.integration.springboot.renderSummonPipeline
import codes.yousef.summon.security.PublicHydrationState
import codes.yousef.summon.ssr.middleware.RequestAttributeKey
import codes.yousef.summon.ssr.middleware.SsrPipeline
import codes.yousef.summon.ssr.middleware.provideAttribute
import codes.yousef.summon.ssr.middleware.redirectWhen
import codes.yousef.summon.ssr.middleware.requestAttribute
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.vertx.core.Vertx
import io.vertx.ext.web.Router
import jakarta.servlet.http.Cookie
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jsoup.Jsoup
import org.springframework.http.HttpCookie
import org.springframework.http.HttpStatus
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every server integration can embed public state, run SSR middleware, and stream components. */
class BackendIntegrationTest {
    private val state = PublicHydrationState("""{"queries":{},"theme":"dark"}""")
    private val user = RequestAttributeKey<String>("user")
    private val pipeline = SsrPipeline(
        provideAttribute(user) { it.cookies["session"]?.let { session -> "Dana ($session)" } },
        redirectWhen("/login") { call -> user !in call.context }
    )

    private fun embeddedState(html: String): String =
        Base64.getDecoder().decode(Jsoup.parse(html).getElementById("summon-state")!!.data().trim()).decodeToString()

    // --- Public hydration state ---

    @Test
    fun ktorEmbedsPublicState() = testApplication {
        routing { get("/") { call.respondSummonHydrated(state) { Text("ktor") } } }
        val html = client.get("/").bodyAsText()
        assertEquals(state.json, embeddedState(html))
    }

    @Test
    fun springServletAndWebFluxEmbedPublicState() {
        val servlet = SpringBootRenderer().renderHydrated(state, HttpStatus.OK) { Text("spring") }
        assertEquals(state.json, embeddedState(servlet.body!!))
        assertTrue(servlet.headers.getFirst("Content-Security-Policy").orEmpty().contains("default-src 'none'"))

        val response = MockHttpServletResponse()
        SpringBootRenderer().renderHydratedToResponse(response, state) { Text("spring") }
        assertEquals(state.json, embeddedState(response.contentAsString))

        val reactive = WebFluxRenderer().renderHydrated(state) { Text("webflux") }.block()!!
        assertEquals(state.json, embeddedState(reactive.body!!))
    }

    @Test
    fun quarkusEmbedsPublicStateAndRunsMiddleware() {
        val vertx = Vertx.vertx()
        try {
            val router = Router.router(vertx)
            router.get("/hydrated").handler { context -> QuarkusRenderer(context.response()).renderHydrated(state) { Text("quarkus") } }
            router.get("/app").handler { context ->
                CoroutineScope(Dispatchers.Default).launch {
                    context.respondSummonPipeline(pipeline) { Text("Hello ${requestAttribute(user)}") }
                }
            }
            val server = vertx.createHttpServer().requestHandler(router).listen(0).toCompletionStage().toCompletableFuture().get()
            val http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build()
            fun get(path: String, cookie: String? = null) = http.send(
                HttpRequest.newBuilder(URI("http://127.0.0.1:${server.actualPort()}$path")).apply { cookie?.let { header("Cookie", it) } }.build(),
                HttpResponse.BodyHandlers.ofString()
            )
            assertEquals(state.json, embeddedState(get("/hydrated").body()))

            val page = get("/app", "session=42")
            assertEquals(200, page.statusCode())
            assertContains(page.body(), "Hello Dana (42)")
            assertTrue(page.headers().firstValue("Content-Security-Policy").isPresent)
            val redirect = get("/app")
            assertEquals(302, redirect.statusCode())
            assertEquals("/login", redirect.headers().firstValue("Location").get())
        } finally {
            vertx.close().toCompletionStage().toCompletableFuture().get()
        }
    }

    // --- SSR middleware ---

    @Test
    fun springServletMiddlewareInjectsContextAndRedirects() = runBlocking {
        val signedIn = MockHttpServletRequest("GET", "/app/invoices").apply { setCookies(Cookie("session", "42")) }
        val page = signedIn.renderSummonPipeline(pipeline, state) { Text("Hello ${requestAttribute(user)}") }
        assertEquals(200, page.statusCode.value())
        assertContains(page.body!!, "Hello Dana (42)")
        assertEquals(state.json, embeddedState(page.body!!))

        val anonymous = MockHttpServletRequest("GET", "/app/invoices").renderSummonPipeline(pipeline) { Text("never") }
        assertEquals(302, anonymous.statusCode.value())
        assertEquals("/login", anonymous.headers.getFirst("Location"))
    }

    @Test
    fun webFluxMiddlewareInjectsContextAndRedirects() = runBlocking {
        val signedIn = MockServerHttpRequest.get("/app/invoices").cookie(HttpCookie("session", "7")).build()
        val page = signedIn.renderSummonPipeline(pipeline) { Text("Hello ${requestAttribute(user)}") }
        assertContains(page.body!!, "Hello Dana (7)")
        val anonymous = MockServerHttpRequest.get("/app/invoices").build().renderSummonPipeline(pipeline) { Text("never") }
        assertEquals(302, anonymous.statusCode.value())
    }

    // --- Streaming (previously composed outside the renderer's builder) ---

    @Test
    fun streamingPathsRenderComponents() = runBlocking {
        val ktorChunks = KtorStreamingSupport.createHtmlFlow { Text("Streamed via Ktor") }.toList().joinToString("")
        assertContains(ktorChunks, "Streamed via Ktor")
        assertTrue(ktorChunks.trimEnd().endsWith("</html>"))

        val servletResponse = MockHttpServletResponse()
        SpringBootRenderer().renderStream(servletResponse) { Text("Streamed via Spring") }
        assertContains(servletResponse.contentAsString, "Streamed via Spring")

        val webFlux = WebFluxRenderer().renderStream { Text("Streamed via WebFlux") }.block()!!
        assertContains(webFlux, "Streamed via WebFlux")
    }
}
