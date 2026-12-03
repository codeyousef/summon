@file:OptIn(ExperimentalWasmJsInterop::class)

package codes.yousef.summon.adaptive.compiler

import kotlinx.coroutines.await
import kotlin.js.Promise

actual fun browserLanguageModelBackend(): LanguageModelBackend? = PromptApiBackend

/** Chrome's built-in Prompt API (`globalThis.LanguageModel`) with JSON Schema constrained output. */
private object PromptApiBackend : LanguageModelBackend {
    override suspend fun isAvailable(): Boolean = try {
        promptApiAvailability().await<JsString>().toString() == "available"
    } catch (_: Throwable) {
        false
    }

    override suspend fun complete(prompt: LanguageModelPrompt): String =
        promptApiComplete(prompt.system, prompt.user, prompt.responseSchema.toString()).await<JsString>().toString()
}

private fun promptApiAvailability(): Promise<JsString> = js(
    "(globalThis.LanguageModel ? globalThis.LanguageModel.availability({ expectedInputs: [{ type: 'text', languages: ['en'] }], expectedOutputs: [{ type: 'text', languages: ['en'] }] }) : Promise.resolve('unavailable'))"
)

private fun promptApiComplete(system: String, user: String, schema: String): Promise<JsString> = js(
    """(async () => {
        const languages = [{ type: 'text', languages: ['en'] }];
        const session = await globalThis.LanguageModel.create({
            initialPrompts: [{ role: 'system', content: system }],
            expectedInputs: languages,
            expectedOutputs: languages
        });
        try {
            return await session.prompt(user, { responseConstraint: JSON.parse(schema) });
        } finally {
            session.destroy();
        }
    })()"""
)
