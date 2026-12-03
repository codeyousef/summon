package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.compiler.CompileOutcome
import codes.yousef.summon.adaptive.compiler.CompileRequest
import codes.yousef.summon.adaptive.compiler.CompileResult
import codes.yousef.summon.adaptive.compiler.CompilerChain
import codes.yousef.summon.adaptive.compiler.CompilerWire
import codes.yousef.summon.adaptive.compiler.CompilerWireRequest
import codes.yousef.summon.adaptive.compiler.DeterministicCompiler
import codes.yousef.summon.adaptive.compiler.FeatureRequestEvent
import codes.yousef.summon.adaptive.compiler.FixedWindowRateLimiter
import codes.yousef.summon.adaptive.compiler.LanguageModelBackend
import codes.yousef.summon.adaptive.compiler.LanguageModelPrompt
import codes.yousef.summon.adaptive.compiler.RemoteMacroCompiler
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.model.MacroValidator
import codes.yousef.summon.adaptive.service.CompilerPrincipal
import codes.yousef.summon.adaptive.service.LanguageModelProviders
import codes.yousef.summon.adaptive.service.LanguageModelSettings
import codes.yousef.summon.adaptive.service.MacroCompilerService
import codes.yousef.summon.core.time.ManualEpochClock
import codes.yousef.summon.effects.HttpResponse
import codes.yousef.summon.network.NetworkAdapter
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MacroCompilerServiceTest {
    private val catalog = InvoiceCatalog()
    private val prompts = mutableListOf<LanguageModelPrompt>()
    private val model = object : LanguageModelBackend {
        override suspend fun isAvailable() = true
        override suspend fun complete(prompt: LanguageModelPrompt): String {
            prompts += prompt
            return if ("Slack" in prompt.user) {
                """{"status":"unsupported","reason":"Slack isn't connected yet — request logged.","missingCapability":"slack"}"""
            } else {
                """{"status":"compiled","label":"Remind Overdue >$500","steps":[{"actionId":"remind.overdue","params":{"minAmount":500}}]}"""
            }
        }
    }
    private val clock = ManualEpochClock()
    private val backlog = mutableListOf<FeatureRequestEvent>()
    private val service = MacroCompilerService(
        registry = catalog.registry,
        languageModel = model,
        rateLimiter = FixedWindowRateLimiter(limit = 2, windowMillis = 86_400_000, clock = clock),
        onFeatureRequest = { backlog += it }
    )
    private val dana = CompilerPrincipal(AdaptiveScope("acme", "dana"), AdaptivePermissions(setOf("invoices.remind")))
    private val remind = CompilerWireRequest(CompileRequest.FromText("Remind overdue invoices over $500", "toolbar"), listOf("export.csv"))

    private fun decode(body: String) = CompilerWire.decodeResult(body)!!

    @Test
    fun compilesAgainstTheServerCatalogStrippedToTheUsersPermissions() = runTest {
        val response = service.compile(dana, remind)
        assertEquals(200, response.status)
        assertIs<CompileResult.Compiled>(decode(response.body))
        val sent = prompts.single().user
        assertTrue("remind.overdue" in sent)
        assertFalse("export.csv" in sent, "client-claimed catalog ids are ignored; forbidden actions never reach the model")
    }

    @Test
    fun unsupportedRequestsReachTheBacklog() = runTest {
        val response = service.compile(dana, CompilerWireRequest(CompileRequest.FromText("Post this to Slack", "toolbar"), emptyList()))
        val result = decode(response.body)
        assertIs<CompileResult.Unsupported>(result)
        assertEquals("slack", result.missingCapability)
        assertEquals("Post this to Slack", backlog.single().text)
    }

    @Test
    fun compilationsAreRateLimitedPerTenantAndUser() = runTest {
        repeat(2) { assertEquals(200, service.compile(dana, remind).status) }
        assertEquals(429, service.compile(dana, remind).status)
        val lee = dana.copy(scope = AdaptiveScope("acme", "lee"))
        assertEquals(200, service.compile(lee, remind).status, "budgets are per user")
        clock.advanceBy(86_400_000)
        assertEquals(200, service.compile(dana, remind).status, "budget resets after the window")
    }

    @Test
    fun malformedBodiesAreRejected() = runTest {
        assertEquals(400, service.handle(dana, "{not json").status)
    }

    @Test
    fun browserRemoteCompilerFallsBackEndToEndThroughTheService() = runTest {
        val network = NetworkAdapter { request ->
            val response = service.handle(dana, request.body!!)
            HttpResponse(response.status, "", mapOf("Content-Type" to "application/json"), response.body)
        }
        val chain = CompilerChain(catalog.registry, MacroValidator(catalog.registry), listOf(RemoteMacroCompiler(network, "/api/adaptive/compile"), DeterministicCompiler()))
        val outcome = chain.compile(remind.request, dana.permissions)
        assertIs<CompileOutcome.Compiled>(outcome)
        assertEquals("Remind Overdue >$500", outcome.macro.label)

        service.compile(dana, remind)
        val limited = chain.compile(CompileRequest.FromText("filter", "toolbar"), dana.permissions)
        assertIs<CompileOutcome.Compiled>(limited, "a rate-limited endpoint falls back to the deterministic compiler")
    }

    @Test
    fun providersAreSelectedFromEnvironmentVariables() {
        val created = mutableListOf<LanguageModelSettings>()
        val providers = LanguageModelProviders().register("anthropic") { created += it; model }
        val env = mapOf(
            LanguageModelSettings.PROVIDER_VARIABLE to "Anthropic",
            LanguageModelSettings.MODEL_VARIABLE to "claude-opus-5-5",
            LanguageModelSettings.API_KEY_VARIABLE to "secret"
        )
        assertEquals(model, providers.fromEnvironment(env))
        assertEquals("claude-opus-5-5", created.single().model)
        assertFalse("secret" in created.single().toString(), "keys are redacted from logs")
        assertNull(providers.fromEnvironment(emptyMap()))
        assertFailsWith<IllegalArgumentException> {
            providers.fromEnvironment(env + (LanguageModelSettings.PROVIDER_VARIABLE to "unknown"))
        }
    }
}

