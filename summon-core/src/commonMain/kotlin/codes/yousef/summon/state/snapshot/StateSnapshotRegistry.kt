package codes.yousef.summon.state.snapshot

import codes.yousef.summon.hydration.PublicStateSlices
import codes.yousef.summon.state.MutableState
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Result of applying a snapshot.
 *
 * @property applied Keys whose local value changed.
 * @property conflicts Conflicts encountered and how each was resolved.
 * @property failed Keys whose incoming value could not be decoded or carried an out-of-range
 *   revision (left unchanged).
 */
data class SnapshotApplyReport(
    val applied: Set<String>,
    val conflicts: List<Pair<SnapshotConflict, ConflictResolution>>,
    val failed: Set<String>
)

/**
 * Tracks registered [MutableState]s so the application state can be captured as an
 * [AppStateSnapshot], restored, or merged with a snapshot from another instance.
 *
 * Every local write bumps a Lamport clock, so revisions order writes causally across instances
 * without relying on synchronized wall clocks.
 *
 * @param instanceId Unique id of this instance (e.g. tab or device id).
 */
class StateSnapshotRegistry(val instanceId: String) {
    private inner class Registration<T>(
        val state: MutableState<T>,
        val serializer: KSerializer<T>
    ) {
        var revision: Long = 0
        var updatedBy: String = instanceId
        var applying = false
        val listener: (T) -> Unit = { if (!applying) recordLocalWrite(this) }

        fun entry(): SnapshotEntry = SnapshotEntry(json.encodeToJsonElement(serializer, state.value), revision, updatedBy)

        fun write(value: JsonElement) {
            state.value = json.decodeFromJsonElement(serializer, value)
        }
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val registrations = mutableMapOf<String, Registration<*>>()
    private var lamport = 0L

    init {
        require(instanceId.isNotBlank()) { "instanceId cannot be blank" }
    }

    /**
     * Tracks [state] under [key]. Writes to the state are versioned from now on.
     *
     * @return A function that stops tracking.
     */
    fun <T> register(key: String, state: MutableState<T>, serializer: KSerializer<T>): () -> Unit {
        require(key !in registrations) { "State key '$key' is already registered" }
        val registration = Registration(state, serializer)
        registrations[key] = registration
        state.addListener(registration.listener)
        return {
            if (registrations[key] === registration) {
                registrations.remove(key)
                state.removeListener(registration.listener)
            }
        }
    }

    /** Captures the registered state covered by [slice]. */
    fun snapshot(slice: SnapshotSlice = SnapshotSlice.All): AppStateSnapshot = AppStateSnapshot(
        instanceId = instanceId,
        entries = registrations.filterKeys(slice::includes).mapValues { (_, registration) -> registration.entry() }
    )

    /**
     * Overwrites local state with [snapshot] for the keys in [slice], ignoring local changes.
     * Use for a fresh instance (e.g. client hydration or opening a fork).
     */
    fun restore(snapshot: AppStateSnapshot, slice: SnapshotSlice = SnapshotSlice.All): SnapshotApplyReport =
        apply(snapshot, slice, base = null, resolver = ConflictResolver.PreferRemote, forceRemote = true)

    /**
     * Merges [remote] into local state for the keys in [slice].
     *
     * A key only changed remotely is adopted; a key only changed locally is kept; a key changed on
     * both sides since [base] (their last common snapshot) is a conflict for [resolver]. Without a
     * [base], any differing value is treated as a conflict.
     */
    fun merge(
        remote: AppStateSnapshot,
        base: AppStateSnapshot? = null,
        slice: SnapshotSlice = SnapshotSlice.All,
        resolver: ConflictResolver = ConflictResolver.LastWriterWins
    ): SnapshotApplyReport = apply(remote, slice, base, resolver, forceRemote = false)

    private fun apply(
        incoming: AppStateSnapshot,
        slice: SnapshotSlice,
        base: AppStateSnapshot?,
        resolver: ConflictResolver,
        forceRemote: Boolean
    ): SnapshotApplyReport {
        val applied = mutableSetOf<String>()
        val failed = mutableSetOf<String>()
        val conflicts = mutableListOf<Pair<SnapshotConflict, ConflictResolution>>()
        incoming.entries.forEach { (key, remote) ->
            if (!slice.includes(key)) return@forEach
            val registration = registrations[key] ?: return@forEach
            if (remote.revision !in 0..MAX_REVISION) {
                failed += key
                return@forEach
            }
            lamport = maxOf(lamport, remote.revision)
            val local = registration.entry()
            if (local.sameVersionAs(remote) && local.value == remote.value) return@forEach
            val resolution = if (forceRemote) {
                ConflictResolution.TakeRemote
            } else {
                val baseEntry = base?.entries?.get(key)
                val localChanged = baseEntry == null || !local.sameVersionAs(baseEntry)
                val remoteChanged = baseEntry == null || !remote.sameVersionAs(baseEntry)
                when {
                    !remoteChanged -> ConflictResolution.KeepLocal
                    !localChanged -> ConflictResolution.TakeRemote
                    local.value == remote.value -> ConflictResolution.TakeRemote
                    else -> {
                        val conflict = SnapshotConflict(key, local, remote, baseEntry)
                        resolver.resolve(conflict).also { conflicts += conflict to it }
                    }
                }
            }
            val outcome = runCatching { resolve(registration, local, remote, resolution) }
            if (outcome.isFailure) failed += key else if (outcome.getOrThrow()) applied += key
        }
        return SnapshotApplyReport(applied, conflicts, failed)
    }

    /** Applies [resolution]; returns true if the local value changed. */
    private fun resolve(
        registration: Registration<*>,
        local: SnapshotEntry,
        remote: SnapshotEntry,
        resolution: ConflictResolution
    ): Boolean = when (resolution) {
        ConflictResolution.KeepLocal -> false
        ConflictResolution.TakeRemote -> {
            writeQuietly(registration, remote.value)
            registration.revision = remote.revision
            registration.updatedBy = remote.updatedBy
            local.value != remote.value
        }
        is ConflictResolution.Merged -> {
            writeQuietly(registration, resolution.value)
            recordLocalWrite(registration)
            local.value != resolution.value
        }
    }

    private fun writeQuietly(registration: Registration<*>, value: JsonElement) {
        registration.applying = true
        try {
            registration.write(value)
        } finally {
            registration.applying = false
        }
    }

    private fun recordLocalWrite(registration: Registration<*>) {
        lamport += 1
        registration.revision = lamport
        registration.updatedBy = instanceId
    }
}

/** Largest accepted revision; leaves headroom so a hostile peer cannot overflow the Lamport clock. */
private const val MAX_REVISION: Long = Long.MAX_VALUE / 2

/** True when both entries record the same write (same Lamport revision by the same instance). */
private fun SnapshotEntry.sameVersionAs(other: SnapshotEntry): Boolean =
    revision == other.revision && updatedBy == other.updatedBy

/** Name of the public-state slice that carries an [AppStateSnapshot]. */
const val STATE_SNAPSHOT_SLICE: String = "snapshot"

/** Adds [snapshot] to the public hydration slices. */
fun PublicStateSlices.withSnapshot(snapshot: AppStateSnapshot): PublicStateSlices =
    with(STATE_SNAPSHOT_SLICE, Json.encodeToJsonElement(AppStateSnapshot.serializer(), snapshot))

/** The snapshot carried in the public hydration slices, if present and supported. */
fun PublicStateSlices.snapshot(): AppStateSnapshot? = AppStateSnapshot.fromJson(get(STATE_SNAPSHOT_SLICE))
