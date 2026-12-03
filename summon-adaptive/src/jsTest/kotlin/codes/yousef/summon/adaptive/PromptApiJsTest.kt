package codes.yousef.summon.adaptive

import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test

class PromptApiJsTest {
    @AfterTest
    fun removeStub() {
        js("delete globalThis.LanguageModel; delete globalThis.__summonLastSchema")
    }

    @Test
    fun missingApiFallsBack() = runTest { PromptApiScenarios.missingApiFallsBackToTheDeterministicCompiler() }

    @Test
    fun availableApiCompiles() = runTest {
        installStub(PromptApiScenarios.STUB_ANSWER)
        PromptApiScenarios.availableApiCompilesWithStructuredOutput { js("globalThis.__summonLastSchema") as String? }
    }

    private fun installStub(answer: String) {
        val install = js(
            """(function (answer) {
                globalThis.LanguageModel = {
                    availability: function () { return Promise.resolve('available'); },
                    create: function () {
                        return Promise.resolve({
                            prompt: function (text, options) {
                                globalThis.__summonLastSchema = JSON.stringify(options.responseConstraint);
                                return Promise.resolve(answer);
                            },
                            destroy: function () {}
                        });
                    }
                };
            })"""
        )
        install(answer)
    }
}
