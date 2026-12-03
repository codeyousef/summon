package codes.yousef.summon.adaptive.compiler

import codes.yousef.summon.adaptive.model.ActionDescriptor
import codes.yousef.summon.adaptive.model.MAX_LABEL_LENGTH
import codes.yousef.summon.adaptive.model.MacroStep
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A prompt for a language model that must answer with JSON matching [responseSchema].
 *
 * @property system Instructions.
 * @property user The catalog and request.
 * @property responseSchema JSON Schema the answer must satisfy.
 */
data class LanguageModelPrompt(val system: String, val user: String, val responseSchema: JsonObject)

/**
 * A text-generation backend: the browser's built-in model, or any provider wired on the server.
 * Implementations only move text; prompting and parsing are owned by [LanguageModelCompiler].
 */
interface LanguageModelBackend {
    /** True if the model can be used now. */
    suspend fun isAvailable(): Boolean

    /** Returns the model's raw answer to [prompt]. */
    suspend fun complete(prompt: LanguageModelPrompt): String
}

/**
 * Compiles requests with a language model, constrained to the supplied catalog and a strict JSON
 * response schema. The model can only reference catalog actions; its output is parsed into a
 * [CompileResult] and validated by the [CompilerChain] before use.
 *
 * @param backend Model backend.
 * @param name Diagnostic name.
 * @param maxSteps Step cap stated to the model.
 */
class LanguageModelCompiler(
    private val backend: LanguageModelBackend,
    override val name: String = "language-model",
    private val maxSteps: Int = 10
) : MacroCompiler {
    override suspend fun isAvailable(): Boolean = backend.isAvailable()

    override suspend fun compile(request: CompileRequest, catalog: List<ActionDescriptor>): CompileResult =
        MacroPrompt.parse(backend.complete(MacroPrompt.build(request, catalog, maxSteps)))
}

/** Builds compiler prompts and parses model answers. */
object MacroPrompt {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    @Serializable
    private data class Answer(
        val status: String,
        val label: String? = null,
        val steps: List<AnswerStep>? = null,
        val reason: String? = null,
        val missingCapability: String? = null
    )

    @Serializable
    private data class AnswerStep(val actionId: String, val params: Map<String, JsonPrimitive> = emptyMap())

    /** JSON Schema that answers must satisfy. */
    val responseSchema: JsonObject = json.parseToJsonElement(
        """
        {"type":"object","additionalProperties":false,
         "properties":{
           "status":{"type":"string","enum":["compiled","unsupported"]},
           "label":{"type":"string","maxLength":$MAX_LABEL_LENGTH},
           "steps":{"type":"array","items":{"type":"object","additionalProperties":false,
             "properties":{"actionId":{"type":"string"},"params":{"type":"object"}},
             "required":["actionId","params"]}},
           "reason":{"type":"string"},
           "missingCapability":{"type":"string"}},
         "required":["status"]}
        """.trimIndent()
    ) as JsonObject

    /** Builds the prompt for [request] over [catalog]. */
    fun build(request: CompileRequest, catalog: List<ActionDescriptor>, maxSteps: Int): LanguageModelPrompt {
        val system = """
            You compile user requests into shortcut macros for a web application.
            A macro is an ordered list of steps; each step calls one action from the catalog with parameters.
            Rules:
            - Use only action ids from the catalog. Never invent actions, code, HTML, CSS, or JavaScript.
            - Parameters must match each action's declared types, ranges, and choices exactly.
            - Use at most $maxSteps steps and a short button label (at most $MAX_LABEL_LENGTH characters).
            - If the request cannot be fulfilled with the catalog, answer status "unsupported" with a short,
              user-facing reason and, when identifiable, the missing integration in missingCapability.
            Answer with a single JSON object and nothing else.
        """.trimIndent()
        val task = when (request) {
            is CompileRequest.FromText -> "Request: ${request.text}"
            is CompileRequest.FromRoutine ->
                "Routine to save (keep these steps, choose a clear label): " +
                    json.encodeToString(ListSerializer(MacroStep.serializer()), request.steps)
        }
        val user = "Catalog: ${json.encodeToString(ListSerializer(ActionDescriptor.serializer()), catalog)}\n$task"
        return LanguageModelPrompt(system, user, responseSchema)
    }

    /** Parses a model answer; malformed answers become [CompileResult.Failed]. */
    fun parse(answer: String): CompileResult {
        val start = answer.indexOf('{')
        val end = answer.lastIndexOf('}')
        if (start < 0 || end <= start) return CompileResult.Failed("model answer is not JSON")
        val parsed = runCatching { json.decodeFromString(Answer.serializer(), answer.substring(start, end + 1)) }.getOrNull()
            ?: return CompileResult.Failed("model answer does not match the schema")
        return when (parsed.status) {
            "compiled" -> {
                val label = parsed.label?.takeIf { it.isNotBlank() } ?: return CompileResult.Failed("model answer has no label")
                val steps = parsed.steps?.takeIf { it.isNotEmpty() } ?: return CompileResult.Failed("model answer has no steps")
                CompileResult.Compiled(MacroDraft(label, steps.map { MacroStep(it.actionId, it.params) }))
            }
            "unsupported" -> CompileResult.Unsupported(
                userMessage = parsed.reason?.takeIf { it.isNotBlank() } ?: "That isn't something this app can do yet.",
                missingCapability = parsed.missingCapability?.takeIf { it.isNotBlank() }
            )
            else -> CompileResult.Failed("unknown status '${parsed.status}'")
        }
    }
}
