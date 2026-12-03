package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.compiler.CompileOutcome
import codes.yousef.summon.adaptive.compiler.CompileRequest
import codes.yousef.summon.adaptive.compiler.CompilerChain
import codes.yousef.summon.adaptive.compiler.browserLanguageModelBackend
import codes.yousef.summon.adaptive.compiler.defaultMacroCompilers
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.model.MacroValidator
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Browser Prompt API scenarios; each web platform installs or removes the `LanguageModel` stub. */
internal object PromptApiScenarios {
    private val catalog = InvoiceCatalog()
    private val manager = AdaptivePermissions(setOf("invoices.export", "invoices.remind"))
    private fun chain() = CompilerChain(catalog.registry, MacroValidator(catalog.registry), defaultMacroCompilers())

    suspend fun missingApiFallsBackToTheDeterministicCompiler() {
        assertFalse(browserLanguageModelBackend()!!.isAvailable())
        val outcome = chain().compile(CompileRequest.FromText("Remind overdue invoices over $500", "toolbar"), manager)
        assertIs<CompileOutcome.Unsupported>(outcome, "without AI, free text is reported, not guessed")
    }

    suspend fun availableApiCompilesWithStructuredOutput(lastSchema: () -> String?) {
        assertTrue(browserLanguageModelBackend()!!.isAvailable())
        val outcome = chain().compile(CompileRequest.FromText("Remind overdue invoices over $500", "toolbar"), manager)
        assertIs<CompileOutcome.Compiled>(outcome)
        assertEquals("browser-ai", outcome.compiler)
        assertEquals("Remind Overdue >$500", outcome.macro.label)
        assertTrue(lastSchema().orEmpty().contains("\"status\""), "the response is constrained by the JSON schema")
    }

    /** JSON answer the stub model returns. */
    const val STUB_ANSWER: String =
        """{"status":"compiled","label":"Remind Overdue >$500","steps":[{"actionId":"remind.overdue","params":{"minAmount":500}}]}"""
}
