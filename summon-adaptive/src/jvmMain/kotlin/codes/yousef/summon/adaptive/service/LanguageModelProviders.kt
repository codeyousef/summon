package codes.yousef.summon.adaptive.service

import codes.yousef.summon.adaptive.compiler.LanguageModelBackend

/**
 * Provider settings for the server-side compiler.
 *
 * @property provider Name of a registered provider, e.g. `anthropic` or `ollama`.
 * @property model Model id.
 * @property endpoint Optional base URL (self-hosted models, gateways).
 * @property apiKey Optional credential; never sent to clients.
 */
data class LanguageModelSettings(
    val provider: String,
    val model: String,
    val endpoint: String? = null,
    val apiKey: String? = null
) {
    /** Diagnostic form with the API key redacted. */
    override fun toString(): String =
        "LanguageModelSettings(provider=$provider, model=$model, endpoint=$endpoint, apiKey=${if (apiKey == null) "null" else "***"})"

    /** Environment variable names and parsing. */
    companion object {
        /** Environment variable naming the provider. */
        const val PROVIDER_VARIABLE: String = "SUMMON_ADAPTIVE_LLM_PROVIDER"

        /** Environment variable naming the model. */
        const val MODEL_VARIABLE: String = "SUMMON_ADAPTIVE_LLM_MODEL"

        /** Environment variable with an optional endpoint. */
        const val ENDPOINT_VARIABLE: String = "SUMMON_ADAPTIVE_LLM_ENDPOINT"

        /** Environment variable with an optional API key. */
        const val API_KEY_VARIABLE: String = "SUMMON_ADAPTIVE_LLM_API_KEY"

        /** Reads settings from [environment]; null when no provider and model are configured. */
        fun fromEnvironment(environment: Map<String, String> = System.getenv()): LanguageModelSettings? {
            val provider = environment[PROVIDER_VARIABLE]?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
            val model = environment[MODEL_VARIABLE]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return LanguageModelSettings(
                provider = provider,
                model = model,
                endpoint = environment[ENDPOINT_VARIABLE]?.trim()?.takeIf { it.isNotEmpty() },
                apiKey = environment[API_KEY_VARIABLE]?.takeIf { it.isNotEmpty() }
            )
        }
    }
}

/**
 * Registry of provider factories, so deployments switch providers through environment variables
 * without code changes. Summon ships no provider clients: register factories that wrap the
 * official SDK of each provider you support.
 */
class LanguageModelProviders {
    private val factories = mutableMapOf<String, (LanguageModelSettings) -> LanguageModelBackend>()

    /** Registers [factory] under [name] (case-insensitive). */
    fun register(name: String, factory: (LanguageModelSettings) -> LanguageModelBackend): LanguageModelProviders {
        factories[name.lowercase()] = factory
        return this
    }

    /** Creates the backend for [settings]; throws if the provider is not registered. */
    fun create(settings: LanguageModelSettings): LanguageModelBackend {
        val factory = requireNotNull(factories[settings.provider]) {
            "Unknown language model provider '${settings.provider}'; registered: ${factories.keys.sorted()}"
        }
        return factory(settings)
    }

    /** Creates the backend configured in [environment], or null when none is configured. */
    fun fromEnvironment(environment: Map<String, String> = System.getenv()): LanguageModelBackend? =
        LanguageModelSettings.fromEnvironment(environment)?.let(::create)
}
