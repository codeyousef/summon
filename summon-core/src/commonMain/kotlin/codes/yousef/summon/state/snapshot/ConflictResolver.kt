package codes.yousef.summon.state.snapshot

import kotlinx.serialization.json.JsonElement

/**
 * A key changed on both instances since their common [base].
 *
 * @property key State key.
 * @property local This instance's entry.
 * @property remote The incoming entry.
 * @property base The entry both sides last agreed on, or null when unknown.
 */
data class SnapshotConflict(
    val key: String,
    val local: SnapshotEntry,
    val remote: SnapshotEntry,
    val base: SnapshotEntry?
)

/** Outcome chosen for a [SnapshotConflict]. */
sealed interface ConflictResolution {
    /** Keep this instance's value. */
    data object KeepLocal : ConflictResolution

    /** Adopt the incoming value. */
    data object TakeRemote : ConflictResolution

    /** Store a merged value (recorded as a new local write). */
    data class Merged(
        /** The merged value to store. */
        val value: JsonElement
    ) : ConflictResolution
}

/** Decides how divergent state is merged. */
fun interface ConflictResolver {
    /** Resolves one [conflict]. */
    fun resolve(conflict: SnapshotConflict): ConflictResolution

    /** Built-in resolvers. */
    companion object {
        /** Always keep the local value. */
        val PreferLocal: ConflictResolver = ConflictResolver { ConflictResolution.KeepLocal }

        /** Always adopt the incoming value. */
        val PreferRemote: ConflictResolver = ConflictResolver { ConflictResolution.TakeRemote }

        /**
         * Keep the causally later write (higher Lamport revision); ties are broken by instance id
         * so every instance converges on the same value.
         */
        val LastWriterWins: ConflictResolver = ConflictResolver { conflict ->
            val local = conflict.local
            val remote = conflict.remote
            val remoteWins = remote.revision > local.revision ||
                (remote.revision == local.revision && remote.updatedBy > local.updatedBy)
            if (remoteWins) ConflictResolution.TakeRemote else ConflictResolution.KeepLocal
        }
    }
}
