package codes.yousef.summon.ssr.middleware

/**
 * Framework-neutral view of an incoming page request.
 *
 * @property method HTTP method, upper case.
 * @property path Request path without the query string.
 * @property queryParameters Query parameters by name.
 * @property headers Request headers; look them up with [header], which ignores case.
 * @property cookies Request cookies by name.
 */
data class SsrRequest(
    val method: String = "GET",
    val path: String,
    val queryParameters: Map<String, List<String>> = emptyMap(),
    val headers: Map<String, List<String>> = emptyMap(),
    val cookies: Map<String, String> = emptyMap()
) {
    /** First value of header [name], ignoring case. */
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()

    /** First value of query parameter [name]. */
    fun queryParameter(name: String): String? = queryParameters[name]?.firstOrNull()
}

/**
 * Typed key for a value that middleware injects into the [RequestContext].
 *
 * @property name Diagnostic name.
 */
class RequestAttributeKey<T : Any>(val name: String) {
    /** Diagnostic form. */
    override fun toString(): String = "RequestAttributeKey($name)"
}

/** Per-request values that middleware injects for the application to read while rendering. */
class RequestContext {
    private val values = mutableMapOf<RequestAttributeKey<*>, Any>()

    /** Stores [value] under [key], replacing any previous value. */
    operator fun <T : Any> set(key: RequestAttributeKey<T>, value: T) {
        values[key] = value
    }

    /** Returns the value stored under [key], or null. */
    operator fun <T : Any> get(key: RequestAttributeKey<T>): T? {
        @Suppress("UNCHECKED_CAST")
        return values[key] as T?
    }

    /** True if [key] has a value. */
    operator fun contains(key: RequestAttributeKey<*>): Boolean = key in values
}
