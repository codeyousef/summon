package codes.yousef.summon.network

import codes.yousef.summon.effects.HttpClient
import codes.yousef.summon.effects.HttpRequest
import codes.yousef.summon.effects.HttpResponse
import codes.yousef.summon.effects.createHttpClient

/**
 * Pluggable request/response transport.
 *
 * Application code (query fetchers, mutations, repositories) depends on this interface instead of
 * a concrete client, so the transport can be swapped (Ktor, OkHttp, a test double, a custom
 * protocol) without touching callers. Requests and responses use Summon's [HttpRequest] and
 * [HttpResponse] models.
 */
fun interface NetworkAdapter {
    /** Executes [request]; failures are reported by throwing (typically an `HttpError`). */
    suspend fun execute(request: HttpRequest): HttpResponse
}

/**
 * Observes or rewrites requests and responses at the adapter level (auth headers, tracing,
 * logging, retries, response mapping).
 */
fun interface NetworkInterceptor {
    /** Handles [request]; call [proceed] to continue to the next interceptor or the transport. */
    suspend fun intercept(request: HttpRequest, proceed: suspend (HttpRequest) -> HttpResponse): HttpResponse
}

/**
 * Returns an adapter that runs [interceptors] in order around this adapter. The first
 * interceptor sees the request first and the response last.
 */
fun NetworkAdapter.withInterceptors(interceptors: List<NetworkInterceptor>): NetworkAdapter {
    if (interceptors.isEmpty()) return this
    val transport = this
    return NetworkAdapter { request ->
        suspend fun proceed(index: Int, current: HttpRequest): HttpResponse =
            if (index == interceptors.size) {
                transport.execute(current)
            } else {
                interceptors[index].intercept(current) { next -> proceed(index + 1, next) }
            }
        proceed(0, request)
    }
}

/** Vararg form of [withInterceptors]. */
fun NetworkAdapter.withInterceptors(vararg interceptors: NetworkInterceptor): NetworkAdapter =
    withInterceptors(interceptors.toList())

/**
 * Default adapter backed by Summon's bounded platform [HttpClient] (`fetch` in browsers, the JDK
 * HTTP client on the JVM), keeping its byte limits, redirect, and CSRF policies.
 */
class HttpClientNetworkAdapter(private val client: HttpClient = createHttpClient()) : NetworkAdapter {
    override suspend fun execute(request: HttpRequest): HttpResponse = client.execute(request)
}

/** Interceptor that adds [name]: [value] to every request that does not already set it. */
fun defaultHeader(name: String, value: () -> String?): NetworkInterceptor = NetworkInterceptor { request, proceed ->
    val headerValue = value()
    if (headerValue == null || request.headers.keys.any { it.equals(name, ignoreCase = true) }) {
        proceed(request)
    } else {
        proceed(request.copy(headers = request.headers + (name to headerValue)))
    }
}
