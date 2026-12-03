package codes.yousef.summon.integration.ktor

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.PlatformRenderer
import codes.yousef.summon.runtime.RenderingContextElement
import codes.yousef.summon.security.PublicHydrationState
import codes.yousef.summon.ssr.middleware.ProvideRequestContext
import codes.yousef.summon.ssr.middleware.SsrPipeline
import codes.yousef.summon.ssr.middleware.SsrRequest
import codes.yousef.summon.ssr.middleware.SsrResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.withCharset
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.util.toMap
import kotlinx.coroutines.withContext

/** Converts a Ktor call into the framework-neutral [SsrRequest]. */
fun ApplicationCall.toSsrRequest(): SsrRequest = SsrRequest(
    method = request.httpMethod.value.uppercase(),
    path = request.path(),
    queryParameters = request.queryParameters.toMap(),
    headers = request.headers.toMap(),
    cookies = request.cookies.rawCookies
)

/** Writes a pipeline [response] to this Ktor call. */
suspend fun ApplicationCall.respondSsr(response: SsrResponse) {
    var contentType = ContentType.Text.Html.withCharset(Charsets.UTF_8)
    response.headers.forEach { (name, value) ->
        if (name.equals(HttpHeaders.ContentType, ignoreCase = true)) {
            contentType = ContentType.parse(value)
        } else {
            this.response.header(name, value)
        }
    }
    respondText(response.body, contentType, HttpStatusCode.fromValue(response.status))
}

/**
 * Runs [pipeline] for this call and, unless a middleware short-circuits, renders [content] as a
 * hydrated private shell with the middleware's request context available to composables.
 *
 * @param publicState Audited public state to embed for hydration.
 */
suspend fun ApplicationCall.respondSummonPipeline(
    pipeline: SsrPipeline,
    publicState: PublicHydrationState? = null,
    lang: String = "en",
    dir: String = "ltr",
    content: @Composable () -> Unit
) {
    val response = pipeline.handle(toSsrRequest()) { call ->
        val renderer = PlatformRenderer()
        val document = withContext(RenderingContextElement(renderer)) {
            renderer.renderPrivateShell(publicState, lang, dir) {
                ProvideRequestContext(call.context, content)
            }
        }
        call.headers["Content-Security-Policy"] = document.contentSecurityPolicy
        document.html
    }
    respondSsr(response)
}
