package codes.yousef.summon.adaptive.behavior

import codes.yousef.summon.adaptive.model.MacroSpec
import codes.yousef.summon.effects.BrowserRecordStore
import codes.yousef.summon.effects.BrowserRecordStoreConfig
import codes.yousef.summon.effects.Storage
import codes.yousef.summon.effects.createBrowserRecordStore
import codes.yousef.summon.effects.createLocalStorage
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Identity whose behavior is stored. Data for different tenants or users never shares a record,
 * which prevents leakage on shared devices.
 *
 * @property tenantId Tenant (organization) id.
 * @property userId User id within the tenant.
 */
data class AdaptiveScope(val tenantId: String, val userId: String) {
    init {
        require(tenantId.encodeToByteArray().size in 1..MAX_ID_BYTES && userId.encodeToByteArray().size in 1..MAX_ID_BYTES) {
            "Tenant and user ids must be 1 to $MAX_ID_BYTES UTF-8 bytes"
        }
    }

    /** Opaque, injective storage key: distinct scopes always map to distinct keys. */
    @OptIn(ExperimentalEncodingApi::class)
    val storageKey: String
        get() {
            val codec = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
            return "v1.${codec.encode(tenantId.encodeToByteArray())}.${codec.encode(userId.encodeToByteArray())}"
        }

    private companion object {
        /** Keeps [storageKey] within the 128-character opaque-key limit. */
        const val MAX_ID_BYTES = 45
    }
}

/**
 * The user's explicit choices and saved shortcuts.
 *
 * @property pinned Pinned item ids per slot, in the user's order.
 * @property hidden Hidden item ids per slot.
 * @property macros Saved macros.
 * @property dismissedRoutines Routine suggestions the user declined.
 * @property firstSeenMillis When each item was first offered (drives the new-action bonus).
 */
@Serializable
data class AdaptivePreferences(
    val pinned: Map<String, List<String>> = emptyMap(),
    val hidden: Map<String, Set<String>> = emptyMap(),
    val macros: List<MacroSpec> = emptyList(),
    val dismissedRoutines: Set<List<String>> = emptySet(),
    val firstSeenMillis: Map<String, Long> = emptyMap()
)

/**
 * Everything persisted for one [AdaptiveScope].
 *
 * @property version Format version.
 * @property events Behavior log contents.
 * @property preferences User choices.
 */
@Serializable
data class PersistedAdaptiveState(
    val version: Int = 1,
    val events: List<ActionEvent> = emptyList(),
    val preferences: AdaptivePreferences = AdaptivePreferences()
)

/** Durable storage for adaptive state; implement it to use your own database on the server. */
interface AdaptivePersistence {
    /** Loads the state saved for [scope], or null if none. */
    suspend fun load(scope: AdaptiveScope): PersistedAdaptiveState?

    /** Saves [state] for [scope], replacing what was stored. */
    suspend fun save(scope: AdaptiveScope, state: PersistedAdaptiveState)
}

/** Process-local persistence: the JVM default and a test double. */
class InMemoryAdaptivePersistence : AdaptivePersistence {
    private val states = mutableMapOf<AdaptiveScope, PersistedAdaptiveState>()

    override suspend fun load(scope: AdaptiveScope): PersistedAdaptiveState? = states[scope]

    override suspend fun save(scope: AdaptiveScope, state: PersistedAdaptiveState) {
        states[scope] = state
    }
}

/** JSON codec shared by every persistence backend. */
internal object PersistedStateCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(state: PersistedAdaptiveState): String = json.encodeToString(PersistedAdaptiveState.serializer(), state)

    fun decode(text: String): PersistedAdaptiveState? =
        runCatching { json.decodeFromString(PersistedAdaptiveState.serializer(), text) }.getOrNull()?.takeIf { it.version == 1 }
}

/**
 * Browser persistence: IndexedDB through Summon's bounded record store, falling back to
 * `localStorage` when IndexedDB is unavailable (private mode, older browsers, quota errors).
 *
 * @param recordStore IndexedDB store; created lazily by default.
 * @param fallback Key/value storage used when IndexedDB fails.
 */
class BrowserAdaptivePersistence(
    private val recordStore: () -> BrowserRecordStore = {
        createBrowserRecordStore(BrowserRecordStoreConfig(DATABASE_NAME, STORE_NAME, schemaVersion = 1))
    },
    private val fallback: () -> Storage = ::createLocalStorage
) : AdaptivePersistence {
    private var store: BrowserRecordStore? = null
    private var indexedDbFailed = false

    override suspend fun load(scope: AdaptiveScope): PersistedAdaptiveState? {
        val text = withIndexedDb { it.read(scope.storageKey, MAX_RECORD_BYTES)?.decodeToString() }
            ?: fallbackStorage()?.getItem(LOCAL_STORAGE_PREFIX + scope.storageKey)
        return text?.let(PersistedStateCodec::decode)
    }

    override suspend fun save(scope: AdaptiveScope, state: PersistedAdaptiveState) {
        val text = PersistedStateCodec.encode(state)
        val saved = withIndexedDb { database ->
            val transaction = database.beginTransaction()
            transaction.put(scope.storageKey, text.encodeToByteArray())
            transaction.commit()
            true
        }
        if (saved != true) fallbackStorage()?.setItem(LOCAL_STORAGE_PREFIX + scope.storageKey, text)
    }

    private suspend fun <T> withIndexedDb(block: suspend (BrowserRecordStore) -> T): T? {
        if (indexedDbFailed) return null
        return try {
            val database = store ?: recordStore().also { it.open(); store = it }
            block(database)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            indexedDbFailed = true
            null
        }
    }

    private fun fallbackStorage(): Storage? = runCatching(fallback).getOrNull()

    private companion object {
        const val DATABASE_NAME = "summon-adaptive"
        const val STORE_NAME = "state"
        const val LOCAL_STORAGE_PREFIX = "summon-adaptive."
        const val MAX_RECORD_BYTES = 2 * 1024 * 1024
    }
}
