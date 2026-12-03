package codes.yousef.summon.aether

import codes.yousef.aether.core.Attributes
import codes.yousef.aether.core.Cookie
import codes.yousef.aether.core.Cookies
import codes.yousef.aether.core.Exchange
import codes.yousef.aether.core.Headers
import codes.yousef.aether.core.HttpMethod
import codes.yousef.aether.core.Request
import codes.yousef.aether.core.Response
import codes.yousef.summon.components.display.Text
import codes.yousef.summon.security.PublicHydrationState
import codes.yousef.summon.ssr.middleware.RequestAttributeKey
import codes.yousef.summon.ssr.middleware.SsrPipeline
import codes.yousef.summon.ssr.middleware.provideAttribute
import codes.yousef.summon.ssr.middleware.redirectWhen
import codes.yousef.summon.ssr.middleware.requestAttribute
import kotlinx.coroutines.runBlocking
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SummonAetherPagesTest {
    private val user = RequestAttributeKey<String>("user")
    private val pipeline = SsrPipeline(
        provideAttribute(user) { it.cookies["session"]?.let { session -> "Dana ($session)" } },
        redirectWhen("/login") { call -> user !in call.context }
    )

    @Test
    fun hydratedPagesEmbedPublicStateUnderStrictCsp() = runBlocking {
        val exchange = FakeExchange("/")
        val state = PublicHydrationState("""{"snapshot":{}}""")
        exchange.respondSummonHydrated(state) { Text("aether") }
        val html = exchange.response.body.toString()
        val encoded = Regex("""<script id="summon-state"[^>]*>([^<]+)</script>""").find(html)!!.groupValues[1]
        assertEquals(state.json, Base64.getDecoder().decode(encoded).decodeToString())
        assertTrue(exchange.response.headersSet["Content-Security-Policy"].orEmpty().contains("default-src 'none'"))
    }

    @Test
    fun middlewareContextReachesComposablesAndRedirectsShortCircuit() = runBlocking {
        val signedIn = FakeExchange("/app", cookies = mapOf("session" to "42"))
        signedIn.respondSummonPipeline(pipeline) { Text("Hello ${requestAttribute(user)}") }
        assertEquals(200, signedIn.response.statusCode)
        assertContains(signedIn.response.body.toString(), "Hello Dana (42)")

        val anonymous = FakeExchange("/app")
        anonymous.respondSummonPipeline(pipeline) { Text("never") }
        assertEquals(302, anonymous.response.statusCode)
        assertEquals("/login", anonymous.response.headersSet["Location"])
    }
}

private class FakeExchange(path: String, cookies: Map<String, String> = emptyMap()) : Exchange {
    override val request: Request = object : Request {
        override val method = HttpMethod.GET
        override val uri = path
        override val path = path
        override val query = ""
        override val headers = Headers(emptyMap())
        override val cookies = Cookies(cookies.mapValues { (name, value) -> Cookie(name, value) })
        override suspend fun bodyBytes(): ByteArray = byteArrayOf()
        override suspend fun bodyText(): String = ""
        override fun queryParameters(): Map<String, List<String>> = emptyMap()
        override fun queryParameter(name: String): String? = null
    }
    override val response = RecordingResponse()
    override val attributes = Attributes()
}

private class RecordingResponse : Response {
    override var statusCode: Int = 0
    override var statusMessage: String? = null
    override val headers = Headers.HeadersBuilder()
    override val cookies = mutableListOf<Cookie>()
    val body = StringBuilder()
    val headersSet = mutableMapOf<String, String>()
    override suspend fun write(data: ByteArray) { body.append(data.decodeToString()) }
    override suspend fun write(text: String) { body.append(text) }
    override suspend fun end() = Unit
    override fun setHeader(name: String, value: String) { headersSet[name] = value; headers.set(name, value) }
    override fun addHeader(name: String, value: String) { headersSet[name] = value; headers.add(name, value) }
    override fun setCookie(cookie: Cookie) { cookies.add(cookie) }
}
