package codes.yousef.summon.ssr.middleware

/**
 * A cookie to set on the response.
 *
 * @property name Cookie name (an RFC 6265 token).
 * @property value Cookie value; must not contain separators, whitespace, or control characters.
 * @property maxAgeSeconds Lifetime in seconds, or null for a session cookie.
 * @property path Path scope.
 * @property domain Domain scope, or null for host-only.
 * @property secure Send only over HTTPS.
 * @property httpOnly Hide from page scripts.
 * @property sameSite SameSite policy.
 */
data class ResponseCookie(
    val name: String,
    val value: String,
    val maxAgeSeconds: Long? = null,
    val path: String = "/",
    val domain: String? = null,
    val secure: Boolean = true,
    val httpOnly: Boolean = true,
    val sameSite: SameSite = SameSite.Lax
) {
    /** SameSite cookie attribute values. */
    enum class SameSite { Strict, Lax, None }

    init {
        require(name.isNotEmpty() && name.all { it.isCookieTokenChar() }) { "Invalid cookie name" }
        require(value.all { it.isCookieValueChar() }) { "Invalid cookie value" }
        require(sameSite != SameSite.None || secure) { "SameSite=None cookies must be Secure" }
        require(path.startsWith("/") && path.all { it.isCookieValueChar() }) { "Invalid cookie path" }
        require(domain == null || (domain.isNotEmpty() && domain.all { it.isCookieValueChar() })) { "Invalid cookie domain" }
    }

    /** The `Set-Cookie` header value. */
    fun toHeaderValue(): String = buildString {
        append(name).append('=').append(value)
        maxAgeSeconds?.let { append("; Max-Age=").append(it) }
        append("; Path=").append(path)
        domain?.let { append("; Domain=").append(it) }
        if (secure) append("; Secure")
        if (httpOnly) append("; HttpOnly")
        append("; SameSite=").append(sameSite.name)
    }

    private companion object {
        fun Char.isCookieTokenChar(): Boolean = code in 0x21..0x7e && this !in "()<>@,;:\\\"/[]?={}"
        fun Char.isCookieValueChar(): Boolean = code in 0x21..0x7e && this !in "\",;\\"
    }
}

/**
 * Mutable response headers shared by every middleware in a request.
 * Header names and values are validated to prevent response splitting.
 */
class ResponseHeaders {
    private val entries = mutableListOf<Pair<String, String>>()

    /** All headers in insertion order. */
    val all: List<Pair<String, String>> get() = entries.toList()

    /** Replaces every value of [name] with [value]. */
    operator fun set(name: String, value: String) {
        remove(name)
        append(name, value)
    }

    /** Adds a value for [name], keeping existing ones. */
    fun append(name: String, value: String) {
        require(name.isNotEmpty() && name.all { it.code in 0x21..0x7e && it != ':' }) { "Invalid header name" }
        require(value.none { it == '\r' || it == '\n' }) { "Header values cannot contain line breaks" }
        entries += name to value
    }

    /** Removes every value of [name], ignoring case. */
    fun remove(name: String) {
        entries.removeAll { it.first.equals(name, ignoreCase = true) }
    }

    /** First value of [name], ignoring case. */
    operator fun get(name: String): String? = entries.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second

    /** Adds a `Set-Cookie` header for [cookie]. */
    fun setCookie(cookie: ResponseCookie) = append("Set-Cookie", cookie.toHeaderValue())
}

/**
 * Final result of the SSR pipeline, ready to be written by a server integration.
 *
 * @property status HTTP status code.
 * @property headers Response headers.
 * @property body Response body (rendered HTML for pages, empty for redirects).
 */
data class SsrResponse(
    val status: Int,
    val headers: List<Pair<String, String>>,
    val body: String
) {
    /** Redirect target, if this response is a redirect. */
    val location: String? get() = headers.firstOrNull { it.first.equals("Location", ignoreCase = true) }?.second
}
