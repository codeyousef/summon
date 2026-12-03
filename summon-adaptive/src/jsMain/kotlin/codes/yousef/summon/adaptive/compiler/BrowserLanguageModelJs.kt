package codes.yousef.summon.adaptive.compiler

import kotlinx.coroutines.await
import kotlin.js.Promise

actual fun browserLanguageModelBackend(): LanguageModelBackend? = PromptApiBackend

/** Declares English text in and out, which Chrome requires for output quality and safety attestation. */
private const val LANGUAGE_DECLARATION = """[{"type":"text","languages":["en"]}]"""

/** Chrome's built-in Prompt API (`globalThis.LanguageModel`) with JSON Schema constrained output. */
private object PromptApiBackend : LanguageModelBackend {
    private val api: dynamic get() = js("globalThis.LanguageModel")

    override suspend fun isAvailable(): Boolean {
        val model = api ?: return false
        if (model == undefined) return false
        return try {
            val options: dynamic = js("({})")
            options.expectedInputs = JSON.parse<dynamic>(LANGUAGE_DECLARATION)
            options.expectedOutputs = JSON.parse<dynamic>(LANGUAGE_DECLARATION)
            (model.availability(options).unsafeCast<Promise<String>>()).await() == "available"
        } catch (_: Throwable) {
            false
        }
    }

    override suspend fun complete(prompt: LanguageModelPrompt): String {
        val options: dynamic = js("({})")
        val systemPrompt: dynamic = js("({})")
        systemPrompt.role = "system"
        systemPrompt.content = prompt.system
        options.initialPrompts = arrayOf(systemPrompt)
        options.expectedInputs = JSON.parse<dynamic>(LANGUAGE_DECLARATION)
        options.expectedOutputs = JSON.parse<dynamic>(LANGUAGE_DECLARATION)
        val session: dynamic = (api.create(options).unsafeCast<Promise<dynamic>>()).await()
        try {
            val promptOptions: dynamic = js("({})")
            promptOptions.responseConstraint = JSON.parse<dynamic>(prompt.responseSchema.toString())
            return (session.prompt(prompt.user, promptOptions).unsafeCast<Promise<String>>()).await()
        } finally {
            session.destroy()
        }
    }
}
