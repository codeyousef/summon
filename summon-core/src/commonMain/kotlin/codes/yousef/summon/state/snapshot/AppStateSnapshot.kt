package codes.yousef.summon.state.snapshot

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Version metadata and value of one registered state.
 *
 * @property value Serialized state value.
 * @property revision Lamport timestamp of the last write; higher means causally later.
 * @property updatedBy Instance that made the last write.
 */
@Serializable
data class SnapshotEntry(
    val value: JsonElement,
    val revision: Long,
    val updatedBy: String
)

/**
 * Serializable image of an application's registered state, transferable between instances
 * (server → client, tab → tab, device → device).
 *
 * @property schemaVersion Snapshot format version.
 * @property instanceId Instance that produced the snapshot.
 * @property entries Entries by state key.
 */
@Serializable
data class AppStateSnapshot(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val instanceId: String,
    val entries: Map<String, SnapshotEntry>
) {
    /** Encodes this snapshot as JSON text. */
    fun encode(): String = codec.encodeToString(serializer(), this)

    /** Returns a snapshot containing only the entries [slice] includes. */
    fun slice(slice: SnapshotSlice): AppStateSnapshot = copy(entries = entries.filterKeys(slice::includes))

    /** Codec and version constants for [AppStateSnapshot]. */
    companion object {
        /** The snapshot format this version reads and writes. */
        const val CURRENT_SCHEMA_VERSION: Int = 1

        private val codec = Json { ignoreUnknownKeys = true }

        /** Decodes [text]; returns null for malformed input or an unsupported schema version. */
        fun decode(text: String): AppStateSnapshot? = runCatching { codec.decodeFromString(serializer(), text) }
            .getOrNull()
            ?.takeIf { it.schemaVersion == CURRENT_SCHEMA_VERSION }

        /** Decodes a snapshot embedded as a JSON element; null when malformed or unsupported. */
        fun fromJson(element: JsonElement?): AppStateSnapshot? = element?.let {
            runCatching { codec.decodeFromJsonElement(serializer(), it) }.getOrNull()
                ?.takeIf { snapshot -> snapshot.schemaVersion == CURRENT_SCHEMA_VERSION }
        }
    }
}

/** Selects which state keys a snapshot operation covers. */
fun interface SnapshotSlice {
    /** True if [key] is part of the slice. */
    fun includes(key: String): Boolean

    /** Built-in slices. */
    companion object {
        /** Every key. */
        val All: SnapshotSlice = SnapshotSlice { true }

        /** Exactly [keys]. */
        fun keys(vararg keys: String): SnapshotSlice {
            val set = keys.toSet()
            return SnapshotSlice { it in set }
        }

        /** Keys under [prefix], e.g. `prefix("cart.")`. */
        fun prefix(prefix: String): SnapshotSlice = SnapshotSlice { it.startsWith(prefix) }
    }
}
