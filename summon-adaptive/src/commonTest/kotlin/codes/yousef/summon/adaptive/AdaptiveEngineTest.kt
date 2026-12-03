package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.behavior.InMemoryAdaptivePersistence
import codes.yousef.summon.adaptive.engine.AdaptiveEngine
import codes.yousef.summon.adaptive.engine.RunResult
import codes.yousef.summon.adaptive.engine.SlotRequest
import codes.yousef.summon.adaptive.hydration.adaptive
import codes.yousef.summon.adaptive.hydration.withAdaptive
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.model.MacroSource
import codes.yousef.summon.adaptive.model.MacroSpec
import codes.yousef.summon.adaptive.model.MacroStep
import codes.yousef.summon.core.time.ManualEpochClock
import codes.yousef.summon.hydration.PublicStateSlices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AdaptiveEngineTest {
    private val catalog = InvoiceCatalog()
    private val scope = AdaptiveScope("acme", "dana")
    private val manager = AdaptivePermissions(setOf("invoices.export", "invoices.remind"))
    private val toolbar = listOf("filter.overdue", "sort.highest", "export.csv", "remind.overdue", "archive.paid", "print")
    private val clock = ManualEpochClock(1_000_000)

    private fun TestScope.engine(persistence: InMemoryAdaptivePersistence = InMemoryAdaptivePersistence()) = AdaptiveEngine(
        registry = catalog.registry,
        scope = scope,
        persistence = persistence,
        clock = clock,
        coroutineScope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())
    )

    private val remindMacro = MacroSpec(
        id = "remind500", label = "Remind Overdue >$500", slotId = "toolbar",
        steps = listOf(MacroStep("filter.overdue"), MacroStep("remind.overdue", mapOf("minAmount" to JsonPrimitive(500)))),
        source = MacroSource.REQUEST
    )

    @Test
    fun clicksAreLoggedRunAndPromoteActions() = runTest {
        val engine = engine()
        val initial = engine.layout("toolbar", toolbar, invoicesContext, 3, manager)
        assertTrue("print" !in initial.visible)
        repeat(5) {
            clock.advanceBy(1_000)
            assertEquals(RunResult.Completed, engine.execute("print", "toolbar", invoicesContext, manager))
        }
        engine.navigate()
        assertTrue("print" in engine.layout("toolbar", toolbar, invoicesContext, 3, manager).visible)
        assertEquals(5, catalog.executed.count { it == "print" })
        assertEquals(5, engine.snapshot().events.size)
    }

    @Test
    fun itemsTheUserMayNotRunAreNeverOffered() = runTest {
        val engine = engine()
        val viewer = AdaptivePermissions.None
        val layout = engine.layout("toolbar", toolbar + "unregistered", invoicesContext, 10, viewer)
        assertEquals(setOf("filter.overdue", "sort.highest", "archive.paid", "print"), (layout.visible + layout.overflow).toSet())
        assertIs<RunResult.Rejected>(engine.execute("export.csv", "toolbar", invoicesContext, viewer))
    }

    @Test
    fun savedMacrosJoinTheirSlotAndRunAsPlainKotlin() = runTest {
        val engine = engine()
        assertTrue(engine.saveMacro(remindMacro, manager).isEmpty())
        engine.pin("toolbar", remindMacro.itemId)
        val layout = engine.layout("toolbar", toolbar, invoicesContext, 3, manager)
        assertEquals(remindMacro.itemId, layout.visible.first())
        assertEquals("Remind Overdue >$500", engine.label(remindMacro.itemId))
        assertEquals(RunResult.Completed, engine.execute(remindMacro.itemId, "toolbar", invoicesContext, manager))
        assertEquals(listOf("filter.overdue", "remind.overdue>500"), catalog.executed)

        val viewerLayout = engine.layout("toolbar", toolbar, invoicesContext, 10, AdaptivePermissions.None)
        assertTrue(remindMacro.itemId !in viewerLayout.visible + viewerLayout.overflow, "macros need permissions for every step")
        assertTrue(engine.saveMacro(remindMacro.copy(id = "x"), AdaptivePermissions.None).isNotEmpty())
    }

    @Test
    fun repeatedWorkflowBecomesARoutineSuggestion() = runTest {
        val engine = engine()
        repeat(3) {
            listOf("filter.overdue", "sort.highest", "export.csv").forEach { id ->
                clock.advanceBy(2_000)
                engine.execute(id, "toolbar", invoicesContext, manager)
            }
        }
        val candidate = engine.routineCandidates().single()
        assertEquals(listOf("filter.overdue", "sort.highest", "export.csv"), candidate.steps)
        assertEquals(candidate.steps, engine.routineRequest(candidate).steps.map { it.actionId })
        engine.dismissRoutine(candidate.steps)
        assertTrue(engine.routineCandidates().isEmpty())
    }

    @Test
    fun stateIsPersistedPerScopeAndRestored() = runTest {
        val persistence = InMemoryAdaptivePersistence()
        val first = engine(persistence)
        first.pin("toolbar", "print")
        first.saveMacro(remindMacro, manager)
        first.execute("archive.paid", "toolbar", invoicesContext, manager)
        advanceUntilIdle()

        val second = engine(persistence)
        second.restore()
        assertTrue(second.isPinned("toolbar", "print"))
        assertEquals(listOf(remindMacro), second.macros("toolbar"))
        assertEquals(1, second.snapshot().events.size)

        val otherUser = AdaptiveEngine(catalog.registry, AdaptiveScope("acme", "lee"), persistence, clock)
        otherUser.restore()
        assertTrue(otherUser.macros().isEmpty(), "another user's data never loads")
    }

    @Test
    fun macrosRemovedBeforeRestoreStayRemoved() = runTest {
        val persistence = InMemoryAdaptivePersistence()
        val first = engine(persistence)
        first.saveMacro(remindMacro, manager)
        advanceUntilIdle()
        val second = engine(persistence)
        second.hydrate(first.hydrationState(emptyList(), manager))
        second.removeMacro(remindMacro.id)
        second.restore()
        assertTrue(second.macros().isEmpty())
    }

    @Test
    fun hydratedClientReproducesTheServerLayout() = runTest {
        val server = engine()
        server.saveMacro(remindMacro, manager)
        repeat(4) { clock.advanceBy(1_000); server.execute("archive.paid", "toolbar", invoicesContext, manager) }
        server.pin("toolbar", "export.csv")
        val requests = listOf(SlotRequest("toolbar", toolbar, invoicesContext, 3))
        val state = server.hydrationState(requests, manager)
        val payload = PublicStateSlices.Empty.withAdaptive(state).toPublicHydrationState()

        val client = engine()
        client.hydrate(PublicStateSlices.from(payload).adaptive()!!)
        val clientLayout = client.layout("toolbar", toolbar, invoicesContext, 3, manager)
        assertEquals(state.layouts.getValue("toolbar"), clientLayout, "first client layout matches the server HTML")
        assertTrue(client.isPinned("toolbar", "export.csv"))
        assertEquals(listOf(remindMacro), client.macros())
    }
}
