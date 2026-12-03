package codes.yousef.summon.integration.springboot

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.security.PublicHydrationState
import codes.yousef.summon.ssr.middleware.SsrPipeline
import codes.yousef.summon.ssr.middleware.SsrRequest
import codes.yousef.summon.ssr.middleware.SsrResponse
import codes.yousef.summon.ssr.middleware.renderHydratedPage
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpHeaders
import org.springframework.http.ResponseEntity
import org.springframework.http.server.reactive.ServerHttpRequest

/** Converts a servlet request into the framework-neutral [SsrRequest]. */
fun HttpServletRequest.toSsrRequest(): SsrRequest = SsrRequest(
    method = method.uppercase(),
    path = requestURI.removePrefix(contextPath.orEmpty()).ifEmpty { "/" },
    queryParameters = parameterMap.mapValues { (_, values) -> values.toList() },
    headers = headerNames.toList().associateWith { name -> getHeaders(name).toList() },
    cookies = cookies.orEmpty().associate { it.name to it.value }
)

/** Converts a WebFlux request into the framework-neutral [SsrRequest]. */
fun ServerHttpRequest.toSsrRequest(): SsrRequest = SsrRequest(
    method = method.name().uppercase(),
    path = path.pathWithinApplication().value().ifEmpty { "/" },
    queryParameters = queryParams.mapValues { (_, values) -> values.toList() },
    headers = headers.mapValues { (_, values) -> values.toList() },
    cookies = cookies.mapValues { (_, values) -> values.first().value }
)

/** Converts a pipeline [SsrResponse] into a Spring [ResponseEntity] (servlet or WebFlux). */
fun SsrResponse.toResponseEntity(): ResponseEntity<String> {
    val springHeaders = HttpHeaders()
    headers.forEach { (name, value) -> springHeaders.add(name, value) }
    return ResponseEntity.status(status).headers(springHeaders).body(body)
}

/**
 * Runs [pipeline] for this servlet request and renders [content] as a hydrated page unless a
 * middleware short-circuits. Return the result from a `suspend` controller method.
 */
suspend fun HttpServletRequest.renderSummonPipeline(
    pipeline: SsrPipeline,
    publicState: PublicHydrationState? = null,
    lang: String = "en",
    dir: String = "ltr",
    content: @Composable () -> Unit
): ResponseEntity<String> = pipeline.renderHydratedPage(toSsrRequest(), publicState, lang, dir, content).toResponseEntity()

/**
 * Runs [pipeline] for this WebFlux request and renders [content] as a hydrated page unless a
 * middleware short-circuits. Return the result from a `suspend` handler.
 */
suspend fun ServerHttpRequest.renderSummonPipeline(
    pipeline: SsrPipeline,
    publicState: PublicHydrationState? = null,
    lang: String = "en",
    dir: String = "ltr",
    content: @Composable () -> Unit
): ResponseEntity<String> = pipeline.renderHydratedPage(toSsrRequest(), publicState, lang, dir, content).toResponseEntity()
