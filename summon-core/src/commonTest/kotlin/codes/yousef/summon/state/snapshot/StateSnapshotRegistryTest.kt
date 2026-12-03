package codes.yousef.summon.state.snapshot

import codes.yousef.summon.hydration.PublicStateSlices
import codes.yousef.summon.state.mutableStateOf
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StateSnapshotRegistryTest {
    private class Instance(id: String) {
        val registry = StateSnapshotRegistry(id)
        val filter = mutableStateOf("all")
        val pinned = mutableStateOf(listOf<String>())
        val draft = mutableStateOf("")

        init {
            registry.register("ui.filter", filter, String.serializer())
            registry.register("ui.pinned", pinned, ListSerializer(String.serializer()))
            registry.register("editor.draft", draft, String.serializer())
        }
    }

    @Test
    fun snapshotRoundTripsThroughTextAndRestoresAnotherInstance() {
        val server = Instance("server")
        server.filter.value = "overdue"
        server.pinned.value = listOf("export")
        val decoded = AppStateSnapshot.decode(server.registry.snapshot().encode())!!

        val client = Instance("client")
        val report = client.registry.restore(decoded)
        assertEquals("overdue", client.filter.value)
        assertEquals(listOf("export"), client.pinned.value)
        assertEquals(setOf("ui.filter", "ui.pinned"), report.applied)
    }

    @Test
    fun partialSnapshotsAndRestoresHonourSlices() {
        val source = Instance("a")
        source.filter.value = "paid"
        source.draft.value = "Dear customer"
        val uiOnly = source.registry.snapshot(SnapshotSlice.prefix("ui."))
        assertEquals(setOf("ui.filter", "ui.pinned"), uiOnly.entries.keys)

        val target = Instance("b")
        target.registry.restore(source.registry.snapshot(), SnapshotSlice.keys("editor.draft"))
        assertEquals("Dear customer", target.draft.value)
        assertEquals("all", target.filter.value)
    }

    @Test
    fun mergeAdoptsRemoteOnlyChangesAndKeepsLocalOnlyChanges() {
        val a = Instance("a")
        val b = Instance("b")
        b.registry.restore(a.registry.snapshot())
        val base = a.registry.snapshot()

        a.filter.value = "overdue"
        b.draft.value = "local note"
        val report = b.registry.merge(a.registry.snapshot(), base)

        assertEquals("overdue", b.filter.value)
        assertEquals("local note", b.draft.value)
        assertTrue(report.conflicts.isEmpty())
    }

    @Test
    fun divergentWritesAreResolvedByTheResolver() {
        val a = Instance("a")
        val b = Instance("b")
        b.registry.restore(a.registry.snapshot())
        val base = a.registry.snapshot()
        a.filter.value = "overdue"
        b.filter.value = "paid"

        val keepLocal = b.registry.merge(a.registry.snapshot(), base, resolver = ConflictResolver.PreferLocal)
        assertEquals("paid", b.filter.value)
        assertEquals(1, keepLocal.conflicts.size)
        assertEquals("ui.filter", keepLocal.conflicts.single().first.key)

        b.registry.merge(a.registry.snapshot(), base) { ConflictResolution.Merged(JsonPrimitive("overdue+paid")) }
        assertEquals("overdue+paid", b.filter.value)
    }

    @Test
    fun lastWriterWinsConvergesOnBothInstances() {
        val a = Instance("a")
        val b = Instance("b")
        b.registry.restore(a.registry.snapshot())
        val base = a.registry.snapshot()
        a.filter.value = "first"
        b.filter.value = "second"
        b.filter.value = "third"

        val snapshotA = a.registry.snapshot()
        val snapshotB = b.registry.snapshot()
        a.registry.merge(snapshotB, base)
        b.registry.merge(snapshotA, base)
        assertEquals(a.filter.value, b.filter.value)
        assertEquals("third", a.filter.value, "the causally later write wins")
    }

    @Test
    fun undecodableEntriesAreReportedAndLeftUnchanged() {
        val target = Instance("t")
        val bad = AppStateSnapshot(instanceId = "x", entries = mapOf("ui.pinned" to SnapshotEntry(JsonPrimitive(5), 9, "x")))
        val report = target.registry.restore(bad)
        assertEquals(setOf("ui.pinned"), report.failed)
        assertEquals(emptyList(), target.pinned.value)
    }

    @Test
    fun unsupportedOrMalformedSnapshotsAreRejected() {
        assertNull(AppStateSnapshot.decode("""{"schemaVersion":99,"instanceId":"x","entries":{}}"""))
        assertNull(AppStateSnapshot.decode("not json"))
    }

    @Test
    fun snapshotTravelsInPublicHydrationState() {
        val server = Instance("server")
        server.filter.value = "overdue"
        val state = PublicStateSlices.Empty.withSnapshot(server.registry.snapshot()).toPublicHydrationState()

        val client = Instance("client")
        client.registry.restore(PublicStateSlices.from(state).snapshot()!!)
        assertEquals("overdue", client.filter.value)
    }

    @Test
    fun writesMadeByListenersDuringAMergeAreVersioned() {
        val a = Instance("a")
        val b = Instance("b")
        b.registry.restore(a.registry.snapshot())
        val base = a.registry.snapshot()
        b.filter.addListener { b.draft.value = "derived from $it" }
        a.filter.value = "overdue"
        b.registry.merge(a.registry.snapshot(), base)
        val draft = b.registry.snapshot().entries.getValue("editor.draft")
        assertEquals("b", draft.updatedBy, "the derived write is a local write")
        assertTrue(draft.revision > 0)
    }

    @Test
    fun outOfRangeRevisionsAreRejected() {
        val target = Instance("t")
        val hostile = AppStateSnapshot(instanceId = "x", entries = mapOf("ui.filter" to SnapshotEntry(JsonPrimitive("pwned"), Long.MAX_VALUE, "x")))
        assertEquals(setOf("ui.filter"), target.registry.merge(hostile).failed)
        assertEquals("all", target.filter.value)
        target.filter.value = "still works"
        assertTrue(target.registry.snapshot().entries.getValue("ui.filter").revision in 1..10)
    }

    @Test
    fun unregisteredStatesStopBeingTracked() {
        val registry = StateSnapshotRegistry("a")
        val value = mutableStateOf(1)
        val unregister = registry.register("n", value, Int.serializer())
        unregister()
        assertTrue(registry.snapshot().entries.isEmpty())
    }
}
