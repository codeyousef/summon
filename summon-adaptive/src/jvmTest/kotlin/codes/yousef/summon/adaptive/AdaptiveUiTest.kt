package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.behavior.InMemoryAdaptivePersistence
import codes.yousef.summon.adaptive.compiler.CompilerChain
import codes.yousef.summon.adaptive.compiler.DeterministicCompiler
import codes.yousef.summon.adaptive.compiler.LanguageModelBackend
import codes.yousef.summon.adaptive.compiler.LanguageModelCompiler
import codes.yousef.summon.adaptive.compiler.LanguageModelPrompt
import codes.yousef.summon.adaptive.engine.AdaptiveEngine
import codes.yousef.summon.adaptive.engine.SlotRequest
import codes.yousef.summon.adaptive.hydration.adaptive
import codes.yousef.summon.adaptive.hydration.withAdaptive
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.ui.AdaptiveActionBar
import codes.yousef.summon.adaptive.ui.AdaptiveCommandBar
import codes.yousef.summon.adaptive.ui.AdaptiveEnvironment
import codes.yousef.summon.adaptive.ui.AdaptiveProvider
import codes.yousef.summon.adaptive.ui.CommandBarState
import codes.yousef.summon.adaptive.ui.RoutineSuggestion
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.input.Button
import codes.yousef.summon.core.time.ManualEpochClock
import codes.yousef.summon.hydration.PublicStateSlices
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.runtime.PlatformRenderer
import codes.yousef.summon.test.mountJvmComponentHarness
import codes.yousef.summon.test.testTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jsoup.Jsoup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AdaptiveUiTest {
    private val catalog = InvoiceCatalog()
    private val manager = AdaptivePermissions(setOf("invoices.export", "invoices.remind"))
    private val toolbar = listOf("filter.overdue", "sort.highest", "export.csv", "remind.overdue", "archive.paid", "print")
    private val clock = ManualEpochClock(5_000_000)
    private val model = object : LanguageModelBackend {
        override suspend fun isAvailable() = true
        override suspend fun complete(prompt: LanguageModelPrompt): String = when {
            "Slack" in prompt.user -> """{"status":"unsupported","reason":"Slack isn't connected yet — request logged.","missingCapability":"slack"}"""
            else -> """{"status":"compiled","label":"Remind Overdue >$500","steps":[{"actionId":"filter.overdue","params":{}},{"actionId":"remind.overdue","params":{"minAmount":500}}]}"""
        }
    }

    private fun engine() = AdaptiveEngine(
        registry = catalog.registry,
        scope = AdaptiveScope("acme", "dana"),
        persistence = InMemoryAdaptivePersistence(),
        clock = clock,
        coroutineScope = CoroutineScope(Dispatchers.Unconfined)
    )

    private fun environment(engine: AdaptiveEngine) = AdaptiveEnvironment(
        engine = engine,
        permissions = manager,
        compiler = CompilerChain(catalog.registry, engine.validator, listOf(LanguageModelCompiler(model), DeterministicCompiler()), clock = clock),
        scope = CoroutineScope(Dispatchers.Unconfined)
    )

    @Composable
    private fun InvoiceToolbar(environment: AdaptiveEnvironment, maxVisible: Int = 3, commandBar: CommandBarState = CommandBarState()) {
        AdaptiveProvider(environment) {
            AdaptiveActionBar(
                slotId = "toolbar",
                candidates = toolbar,
                context = invoicesContext,
                maxVisible = maxVisible,
                item = { item ->
                    Button(onClick = item.onClick, label = item.label, modifier = Modifier().testTag("item:${item.id}"))
                    Button(onClick = item.onTogglePin, label = if (item.isPinned) "Unpin ${item.label}" else "Pin ${item.label}")
                },
                overflow = { items -> items.forEach { Button(onClick = it.onClick, label = "More: ${it.label}") } }
            )
            RoutineSuggestion()
            AdaptiveCommandBar(slotId = "toolbar", state = commandBar, enableShortcut = false, inputModifier = Modifier().testTag("command-input"))
        }
    }

    private fun renderedOrder(environment: AdaptiveEnvironment): List<String> {
        val html = PlatformRenderer().renderComposableRootWithHydration { InvoiceToolbar(environment) }
        return Jsoup.parse(html).select("[data-summon-test-tag^=item:]").map { it.attr("data-summon-test-tag").removePrefix("item:") }
    }

    @Test
    fun ssrOutputIsDeterministic() {
        val environment = environment(engine())
        val first = renderedOrder(environment)
        assertEquals(3, first.size)
        repeat(3) { assertEquals(first, renderedOrder(environment)) }
    }

    @Test
    fun hydratedClientRendersExactlyTheServerLayout() {
        val server = engine()
        repeat(6) { clock.advanceBy(1_000); kotlinx.coroutines.runBlocking { server.execute("archive.paid", "toolbar", invoicesContext, manager) } }
        server.pin("toolbar", "print")
        val serverEnvironment = environment(server)
        val state = server.hydrationState(listOf(SlotRequest("toolbar", toolbar, invoicesContext, 3)), manager)
        val serverOrder = renderedOrder(serverEnvironment)
        val serverSnapshot = mountJvmComponentHarness { InvoiceToolbar(serverEnvironment) }.use { it.semanticSnapshot() }

        val payload = PublicStateSlices.Empty.withAdaptive(state).toPublicHydrationState()
        val client = engine()
        client.hydrate(PublicStateSlices.from(payload).adaptive()!!)
        val clientEnvironment = environment(client)
        assertEquals(listOf("print", "archive.paid"), serverOrder.take(2))
        assertEquals(serverOrder, renderedOrder(clientEnvironment))
        val clientSnapshot = mountJvmComponentHarness { InvoiceToolbar(clientEnvironment) }.use { it.semanticSnapshot() }
        assertEquals(serverSnapshot, clientSnapshot, "zero hydration mismatch")
    }

    @Test
    fun clicksRunActionsAndPinningMovesItemsToTheFront() {
        val environment = environment(engine())
        mountJvmComponentHarness { InvoiceToolbar(environment) }.use { harness ->
            harness.onNodeWithText("More: Print").performClick()
            harness.awaitIdle()
            assertEquals(listOf("print"), catalog.executed)

            harness.onNodeWithText("Pin Filter: Overdue").performClick().also { harness.awaitIdle() }
            harness.onNodeWithText("Unpin Filter: Overdue").assertExists()
            assertEquals("filter.overdue", renderedOrder(environment).first())
        }
    }

    @Test
    fun repeatedRoutineOffersAOneClickShortcut() {
        val engine = engine()
        val environment = environment(engine)
        mountJvmComponentHarness { InvoiceToolbar(environment, maxVisible = 6) }.use { harness ->
            repeat(3) {
                listOf("Filter: Overdue", "Sort: Highest", "Export CSV").forEach { label ->
                    clock.advanceBy(2_000)
                    harness.onNodeWithTag("item:${toolbar.first { catalog.registry[it]!!.descriptor.label == label }}").performClick()
                    harness.awaitIdle()
                }
            }
            harness.onNodeWithText("Save 3-step routine as 1-click button?").assertExists()
            harness.onNodeWithText("Save").performClick().also { harness.awaitIdle() }
            harness.assertNoNodeWithText("Save 3-step routine as 1-click button?")
            harness.onNodeWithText("More: Filter: Overdue → Sort: Highest → Export CSV").assertExists()
            assertEquals(listOf("filter.overdue", "sort.highest", "export.csv"), engine.macros().single().steps.map { it.actionId })
        }
    }

    @Test
    fun commandBarCreatesAPinnedButtonOrExplainsUnsupportedRequests() {
        val engine = engine()
        val environment = environment(engine)
        val palette = CommandBarState()
        mountJvmComponentHarness { InvoiceToolbar(environment, commandBar = palette) }.use { harness ->
            harness.onNodeWithText("+ Custom Action").performClick().also { harness.awaitIdle() }
            palette.text = "Post this to Slack"
            harness.onNodeWithText("Create").performClick().also { harness.awaitIdle() }
            harness.onNodeWithText("Slack isn't connected yet — request logged.").assertExists()
            assertTrue(engine.macros().isEmpty())

            harness.onNodeWithTag("command-input").assertExists()
            palette.text = "Remind overdue invoices over $500"
            harness.onNodeWithText("Create").performClick().also { harness.awaitIdle() }
            harness.assertNoNodeWithText("Slack isn't connected yet — request logged.")
            harness.onNodeWithText("+ Custom Action").assertExists()
            val macro = engine.macros().single()
            assertEquals("macro:${macro.id}", renderedOrder(environment).first(), "the new button is pinned into the toolbar")

            harness.onNodeWithText("Remind Overdue >$500").performClick().also { harness.awaitIdle() }
            assertEquals(listOf("filter.overdue", "remind.overdue>500"), catalog.executed)
        }
    }
}
