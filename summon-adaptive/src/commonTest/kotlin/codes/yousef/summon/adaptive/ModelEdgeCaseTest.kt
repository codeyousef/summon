package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.behavior.ActionEvent
import codes.yousef.summon.adaptive.behavior.AdaptivePreferences
import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.behavior.InMemoryAdaptivePersistence
import codes.yousef.summon.adaptive.behavior.PersistedAdaptiveState
import codes.yousef.summon.adaptive.compiler.CompileRequest
import codes.yousef.summon.adaptive.compiler.CompileResult
import codes.yousef.summon.adaptive.compiler.CompilerWire
import codes.yousef.summon.adaptive.compiler.CompilerWireRequest
import codes.yousef.summon.adaptive.compiler.FixedWindowRateLimiter
import codes.yousef.summon.adaptive.compiler.MacroDraft
import codes.yousef.summon.adaptive.compiler.MacroPrompt
import codes.yousef.summon.adaptive.engine.RoutineConfig
import codes.yousef.summon.adaptive.engine.ScoringConfig
import codes.yousef.summon.adaptive.engine.StabilityConfig
import codes.yousef.summon.adaptive.engine.StabilityGuard
import codes.yousef.summon.adaptive.model.ActionDescriptor
import codes.yousef.summon.adaptive.model.ActionInvocation
import codes.yousef.summon.adaptive.model.MacroSource
import codes.yousef.summon.adaptive.model.MacroSpec
import codes.yousef.summon.adaptive.model.MacroStep
import codes.yousef.summon.adaptive.model.ParamSpec
import codes.yousef.summon.adaptive.model.ParamType
import codes.yousef.summon.adaptive.model.ParameterValidator
import codes.yousef.summon.adaptive.model.adaptiveAction
import codes.yousef.summon.core.time.ManualEpochClock
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModelEdgeCaseTest {
    private fun problems(type: ParamType, value: JsonPrimitive?, required: Boolean = true) =
        ParameterValidator.violations(listOf(ParamSpec("p", type, required)), if (value == null) emptyMap() else mapOf("p" to value))

    @Test
    fun everyParameterTypeEnforcesItsRules() {
        val text = ParamType.Text(maxLength = 5)
        assertTrue(problems(text, JsonPrimitive("hello")).isEmpty())
        assertTrue(problems(text, JsonPrimitive("too long")).single().contains("exceeds"))
        assertTrue(problems(text, JsonPrimitive(3)).single().contains("text"))

        val integer = ParamType.Integer(min = 1, max = 10)
        assertTrue(problems(integer, JsonPrimitive(5)).isEmpty())
        assertTrue(problems(integer, JsonPrimitive(0)).single().contains("at least"))
        assertTrue(problems(integer, JsonPrimitive(11)).single().contains("at most"))
        assertTrue(problems(integer, JsonPrimitive("5")).single().contains("whole number"))
        assertTrue(problems(integer, JsonPrimitive(2.5)).single().contains("whole number"))
        assertTrue(problems(ParamType.Integer(), JsonPrimitive(-99)).isEmpty(), "unbounded integers accept any value")

        val decimal = ParamType.Decimal(min = 0.5, max = 1.5)
        assertTrue(problems(decimal, JsonPrimitive(1.0)).isEmpty())
        assertTrue(problems(decimal, JsonPrimitive(2.0)).single().contains("at most"))
        assertTrue(problems(decimal, JsonPrimitive(0.1)).single().contains("at least"))
        assertTrue(problems(ParamType.Decimal(), JsonPrimitive(-1e9)).isEmpty())

        assertTrue(problems(ParamType.Flag, JsonPrimitive(true)).isEmpty())
        assertTrue(problems(ParamType.Flag, JsonPrimitive("true")).single().contains("true or false"))
        assertTrue(problems(ParamType.Flag, JsonPrimitive(1)).single().contains("true or false"))

        val choice = ParamType.Choice(listOf("email", "sms"))
        assertTrue(problems(choice, JsonPrimitive("sms")).isEmpty())
        assertTrue(problems(choice, JsonPrimitive(1)).single().contains("one of"))

        assertTrue(problems(text, null, required = false).isEmpty())
        assertTrue(problems(text, null).single().contains("Missing"))
    }

    @Test
    fun descriptorsRoundTripAndRejectInvalidDefinitions() {
        val descriptor = ActionDescriptor(
            id = "remind.overdue", label = "Send reminders", description = "Email customers",
            tags = setOf("billing"), requiredPermissions = setOf("invoices.remind"),
            parameters = listOf(
                ParamSpec("note", ParamType.Text(100), required = false, description = "Message"),
                ParamSpec("days", ParamType.Integer(1, 90)),
                ParamSpec("min", ParamType.Decimal(0.0, null)),
                ParamSpec("urgent", ParamType.Flag),
                ParamSpec("channel", ParamType.Choice(listOf("email")))
            )
        )
        val json = Json.encodeToString(ActionDescriptor.serializer(), descriptor)
        assertEquals(descriptor, Json.decodeFromString(ActionDescriptor.serializer(), json))
        assertEquals(ActionDescriptor("print", "Print"), Json.decodeFromString(ActionDescriptor.serializer(), """{"id":"print","label":"Print"}"""))

        assertFailsWith<IllegalArgumentException> { ActionDescriptor("Bad Id", "x") }
        assertFailsWith<IllegalArgumentException> { ActionDescriptor("x".repeat(65), "x") }
        assertFailsWith<IllegalArgumentException> { ActionDescriptor("ok", " ") }
        assertFailsWith<IllegalArgumentException> {
            ActionDescriptor("ok", "Ok", parameters = listOf(ParamSpec("a", ParamType.Flag), ParamSpec("a", ParamType.Flag)))
        }
        val action = adaptiveAction("print", "Print") {}
        assertEquals("print", action.id)
    }

    @Test
    fun invocationAccessorsAreTyped() {
        val invocation = ActionInvocation(
            "x",
            mapOf("s" to JsonPrimitive("text"), "n" to JsonPrimitive(7), "d" to JsonPrimitive(2.5), "b" to JsonPrimitive(true)),
            slotId = "toolbar"
        )
        assertEquals("text", invocation.string("s"))
        assertNull(invocation.string("n"), "numbers are not text")
        assertEquals(7L, invocation.long("n"))
        assertEquals(2.5, invocation.double("d"))
        assertEquals(true, invocation.boolean("b"))
        assertNull(invocation.long("missing"))
        assertNull(invocation.double("missing"))
        assertNull(invocation.boolean("missing"))
        assertEquals("toolbar", invocation.slotId)
    }

    @Test
    fun wireModelsRoundTripEveryVariant() {
        val results = listOf(
            CompileResult.Compiled(MacroDraft("Remind", listOf(MacroStep("remind.overdue", mapOf("min" to JsonPrimitive(500)))))),
            CompileResult.Unsupported("Slack isn't connected", "slack"),
            CompileResult.Unsupported("No"),
            CompileResult.Failed("timeout")
        )
        results.forEach { assertEquals(it, CompilerWire.decodeResult(CompilerWire.encodeResult(it))) }
        val requests = listOf(
            CompilerWireRequest(CompileRequest.FromText("Remind", "toolbar"), listOf("a")),
            CompilerWireRequest(CompileRequest.FromRoutine(listOf(MacroStep("a"), MacroStep("b")), "toolbar"), emptyList())
        )
        requests.forEach { assertEquals(it, CompilerWire.decodeRequest(CompilerWire.encodeRequest(it))) }
        assertNull(CompilerWire.decodeResult("nope"))
        assertNull(CompilerWire.decodeRequest("nope"))
        assertFailsWith<IllegalArgumentException> { CompileRequest.FromText(" ", "toolbar") }
        assertFailsWith<IllegalArgumentException> { CompileRequest.FromText("x".repeat(CompileRequest.MAX_REQUEST_LENGTH + 1), "toolbar") }
    }

    @Test
    fun promptAnswersCoverEveryShape() {
        assertIs<CompileResult.Failed>(MacroPrompt.parse("""{"status":"compiled","steps":[{"actionId":"a","params":{}}]}"""), "missing label")
        assertIs<CompileResult.Failed>(MacroPrompt.parse("""{"status":"compiled","label":" ","steps":[{"actionId":"a"}]}"""), "blank label")
        assertIs<CompileResult.Failed>(MacroPrompt.parse("""{"status":"compiled","label":"x"}"""), "missing steps")
        assertIs<CompileResult.Failed>(MacroPrompt.parse("""{"label":"x"}"""), "missing status")
        assertIs<CompileResult.Failed>(MacroPrompt.parse("}{"))
        val compiled = MacroPrompt.parse("""noise {"status":"compiled","label":"Print","steps":[{"actionId":"print"}]} trailing""")
        assertEquals(listOf(MacroStep("print")), assertIs<CompileResult.Compiled>(compiled).draft.steps)
        val unsupported = assertIs<CompileResult.Unsupported>(MacroPrompt.parse("""{"status":"unsupported","reason":" ","missingCapability":" "}"""))
        assertNull(unsupported.missingCapability)
        val routinePrompt = MacroPrompt.build(CompileRequest.FromRoutine(listOf(MacroStep("print")), "toolbar"), emptyList(), maxSteps = 3)
        assertTrue("Routine to save" in routinePrompt.user && "at most 3 steps" in routinePrompt.system)
    }

    @Test
    fun rateLimiterWindowsAndRemainingBudget() {
        val clock = ManualEpochClock()
        val limiter = FixedWindowRateLimiter(limit = 2, windowMillis = 1_000, clock = clock)
        assertEquals(2, limiter.remaining("dana"))
        assertTrue(limiter.tryAcquire("dana"))
        assertEquals(1, limiter.remaining("dana"))
        assertTrue(limiter.tryAcquire("dana"))
        assertEquals(false, limiter.tryAcquire("dana"))
        assertEquals(0, limiter.remaining("dana"))
        clock.advanceBy(1_000)
        assertEquals(2, limiter.remaining("dana"))
        assertTrue(limiter.tryAcquire("dana"))
        assertFailsWith<IllegalArgumentException> { FixedWindowRateLimiter(limit = 0) }
        assertFailsWith<IllegalArgumentException> { FixedWindowRateLimiter(windowMillis = 0) }
    }

    @Test
    fun configurationsRejectInvalidValues() {
        assertFailsWith<IllegalArgumentException> { ScoringConfig(halfLifeMillis = 0) }
        assertFailsWith<IllegalArgumentException> { ScoringConfig(timeOfDayWindowHours = 13) }
        assertFailsWith<IllegalArgumentException> { ScoringConfig(explorationBonus = -1.0) }
        assertFailsWith<IllegalArgumentException> { StabilityConfig(cooldownMillis = -1) }
        assertFailsWith<IllegalArgumentException> { StabilityConfig(promotionMargin = -0.1) }
        assertFailsWith<IllegalArgumentException> { RoutineConfig(minLength = 1) }
        assertFailsWith<IllegalArgumentException> { RoutineConfig(minLength = 3, maxLength = 2) }
        assertFailsWith<IllegalArgumentException> { RoutineConfig(minRepetitions = 1) }
        assertFailsWith<IllegalArgumentException> { RoutineConfig(maxGapMillis = 0) }
        assertFailsWith<IllegalArgumentException> {
            StabilityGuard().arrange("s", mapOf("a" to 1.0), maxVisible = -1, pinned = emptyList(), hidden = emptySet(), nowMillis = 0, navigationEpoch = 0)
        }
        val guard = StabilityGuard(StabilityConfig(cooldownMillis = 0))
        guard.arrange("s", mapOf("a" to 1.0, "b" to 2.0), 1, emptyList(), emptySet(), 0, 0)
        assertEquals(listOf("a"), guard.arrange("s", mapOf("a" to 9.0, "b" to 2.0), 1, emptyList(), emptySet(), 1, 0).visible, "no cooldown reorders immediately")
        guard.reset()
        assertEquals(listOf("a"), guard.arrange("s", mapOf("a" to 9.0, "b" to 2.0), 1, emptyList(), emptySet(), 2, 0).visible)
    }

    @Test
    fun persistedStateAndScopesValidate() = runTest {
        val state = PersistedAdaptiveState(
            events = listOf(ActionEvent("print", "toolbar", 1, 2, 3, mapOf("copies" to JsonPrimitive(2)))),
            preferences = AdaptivePreferences(
                pinned = mapOf("toolbar" to listOf("print")),
                hidden = mapOf("toolbar" to setOf("archive.paid")),
                macros = listOf(MacroSpec(id = "m", label = "M", slotId = "toolbar", steps = listOf(MacroStep("print")), source = MacroSource.ROUTINE)),
                dismissedRoutines = setOf(listOf("a", "b")),
                firstSeenMillis = mapOf("print" to 5L)
            )
        )
        val json = Json.encodeToString(PersistedAdaptiveState.serializer(), state)
        assertEquals(state, Json.decodeFromString(PersistedAdaptiveState.serializer(), json))
        val persistence = InMemoryAdaptivePersistence()
        val scope = AdaptiveScope("acme", "dana")
        assertNull(persistence.load(scope))
        persistence.save(scope, state)
        assertEquals(state, persistence.load(scope))
        assertFailsWith<IllegalArgumentException> { AdaptiveScope("", "dana") }
        assertFailsWith<IllegalArgumentException> { AdaptiveScope("acme", "") }
        assertTrue(MacroSpec.isMacroItem("macro:x") && !MacroSpec.isMacroItem("print"))
    }
}

