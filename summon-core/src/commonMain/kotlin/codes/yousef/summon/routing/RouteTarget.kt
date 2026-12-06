package codes.yousef.summon.routing

/**
 * Decoded query-string parameters of the current route, bounded in size and parameter count.
 *
 * Values are percent-decoded (`+` decodes to a space). A name may repeat; [get] returns the first
 * value and [all] returns every value in order.
 */
class QueryParameters private constructor(private val values: Map<String, List<String>>) {
    /** First value of [name], or null. */
    operator fun get(name: String): String? = values[name]?.firstOrNull()

    /** Every value of [name], in order. */
    fun all(name: String): List<String> = values[name].orEmpty()

    /** First value of [name], or [defaultValue]. */
    fun getOrDefault(name: String, defaultValue: String): String = get(name) ?: defaultValue

    /** Parameter names, in first-seen order. */
    val names: Set<String> get() = values.keys

    /** True when there are no parameters. */
    fun isEmpty(): Boolean = values.isEmpty()

    /** All parameters as a map of name to values. */
    fun asMap(): Map<String, List<String>> = values

    /** The canonical percent-encoded form, without the leading `?`. */
    fun encode(): String = values.entries.joinToString("&") { (name, list) ->
        list.joinToString("&") { value -> "${encodeComponent(name)}=${encodeComponent(value)}" }
    }

    /** Equal when both hold the same names and values in the same order. */
    override fun equals(other: Any?): Boolean = other is QueryParameters && other.values == values

    /** Hash consistent with [equals]. */
    override fun hashCode(): Int = values.hashCode()

    /** Debug form showing the encoded query. */
    override fun toString(): String = "QueryParameters(${encode()})"

    /** Factories and limits. */
    companion object {
        /** Largest accepted raw query string. */
        const val MAX_QUERY_BYTES: Int = 2_048

        /** Largest accepted number of name/value pairs. */
        const val MAX_PARAMETERS: Int = 64

        /** No parameters. */
        val Empty: QueryParameters = QueryParameters(emptyMap())

        /** Builds parameters from name/value pairs. */
        fun of(vararg pairs: Pair<String, String>): QueryParameters {
            require(pairs.size <= MAX_PARAMETERS) { "At most $MAX_PARAMETERS query parameters are allowed" }
            val map = LinkedHashMap<String, MutableList<String>>()
            pairs.forEach { (name, value) ->
                require(name.isNotEmpty() && name.none { it.code < 0x20 || it.code == 0x7f }) { "Invalid query parameter name" }
                require(value.none { it.code < 0x20 || it.code == 0x7f }) { "Invalid query parameter value" }
                map.getOrPut(name) { mutableListOf() } += value
            }
            return QueryParameters(map)
        }

        /**
         * Parses a raw query string (with or without the leading `?`). Returns null when it is too
         * large, has too many parameters, contains a fragment, or decodes to invalid text or
         * control characters.
         */
        fun parse(raw: String): QueryParameters? {
            val query = raw.removePrefix("?")
            if (query.isEmpty()) return Empty
            if ('#' in query || query.encodeToByteArray().size > MAX_QUERY_BYTES) return null
            val pairs = query.split('&').filter { it.isNotEmpty() }
            if (pairs.size > MAX_PARAMETERS) return null
            val map = LinkedHashMap<String, MutableList<String>>()
            for (pair in pairs) {
                val separator = pair.indexOf('=')
                val name = decodeComponent(if (separator < 0) pair else pair.substring(0, separator)) ?: return null
                val value = decodeComponent(if (separator < 0) "" else pair.substring(separator + 1)) ?: return null
                if (name.isEmpty()) continue
                if (name.any { it.code < 0x20 || it.code == 0x7f } || value.any { it.code < 0x20 || it.code == 0x7f }) return null
                map.getOrPut(name) { mutableListOf() } += value
            }
            return QueryParameters(map)
        }

        private const val UNRESERVED = "-._~"

        internal fun encodeComponent(value: String): String = buildString {
            for (byte in value.encodeToByteArray()) {
                val char = (byte.toInt() and 0xff).toChar()
                if (char.isLetterOrDigit() && char.code < 0x80 || char in UNRESERVED) append(char)
                else append('%').append(HEX[(byte.toInt() shr 4) and 0xf]).append(HEX[byte.toInt() and 0xf])
            }
        }

        private const val HEX = "0123456789ABCDEF"

        private fun decodeComponent(value: String): String? {
            if ('%' !in value && '+' !in value) return value
            val bytes = ArrayList<Byte>(value.length)
            var index = 0
            while (index < value.length) {
                when (val character = value[index]) {
                    '+' -> { bytes += ' '.code.toByte(); index++ }
                    '%' -> {
                        if (index + 2 >= value.length) return null
                        val high = value[index + 1].digitToIntOrNull(16) ?: return null
                        val low = value[index + 2].digitToIntOrNull(16) ?: return null
                        bytes += ((high shl 4) or low).toByte()
                        index += 3
                    }
                    else -> { character.toString().encodeToByteArray().forEach { bytes += it }; index++ }
                }
            }
            return try {
                bytes.toByteArray().decodeToString(throwOnInvalidSequence = true)
            } catch (_: CharacterCodingException) {
                null
            }
        }
    }
}

