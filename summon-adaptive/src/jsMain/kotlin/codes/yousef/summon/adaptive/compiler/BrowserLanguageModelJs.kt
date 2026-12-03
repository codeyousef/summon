package codes.yousef.summon.adaptive.compiler

import kotlinx.coroutines.await
import kotlin.js.Promise

actual fun browserLanguageModelBackend(): LanguageModelBackend? = PromptApiBackend

/** Chrome's built-in Prompt API (`globalThis.LanguageModel`) with JSON Schema constrained output. */
private object PromptApiBackend : LanguageModelBackend {
    private val api: dynamic get() = js("globalThis.LanguageModel")

    override suspend fun isAvailable(): Boolean {
        val model = api ?: return false
        if (model == undefined) return false
        return try {
            (model.availability().unsafeCast<Promise<String>>()).await() == "available"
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
