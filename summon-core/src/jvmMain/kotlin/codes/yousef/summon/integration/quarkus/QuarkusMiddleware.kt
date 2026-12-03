package codes.yousef.summon.integration.quarkus

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.security.PublicHydrationState
import codes.yousef.summon.ssr.middleware.SsrPipeline
import codes.yousef.summon.ssr.middleware.SsrRequest
import codes.yousef.summon.ssr.middleware.SsrResponse
import codes.yousef.summon.ssr.middleware.renderHydratedPage
import io.vertx.ext.web.RoutingContext

/** Converts a Vert.x/Quarkus routing context into the framework-neutral [SsrRequest]. */
fun RoutingContext.toSsrRequest(): SsrRequest = SsrRequest(
    method = request().method().name().uppercase(),
    path = normalizedPath().ifEmpty { "/" },
    queryParameters = queryParams().names().associateWith { queryParams().getAll(it) },
    headers = request().headers().names().associateWith { request().headers().getAll(it) },
    cookies = request().cookies().associate { it.name to it.value }
)

/** Writes a pipeline [response] to this routing context. */
fun RoutingContext.respondSsr(response: SsrResponse) {
    val httpResponse = response().setStatusCode(response.status)
    response.headers.forEach { (name, value) -> httpResponse.headers().add(name, value) }
    httpResponse.end(response.body)
}

/**
 * Runs [pipeline] for this request and renders [content] as a hydrated page unless a middleware
 * short-circuits. Call it from a coroutine (for example a Quarkus `suspend` route).
 */
suspend fun RoutingContext.respondSummonPipeline(
    pipeline: SsrPipeline,
    publicState: PublicHydrationState? = null,
    lang: String = "en",
    dir: String = "ltr",
    content: @Composable () -> Unit
) = respondSsr(pipeline.renderHydratedPage(toSsrRequest(), publicState, lang, dir, content))
