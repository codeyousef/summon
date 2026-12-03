package codes.yousef.summon.adaptive.behavior

/**
 * Where the user is when ranking or clicking actions.
 *
 * @property route Current route, e.g. `/invoices`.
 * @property attributes Application-defined context such as `view=overdue`.
 */
data class AdaptiveContext(
    val route: String = "",
    val attributes: Map<String, String> = emptyMap()
) {
    /** Stable hash of the route alone. */
    val routeHash: Long get() = fnv1a(listOf(route))

    /** Stable hash of the route and every attribute. Raw values are never stored. */
    val contextHash: Long
        get() = fnv1a(listOf(route) + attributes.entries.sortedBy { it.key }.flatMap { listOf(it.key, it.value) })

    private companion object {
        /** 64-bit FNV-1a over length-prefixed parts, identical on every platform. */
        fun fnv1a(parts: List<String>): Long {
            var hash = -0x340d631b7bdddcdbL
            fun mix(byte: Int) {
                hash = hash xor (byte.toLong() and 0xff)
                hash *= 0x100000001b3L
            }
            parts.forEach { part ->
                val bytes = part.encodeToByteArray()
                bytes.size.let { size -> repeat(4) { shift -> mix(size ushr (shift * 8)) } }
                bytes.forEach { mix(it.toInt()) }
            }
            return hash
        }
    }
}
