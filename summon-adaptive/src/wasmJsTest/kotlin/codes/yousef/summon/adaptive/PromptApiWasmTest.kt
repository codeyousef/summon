@file:OptIn(ExperimentalWasmJsInterop::class)

package codes.yousef.summon.adaptive

import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test

class PromptApiWasmTest {
    @AfterTest
    fun removeStub() = removePromptApiStub()

    @Test
    fun missingApiFallsBack() = runTest { PromptApiScenarios.missingApiFallsBackToTheDeterministicCompiler() }

    @Test
    fun availableApiCompiles() = runTest {
        installPromptApiStub(PromptApiScenarios.STUB_ANSWER)
        PromptApiScenarios.availableApiCompilesWithStructuredOutput { lastPromptSchema()?.toString() }
    }
}

private fun removePromptApiStub(): Unit = js("{ delete globalThis.LanguageModel; delete globalThis.__summonLastSchema; }")

private fun lastPromptSchema(): JsString? = js("globalThis.__summonLastSchema ?? null")

private fun installPromptApiStub(answer: String): Unit = js(
    """{
        globalThis.LanguageModel = {
            availability: () => Promise.resolve('available'),
            create: () => Promise.resolve({
                prompt: (text, options) => {
                    globalThis.__summonLastSchema = JSON.stringify(options.responseConstraint);
                    return Promise.resolve(answer);
                },
                destroy: () => {}
            })
        };
    }"""
)
