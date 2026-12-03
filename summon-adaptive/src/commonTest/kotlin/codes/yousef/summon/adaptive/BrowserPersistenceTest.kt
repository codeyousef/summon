package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.behavior.AdaptivePreferences
import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.behavior.BrowserAdaptivePersistence
import codes.yousef.summon.adaptive.behavior.PersistedAdaptiveState
import codes.yousef.summon.effects.BrowserCapabilityError
import codes.yousef.summon.effects.BrowserRecordStore
import codes.yousef.summon.effects.BrowserRecordTransaction
import codes.yousef.summon.effects.createMemoryStorage
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BrowserPersistenceTest {
    private val dana = AdaptiveScope("acme", "dana")
    private val state = PersistedAdaptiveState(
        events = listOf(click("print", 1)),
        preferences = AdaptivePreferences(pinned = mapOf("toolbar" to listOf("print")))
    )

    private class MapRecordStore : BrowserRecordStore {
        val records = mutableMapOf<String, ByteArray>()
        var opened = 0
        override suspend fun open() { opened++ }
        override suspend fun read(key: String, maxBytes: Int): ByteArray? = records[key]
        override fun beginTransaction(): BrowserRecordTransaction = object : BrowserRecordTransaction {
            val pending = mutableMapOf<String, ByteArray>()
            override fun put(key: String, value: ByteArray) { pending[key] = value }
            override fun delete(key: String) { pending.remove(key) }
            override suspend fun commit() { records += pending }
            override fun abort() = pending.clear()
        }
        override fun close() = Unit
    }

    private object UnavailableRecordStore : BrowserRecordStore {
        override suspend fun open(): Unit = throw BrowserCapabilityError.Unavailable("indexed-db")
        override suspend fun read(key: String, maxBytes: Int): ByteArray? = error("unreachable")
        override fun beginTransaction(): BrowserRecordTransaction = error("unreachable")
        override fun close() = Unit
    }

    @Test
    fun indexedDbRecordsAreKeyedPerTenantAndUser() = runTest {
        val database = MapRecordStore()
        val fallback = createMemoryStorage()
        val persistence = BrowserAdaptivePersistence(recordStore = { database }, fallback = { fallback })
        persistence.save(dana, state)
        assertEquals(state, persistence.load(dana))
        assertNull(persistence.load(AdaptiveScope("acme", "lee")))
        assertNull(persistence.load(AdaptiveScope("globex", "dana")))
        assertEquals(setOf(dana.storageKey), database.records.keys)
        assertEquals(0, fallback.length(), "localStorage is untouched while IndexedDB works")
        assertEquals(1, database.opened, "the database is opened once")
    }

    @Test
    fun unavailableIndexedDbFallsBackToLocalStorage() = runTest {
        val fallback = createMemoryStorage()
        val persistence = BrowserAdaptivePersistence(recordStore = { UnavailableRecordStore }, fallback = { fallback })
        persistence.save(dana, state)
        assertEquals(state, persistence.load(dana))
        assertNull(persistence.load(AdaptiveScope("acme", "lee")))
        assertEquals(1, fallback.length())
    }

    @Test
    fun corruptRecordsAreIgnored() = runTest {
        val database = MapRecordStore().apply { records[dana.storageKey] = "{broken".encodeToByteArray() }
        val persistence = BrowserAdaptivePersistence(recordStore = { database }, fallback = { createMemoryStorage() })
        assertNull(persistence.load(dana))
    }
}
