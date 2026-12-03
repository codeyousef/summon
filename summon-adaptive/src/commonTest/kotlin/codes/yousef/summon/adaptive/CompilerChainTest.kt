package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.compiler.CompileOutcome
import codes.yousef.summon.adaptive.compiler.CompileRequest
import codes.yousef.summon.adaptive.compiler.CompileResult
import codes.yousef.summon.adaptive.compiler.CompilerChain
import codes.yousef.summon.adaptive.compiler.CompilerWire
import codes.yousef.summon.adaptive.compiler.DeterministicCompiler
import codes.yousef.summon.adaptive.compiler.FeatureRequestEvent
import codes.yousef.summon.adaptive.compiler.LanguageModelBackend
import codes.yousef.summon.adaptive.compiler.LanguageModelCompiler
import codes.yousef.summon.adaptive.compiler.LanguageModelPrompt
import codes.yousef.summon.adaptive.compiler.MacroPrompt
import codes.yousef.summon.adaptive.compiler.RemoteMacroCompiler
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.model.MacroSource
import codes.yousef.summon.adaptive.model.MacroStep
import codes.yousef.summon.adaptive.model.MacroValidator
import codes.yousef.summon.core.time.EpochClock
import codes.yousef.summon.effects.HttpResponse
import codes.yousef.summon.network.NetworkAdapter
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CompilerChainTest {
    private val catalog = InvoiceCatalog()
    private val manager = AdaptivePermissions(setOf("invoices.export", "invoices.remind"))
    private val validator = MacroValidator(catalog.registry)

    private class ScriptedModel(var available: Boolean = true, val answer: (LanguageModelPrompt) -> String) : LanguageModelBackend {
        val prompts = mutableListOf<LanguageModelPrompt>()
        override suspend fun isAvailable() = available
        override suspend fun complete(prompt: LanguageModelPrompt): String {
            prompts += prompt
            return answer(prompt)
        }
    }

    private val remindAnswer = """```json
        {"status":"compiled","label":"Remind Overdue >$500","steps":[
          {"actionId":"filter.overdue","params":{}},
          {"actionId":"remind.overdue","params":{"minAmount":500}}]}
        ```"""

    private fun chain(vararg model: LanguageModelBackend, events: MutableList<FeatureRequestEvent> = mutableListOf()) = CompilerChain(
        registry = catalog.registry,
        validator = validator,
        compilers = model.map { LanguageModelCompiler(it) } + DeterministicCompiler(),
        onFeatureRequest = { events += it },
        clock = EpochClock { 42 },
        newMacroId = { "macro1" }
    )

    private val request = CompileRequest.FromText("Remind overdue invoices over $500", "toolbar")

    @Test
    fun composableRequestCompilesToAValidatedMacro() = runTest {
        val outcome = chain(ScriptedModel { remindAnswer }).compile(request, manager)
        assertIs<CompileOutcome.Compiled>(outcome)
        assertEquals("Remind Overdue >$500", outcome.macro.label)
        assertEquals(MacroSource.REQUEST, outcome.macro.source)
        assertEquals("macro:macro1", outcome.macro.itemId)
        assertEquals(listOf("filter.overdue", "remind.overdue"), outcome.macro.steps.map { it.actionId })
    }

    @Test
    fun unsupportedRequestIsRefusedAndLoggedForTheBacklog() = runTest {
        val events = mutableListOf<FeatureRequestEvent>()
        val model = ScriptedModel { """{"status":"unsupported","reason":"Slack isn't connected yet","missingCapability":"slack"}""" }
        val outcome = chain(model, events = events).compile(CompileRequest.FromText("Post this to Slack", "toolbar"), manager)
        assertIs<CompileOutcome.Unsupported>(outcome)
        assertEquals("Slack isn't connected yet", outcome.userMessage)
        assertEquals(listOf(FeatureRequestEvent("Post this to Slack", "toolbar", "Slack isn't connected yet", "slack", 42)), events)
    }

    @Test
    fun catalogSentToTheModelOnlyContainsPermittedActions() = runTest {
        val model = ScriptedModel { remindAnswer }
        chain(model).compile(request, AdaptivePermissions(setOf("invoices.remind")))
        val prompt = model.prompts.single().user
        assertTrue("remind.overdue" in prompt)
        assertFalse("export.csv" in prompt, "actions the user cannot run never leave the client")
    }

    @Test
    fun hallucinatedOrUnauthorizedDraftsFallBackToTheNextCompiler() = runTest {
        val hallucinating = ScriptedModel { """{"status":"compiled","label":"Slack","steps":[{"actionId":"slack.post","params":{}}]}""" }
        val outcome = chain(hallucinating).compile(CompileRequest.FromText("filter", "toolbar"), manager)
        assertIs<CompileOutcome.Compiled>(outcome, "deterministic fallback matched the 'filter' tag")
        assertEquals(listOf("filter.overdue"), outcome.macro.steps.map { it.actionId })

        val noPermission = chain(ScriptedModel { remindAnswer }).compile(request, AdaptivePermissions.None)
        assertIs<CompileOutcome.Unsupported>(noPermission, "deterministic fallback cannot understand free text")
    }

    @Test
    fun unavailableOrFailingModelsFallBack() = runTest {
        val offline = ScriptedModel(available = false) { error("must not be called") }
        val broken = ScriptedModel { error("network down") }
        val garbage = ScriptedModel { "Sure! Here's your macro." }
        val routine = CompileRequest.FromRoutine(listOf(MacroStep("filter.overdue"), MacroStep("sort.highest"), MacroStep("export.csv")), "toolbar")
        listOf(offline, broken, garbage).forEach { model ->
            val outcome = chain(model).compile(routine, manager)
            assertIs<CompileOutcome.Compiled>(outcome)
            assertEquals("Filter: Overdue → Sort: Highest → Export CSV", outcome.macro.label)
            assertEquals(MacroSource.ROUTINE, outcome.macro.source)
        }
        assertTrue(offline.prompts.isEmpty())
    }

    @Test
    fun routinesAreSavedVerbatimWithOnlyTheLabelChosenByTheModel() = runTest {
        val routine = CompileRequest.FromRoutine(listOf(MacroStep("filter.overdue"), MacroStep("sort.highest")), "toolbar")
        val relabel = ScriptedModel { """{"status":"compiled","label":"Triage overdue","steps":[{"actionId":"filter.overdue","params":{}},{"actionId":"sort.highest","params":{}}]}""" }
        assertEquals("Triage overdue", (chain(relabel).compile(routine, manager) as CompileOutcome.Compiled).macro.label)

        val rewrite = ScriptedModel { remindAnswer }
        val outcome = chain(rewrite).compile(routine, manager)
        assertIs<CompileOutcome.Compiled>(outcome)
        assertEquals(routine.steps, outcome.macro.steps, "a model that rewrites the routine is ignored")
        assertEquals("Filter: Overdue → Sort: Highest", outcome.macro.label)
    }

    @Test
    fun aModelDecliningARoutineStillSavesItDeterministically() = runTest {
        val events = mutableListOf<FeatureRequestEvent>()
        val routine = CompileRequest.FromRoutine(listOf(MacroStep("filter.overdue"), MacroStep("print")), "toolbar")
        val declines = ScriptedModel { """{"status":"unsupported","reason":"no"}""" }
        val outcome = chain(declines, events = events).compile(routine, manager)
        assertIs<CompileOutcome.Compiled>(outcome)
        assertTrue(events.isEmpty(), "declined routines are not feature requests")
    }

    @Test
    fun failsWhenNoCompilerProducesAValidMacro() = runTest {
        val routine = CompileRequest.FromRoutine(listOf(MacroStep("remind.overdue")), "toolbar")
        val outcome = chain().compile(routine, manager)
        assertIs<CompileOutcome.Failed>(outcome)
        assertTrue(outcome.violations.isNotEmpty(), "missing minAmount parameter")
    }

    @Test
    fun promptParserToleratesFencesAndRejectsMalformedAnswers() {
        assertIs<CompileResult.Compiled>(MacroPrompt.parse(remindAnswer))
        assertIs<CompileResult.Failed>(MacroPrompt.parse("no json here"))
        assertIs<CompileResult.Failed>(MacroPrompt.parse("""{"status":"compiled","label":"x","steps":[]}"""))
        assertIs<CompileResult.Failed>(MacroPrompt.parse("""{"status":"maybe"}"""))
        val unsupported = MacroPrompt.parse("""{"status":"unsupported"}""")
        assertIs<CompileResult.Unsupported>(unsupported)
        assertTrue(unsupported.userMessage.isNotBlank())
    }

    @Test
    fun remoteCompilerSpeaksTheWireProtocol() = runTest {
        var sentBody: String? = null
        val network = NetworkAdapter { request ->
            sentBody = request.body
            val draft = CompileResult.Compiled(codes.yousef.summon.adaptive.compiler.MacroDraft("Remind", listOf(MacroStep("remind.overdue", mapOf("minAmount" to JsonPrimitive(500))))))
            HttpResponse(200, "OK", mapOf("Content-Type" to "application/json"), CompilerWire.encodeResult(draft))
        }
        val chain = CompilerChain(catalog.registry, validator, listOf(RemoteMacroCompiler(network, "/api/adaptive/compile"), DeterministicCompiler()), newMacroId = { "r" })
        assertIs<CompileOutcome.Compiled>(chain.compile(request, manager))
        val wire = CompilerWire.decodeRequest(sentBody!!)!!
        assertEquals(request, wire.request)

        val failing = CompilerChain(catalog.registry, validator, listOf(RemoteMacroCompiler({ HttpResponse(503, "", emptyMap(), "") }, "/c"), DeterministicCompiler()))
        assertIs<CompileOutcome.Unsupported>(failing.compile(request, manager), "a down endpoint falls back to the deterministic compiler")
    }
}
