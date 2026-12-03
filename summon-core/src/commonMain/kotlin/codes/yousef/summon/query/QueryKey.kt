package codes.yousef.summon.query

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Hierarchical identity of a cached query, e.g. `QueryKey("invoices", "overdue")`.
 *
 * Invalidation matches by prefix: invalidating `QueryKey("invoices")` also invalidates
 * `QueryKey("invoices", "overdue")`.
 */
class QueryKey(
    /** The key's parts, outermost first. */
    val parts: List<String>
) {
    /** Creates a key from [parts]. */
    constructor(vararg parts: String) : this(parts.toList())

    init {
        require(parts.isNotEmpty()) { "A query key needs at least one part" }
    }

    /** True if this key equals [prefix] or starts with all of its parts. */
    fun startsWith(prefix: QueryKey): Boolean =
        prefix.parts.size <= parts.size && prefix.parts.indices.all { parts[it] == prefix.parts[it] }

    /** Stable, unambiguous text form used for hydration payloads. */
    fun encode(): String = Json.encodeToString(partsSerializer, parts)

    /** Keys are equal when their parts are equal. */
    override fun equals(other: Any?): Boolean = other is QueryKey && other.parts == parts
    /** Hash of [parts]. */
    override fun hashCode(): Int = parts.hashCode()
    /** Diagnostic form. */
    override fun toString(): String = "QueryKey(${parts.joinToString()})"

    /** Parsing helpers for [QueryKey]. */
    companion object {
        private val partsSerializer = ListSerializer(String.serializer())

        /** Parses the output of [encode]; returns null for malformed input. */
        fun decode(encoded: String): QueryKey? =
            runCatching { Json.decodeFromString(partsSerializer, encoded) }.getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?.let(::QueryKey)
    }
}