class LanguageModelSettingsTest {
    @Test
    fun environmentParsingTrimsAndRequiresProviderAndModel() {
        val full = LanguageModelSettings.fromEnvironment(
            mapOf(
                LanguageModelSettings.PROVIDER_VARIABLE to "  Ollama ",
                LanguageModelSettings.MODEL_VARIABLE to " llama3 ",
                LanguageModelSettings.ENDPOINT_VARIABLE to " http://localhost:11434 "
            )
        )
        assertEquals(LanguageModelSettings("ollama", "llama3", "http://localhost:11434", null), full)
        assertTrue("apiKey=null" in full.toString())
        assertNull(LanguageModelSettings.fromEnvironment(mapOf(LanguageModelSettings.PROVIDER_VARIABLE to "ollama")), "model is required")
        assertNull(LanguageModelSettings.fromEnvironment(mapOf(LanguageModelSettings.PROVIDER_VARIABLE to " ", LanguageModelSettings.MODEL_VARIABLE to "m")))
        assertNull(LanguageModelSettings.fromEnvironment(mapOf(LanguageModelSettings.PROVIDER_VARIABLE to "p", LanguageModelSettings.MODEL_VARIABLE to " ")))
        val blanks = LanguageModelSettings.fromEnvironment(
            mapOf(
                LanguageModelSettings.PROVIDER_VARIABLE to "p", LanguageModelSettings.MODEL_VARIABLE to "m",
                LanguageModelSettings.ENDPOINT_VARIABLE to " ", LanguageModelSettings.API_KEY_VARIABLE to ""
            )
        )
        assertEquals(LanguageModelSettings("p", "m"), blanks)
    }
}
