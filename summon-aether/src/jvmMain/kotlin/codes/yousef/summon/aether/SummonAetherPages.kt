package codes.yousef.summon.aether

import codes.yousef.aether.core.Exchange
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.PlatformRenderer
import codes.yousef.summon.security.PublicHydrationState
import codes.yousef.summon.ssr.middleware.SsrPipeline
import codes.yousef.summon.ssr.middleware.SsrRequest
import codes.yousef.summon.ssr.middleware.SsrResponse
import codes.yousef.summon.ssr.middleware.renderHydratedPage

/**
 * Renders a hydrated page (strict-CSP private shell plus client hydration metadata) and embeds
 * audited [publicState], e.g. `PublicStateSlices` for query, snapshot, or adaptive hydration.
 */
suspend fun Exchange.respondSummonHydrated(
    publicState: PublicHydrationState? = null,
    status: Int = 200,
    lang: String = "en",
    dir: String = "ltr",
    content: @Composable () -> Unit
) {
    val renderer = PlatformRenderer()
    val document = withRenderingContext(renderer) { renderer.renderPrivateShell(publicState, lang, dir, content) }
    response.setHeader("Content-Security-Policy", document.contentSecurityPolicy)
    respondHtml(status, document.html)
}

/** Converts an Aether exchange into the framework-neutral [SsrRequest]. */
fun Exchange.toSsrRequest(): SsrRequest = SsrRequest(
    method = request.method.name.uppercase(),
    path = request.path.ifEmpty { "/" },
    queryParameters = request.queryParameters(),
    headers = request.headers.toMap(),
    cookies = request.cookies.all().associate { it.name to it.value }
)

/** Writes a pipeline [response] to this exchange. */
suspend fun Exchange.respondSsr(response: SsrResponse) {
    this.response.statusCode = response.status
    response.headers.forEach { (name, value) -> this.response.addHeader(name, value) }
    this.response.write(response.body)
    this.response.end()
}

/**
 * Runs [pipeline] for this exchange and renders [content] as a hydrated page unless a middleware
 * short-circuits, with the middleware's request context available to composables.
 */
suspend fun Exchange.respondSummonPipeline(
    pipeline: SsrPipeline,
    publicState: PublicHydrationState? = null,
    lang: String = "en",
    dir: String = "ltr",
    content: @Composable () -> Unit
) = respondSsr(pipeline.renderHydratedPage(toSsrRequest(), publicState, lang, dir, content))