/**
 * A validated same-origin navigation target: an [InternalRoutePath] plus optional [QueryParameters].
 * Fragments are not accepted.
 */
class RouteTarget private constructor(
    /** The validated path. */
    val path: InternalRoutePath,
    /** The decoded query parameters. */
    val query: QueryParameters
) {
    /** Path and canonical query, suitable for browser history. */
    val encoded: String = if (query.isEmpty()) path.encodedPath else "${path.encodedPath}?${query.encode()}"

    /** Equal when the canonical [encoded] forms match. */
    override fun equals(other: Any?): Boolean = other is RouteTarget && other.encoded == encoded

    /** Hash consistent with [equals]. */
    override fun hashCode(): Int = encoded.hashCode()

    /** The canonical [encoded] form. */
    override fun toString(): String = encoded

    /** Parsers. */
    companion object {
        /** Parses `/path` or `/path?query`; returns null for anything unsafe or malformed. */
        fun parse(value: String): RouteTarget? {
            if ('#' in value) return null
            val separator = value.indexOf('?')
            val path = InternalRoutePath.parse(if (separator < 0) value else value.substring(0, separator)) ?: return null
            val query = if (separator < 0) QueryParameters.Empty else QueryParameters.parse(value.substring(separator + 1)) ?: return null
            return RouteTarget(path, query)
        }

        /** Builds a target from a browser location's `pathname` and `search`. */
        fun fromLocation(pathname: String, search: String): RouteTarget? = parse(pathname + search)
    }
}

private const val QUERY_DISABLED_MESSAGE =
    "Router navigation accepts same-origin paths without fragments; query strings need acceptQueryParameters()"

/** Validates a navigation [value]; query strings are only allowed when [acceptsQuery]. */
internal fun requireNavigationTarget(value: String, acceptsQuery: Boolean): RouteTarget {
    val target = requireNotNull(RouteTarget.parse(value)) {
        "Router navigation accepts same-origin paths, optionally with a query string, without fragments"
    }
    require(acceptsQuery || target.query.isEmpty()) { QUERY_DISABLED_MESSAGE }
    return target
}

/** Parses an internally produced target, dropping a query the router does not accept. */
internal fun navigationTargetOrNull(value: String, acceptsQuery: Boolean): RouteTarget? =
    RouteTarget.parse(value)?.takeIf { acceptsQuery || it.query.isEmpty() }

/** The router's view of a browser location: the search string only counts when [acceptsQuery]. */
internal fun locationTarget(pathname: String, search: String, acceptsQuery: Boolean): RouteTarget? =
    RouteTarget.fromLocation(pathname, if (acceptsQuery) search else "")
