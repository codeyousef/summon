package codes.yousef.summon.ssr.middleware

/**
 * State of one request as it flows through the middleware chain.
 *
 * @property request The incoming request.
 * @property context Values injected for the application to read while rendering.
 * @property headers Response headers, shared by every middleware and the renderer.
 */
class SsrCall internal constructor(
    val request: SsrRequest,
    val context: RequestContext,
    val headers: ResponseHeaders
) {
    /** Status used when the page renders; middleware may change it (e.g. 404). */
    var status: Int = 200

    /** Short-circuits the request with a redirect to [location]. */
    fun redirect(location: String, status: Int = 302): SsrResponse {
        require(status in 300..399) { "Redirect status must be 3xx" }
        headers["Location"] = location
        return SsrResponse(status, headers.all, "")
    }

    /** Short-circuits the request with a non-page response. */
    fun respond(status: Int, body: String = "", contentType: String = "text/plain; charset=utf-8"): SsrResponse {
        headers["Content-Type"] = contentType
        return SsrResponse(status, headers.all, body)
    }
}

/**
 * Intercepts a request before the page renders.
 *
 * Call `next()` to continue down the chain (and eventually render); return without calling it to
 * short-circuit, e.g. with [SsrCall.redirect]. Headers can be changed before or after `next()`.
 */
fun interface SsrMiddleware {
    /** Handles [call]; `next` runs the rest of the chain. */
    suspend fun intercept(call: SsrCall, next: suspend () -> SsrResponse): SsrResponse
}

/**
 * Ordered chain of [SsrMiddleware] ending in page rendering.
 *
 * @param middlewares Middleware in the order they see the request.
 */
class SsrPipeline(private val middlewares: List<SsrMiddleware>) {
    constructor(vararg middlewares: SsrMiddleware) : this(middlewares.toList())

    /**
     * Runs [request] through the chain. If no middleware short-circuits, [render] produces the
     * page body using the call's injected context; the response uses [SsrCall.status] and the
     * accumulated headers.
     */
    suspend fun handle(request: SsrRequest, render: suspend (SsrCall) -> String): SsrResponse {
        val call = SsrCall(request, RequestContext(), ResponseHeaders())
        suspend fun proceed(index: Int): SsrResponse {
            if (index == middlewares.size) {
                val body = render(call)
                if (call.headers["Content-Type"] == null) call.headers["Content-Type"] = "text/html; charset=utf-8"
                return SsrResponse(call.status, call.headers.all, body)
            }
            return middlewares[index].intercept(call) { proceed(index + 1) }
        }
        return proceed(0)
    }
}

/** Middleware that redirects to [location] whenever [shouldRedirect] holds, e.g. for auth checks. */
fun redirectWhen(location: String, status: Int = 302, shouldRedirect: (SsrCall) -> Boolean): SsrMiddleware =
    SsrMiddleware { call, next -> if (shouldRedirect(call)) call.redirect(location, status) else next() }

/** Middleware that sets [name] to [value] on every rendered or short-circuited response. */
fun responseHeader(name: String, value: String): SsrMiddleware = SsrMiddleware { call, next ->
    call.headers[name] = value
    next()
}

/** Middleware that computes a value from the request and injects it under [key]. */
fun <T : Any> provideAttribute(key: RequestAttributeKey<T>, compute: suspend (SsrRequest) -> T?): SsrMiddleware =
    SsrMiddleware { call, next ->
        compute(call.request)?.let { call.context[key] = it }
        next()
    }