class DefaultEncodingTest {
    private val json = kotlinx.serialization.json.Json { encodeDefaults = false }

    @Test
    fun defaultValuedModelsRoundTripWithoutWritingDefaults() {
        val descriptor = ActionDescriptor(
            "print", "Print",
            parameters = listOf(ParamSpec("p", ParamType.Text()), ParamSpec("n", ParamType.Integer()), ParamSpec("d", ParamType.Decimal()))
        )
        val encoded = json.encodeToString(ActionDescriptor.serializer(), descriptor)
        assertTrue("description" !in encoded && "maxLength" !in encoded && "min" !in encoded, encoded)
        assertEquals(descriptor, json.decodeFromString(ActionDescriptor.serializer(), encoded))

        val state = PersistedAdaptiveState()
        assertEquals(state, json.decodeFromString(PersistedAdaptiveState.serializer(), json.encodeToString(PersistedAdaptiveState.serializer(), state)))
        val prefs = AdaptivePreferences()
        assertEquals(prefs, json.decodeFromString(AdaptivePreferences.serializer(), json.encodeToString(AdaptivePreferences.serializer(), prefs)))
        val event = ActionEvent("print", "toolbar", 1, 2, 3)
        assertEquals(event, json.decodeFromString(ActionEvent.serializer(), json.encodeToString(ActionEvent.serializer(), event)))
        val macro = MacroSpec(id = "m", label = "M", slotId = "s", steps = listOf(MacroStep("print")), source = MacroSource.REQUEST)
        assertEquals(macro, json.decodeFromString(MacroSpec.serializer(), json.encodeToString(MacroSpec.serializer(), macro)))
        val unsupported = CompileResult.Unsupported("No")
        assertEquals(unsupported, CompilerWire.decodeResult(json.encodeToString(CompileResult.serializer(), unsupported)))
    }
}
