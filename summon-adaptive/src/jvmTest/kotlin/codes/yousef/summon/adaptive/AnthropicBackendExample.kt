package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.compiler.LanguageModelBackend
import codes.yousef.summon.adaptive.compiler.LanguageModelPrompt
import codes.yousef.summon.adaptive.compiler.MacroPrompt
import codes.yousef.summon.adaptive.compiler.CompileRequest
import codes.yousef.summon.adaptive.service.LanguageModelProviders
import codes.yousef.summon.adaptive.service.LanguageModelSettings
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.models.messages.MessageCreateParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertIs

/**
 * The provider example from docs/adaptive.md, compiled against the official Anthropic Java SDK.
 * It is never called over the network in tests.
 */
class AnthropicBackend(private val settings: LanguageModelSettings) : LanguageModelBackend {
    private val client: AnthropicClient = AnthropicOkHttpClient.builder()
        .apiKey(requireNotNull(settings.apiKey) { "SUMMON_ADAPTIVE_LLM_API_KEY is required" })
        .build()

    override suspend fun isAvailable(): Boolean = true

    /** The request sent for [prompt]. */
    fun params(prompt: LanguageModelPrompt): MessageCreateParams = MessageCreateParams.builder()
        .model(settings.model) // e.g. "claude-opus-5-5"
        .maxTokens(4_096L)
        .system(prompt.system)
        .addUserMessage(prompt.user)
        .build()

    override suspend fun complete(prompt: LanguageModelPrompt): String = withContext(Dispatchers.IO) {
        val message = client.messages().create(params(prompt))
        message.content().joinToString("") { block -> block.text().map { it.text() }.orElse("") }
    }
}

class AnthropicBackendExampleTest {
    @Test
    fun exampleBuildsRequestsAndRegistersFromEnvironment() {
        val providers = LanguageModelProviders().register("anthropic", ::AnthropicBackend)
        val backend = providers.fromEnvironment(
            mapOf(
                LanguageModelSettings.PROVIDER_VARIABLE to "anthropic",
                LanguageModelSettings.MODEL_VARIABLE to "claude-opus-5-5",
                LanguageModelSettings.API_KEY_VARIABLE to "test-key"
            )
        )
        assertIs<AnthropicBackend>(backend)
        backend.params(MacroPrompt.build(CompileRequest.FromText("Remind overdue invoices over $500", "toolbar"), InvoiceCatalog().registry.descriptors, 10))
    }
}
