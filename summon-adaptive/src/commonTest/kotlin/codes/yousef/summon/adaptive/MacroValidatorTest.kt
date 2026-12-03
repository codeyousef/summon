package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.engine.MacroRunner
import codes.yousef.summon.adaptive.engine.RunResult
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.model.MacroSource
import codes.yousef.summon.adaptive.model.MacroSpec
import codes.yousef.summon.adaptive.model.MacroStep
import codes.yousef.summon.adaptive.model.MacroValidator
import codes.yousef.summon.adaptive.model.MacroViolation
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MacroValidatorTest {
    private val catalog = InvoiceCatalog()
    private val validator = MacroValidator(catalog.registry, maxSteps = 10)
    private val manager = AdaptivePermissions(setOf("invoices.export", "invoices.remind"))

    private fun macro(vararg steps: MacroStep, version: Int = MacroSpec.CURRENT_SCHEMA_VERSION, label: String = "Remind Overdue >$500") =
        MacroSpec(version, "m1", label, "toolbar", steps.toList(), MacroSource.REQUEST)

    private val remind = MacroStep("remind.overdue", mapOf("minAmount" to JsonPrimitive(500)))

    @Test
    fun validMacroPasses() {
        assertTrue(validator.isValid(macro(MacroStep("filter.overdue"), remind), manager))
    }

    @Test
    fun unsupportedSchemaVersionIsRejected() {
        assertIs<MacroViolation.UnsupportedVersion>(validator.violations(macro(remind, version = 2), manager).single())
    }

    @Test
    fun unknownActionsAreRejected() {
        assertIs<MacroViolation.UnknownAction>(validator.violations(macro(MacroStep("slack.post")), manager).single())
    }

    @Test
    fun unauthorizedStepsAreRejected() {
        val viewer = AdaptivePermissions(setOf("invoices.export"))
        val violation = validator.violations(macro(MacroStep("filter.overdue"), remind), viewer).single()
        assertIs<MacroViolation.Forbidden>(violation)
        assertEquals(setOf("invoices.remind"), violation.missing)
    }

    @Test
    fun parametersMustMatchDeclaredTypes() {
        val cases = listOf(
            mapOf("minAmount" to JsonPrimitive("500")) to "must be a number",
            mapOf("minAmount" to JsonPrimitive(-1)) to "at least",
            emptyMap<String, JsonPrimitive>() to "Missing",
            mapOf("minAmount" to JsonPrimitive(1), "channel" to JsonPrimitive("pager")) to "one of",
            mapOf("minAmount" to JsonPrimitive(1), "html" to JsonPrimitive("<script>")) to "Unknown parameter"
        )
        cases.forEach { (params, expected) ->
            val violation = validator.violations(macro(MacroStep("remind.overdue", params)), manager).single()
            assertIs<MacroViolation.InvalidParameters>(violation)
            assertTrue(violation.problems.any { expected in it }, "$params -> ${violation.problems}")
        }
    }

    @Test
    fun stepCountAndLabelAreBounded() {
        val tooMany = macro(*Array(11) { MacroStep("print") })
        assertTrue(validator.violations(tooMany, manager).any { it is MacroViolation.InvalidStepCount })
        assertTrue(validator.violations(macro(), manager).any { it is MacroViolation.InvalidStepCount })
        assertTrue(validator.violations(macro(MacroStep("print"), label = " "), manager).any { it is MacroViolation.InvalidLabel })
    }

    @Test
    fun runnerRevalidatesAndStopsAtTheFirstFailingStep() = runTest {
        val runner = MacroRunner(catalog.registry, validator)
        assertIs<RunResult.Rejected>(runner.run(macro(remind), AdaptivePermissions.None))
        assertTrue(catalog.executed.isEmpty(), "nothing runs when validation fails")

        assertEquals(RunResult.Completed, runner.run(macro(MacroStep("filter.overdue"), remind), manager))
        assertEquals(listOf("filter.overdue", "remind.overdue>500"), catalog.executed)

        catalog.registry.register(codes.yousef.summon.adaptive.model.adaptiveAction("explode", "Explode") { error("boom") })
        val failed = runner.run(macro(MacroStep("explode"), MacroStep("print")), manager)
        assertIs<RunResult.Failed>(failed)
        assertEquals(0, failed.step)
        assertTrue("print" !in catalog.executed)
    }
}
