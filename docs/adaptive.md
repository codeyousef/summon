# Summon Adaptive

`summon-adaptive` is an opt-in module that reshapes toolbars around how each user works and lets
users request one-click shortcuts, without a chatbot and without model calls at runtime.

```kotlin
dependencies {
    implementation("codes.yousef:summon-adaptive:<version>")
}
```

## How it works

| Layer | What runs | Where |
|---|---|---|
| Action registry & behavior storage | Typed action catalog, bounded click log (2,000 events), per-tenant/user persistence | `commonMain`; IndexedDB → `localStorage` in browsers; in-memory or your database on the JVM |
| Behavioral engine | Decayed, context-aware scoring; hysteresis; routine detection; macro validation and execution | Pure Kotlin, deterministic, no inference |
| UI | `AdaptiveActionBar`/`AdaptiveSlot`, `RoutineSuggestion`, `AdaptiveCommandBar`, SSR hydration | `commonMain` + `jvmMain` |
| Offline compiler | Browser built-in AI → your backend endpoint → deterministic fallback | Runs at most once per request |

**Hard guarantees**

- Ranking, layout, and routine detection never call a model.
- A language model only *compiles*: it turns a request into a `MacroSpec`, a typed list of
  registered action ids and validated parameters. It never emits HTML, CSS, or JavaScript.
- Every macro is validated before it is saved and again before it runs: supported schema version,
  registered actions only, the user's permissions for every step, typed parameters, and at most
  10 steps.
- End users never enter an API key.

## 1. Register actions

```kotlin
val registry = ActionRegistry().apply {
    registerAll(
        adaptiveAction("filter.overdue", "Filter: Overdue", tags = setOf("filter")) { invoices.filter(Overdue) },
        adaptiveAction("sort.highest", "Sort: Highest") { invoices.sortByAmountDescending() },
        adaptiveAction("export.csv", "Export CSV", requiredPermissions = setOf("invoices.export")) { invoices.exportCsv() },
        adaptiveAction(
            "remind.overdue", "Send reminders",
            description = "Email customers with overdue invoices above an amount",
            requiredPermissions = setOf("invoices.remind"),
            parameters = listOf(ParamSpec("minAmount", ParamType.Decimal(min = 0.0)))
        ) { invocation -> reminders.send(minAmount = invocation.double("minAmount")!!) }
    )
}
```

Parameter types are `Text`, `Integer`, `Decimal`, `Flag`, and `Choice`.

## 2. Create the engine and render slots

```kotlin
val engine = AdaptiveEngine(
    registry = registry,
    scope = AdaptiveScope(tenantId = org.id, userId = user.id),
    persistence = BrowserAdaptivePersistence()       // InMemoryAdaptivePersistence() or your own on the JVM
)
engine.hydrateFromDocument()                         // server layout first (zero layout shift)
scope.launch { engine.restore() }                    // then local history

val environment = AdaptiveEnvironment(
    engine = engine,
    permissions = AdaptivePermissions.of(principal),  // or AdaptivePermissions(setOf(...))
    compiler = CompilerChain(registry, engine.validator, defaultMacroCompilers(
        remote = RemoteMacroCompiler(network, "/api/adaptive/compile")   // optional
    ), onFeatureRequest = backlog::record)
)

AdaptiveProvider(environment) {
    AdaptiveActionBar(
        slotId = "invoice-toolbar",
        candidates = listOf("filter.overdue", "sort.highest", "export.csv", "remind.overdue"),
        context = AdaptiveContext(route = "/invoices", attributes = mapOf("view" to view)),
        maxVisible = 3
    )
    RoutineSuggestion()                                // "Save 3-step routine as 1-click button?"
    AdaptiveCommandBar(slotId = "invoice-toolbar")     // Cmd/Ctrl+K or "+ Custom Action"; Enter submits, Escape closes
}
```

Use `AdaptiveSlot` for a fully custom rendering. It hands you the ranked visible and overflow
`AdaptiveItem`s with click and pin callbacks already wired. Call `engine.navigate()` on route
changes.

### Ranking and stability

- **Score**: exponentially decayed clicks (7-day half-life). Clicks in the same context count
  more, clicks on the same route count somewhat more, and clicks near the current hour of day
  count slightly more. Newly shipped actions get a small bonus that fades over 3 days.
  Tune with `ScoringConfig`.
- **Stability**: pinned items lead in the user's order, and hidden items stay in overflow. A slot
  is not reordered within 30 seconds of its last change unless the user navigates. An overflow
  item replaces a visible one only when it scores at least 20% higher. Tune with `StabilityConfig`.
- **Routines**: sequences of 2–4 actions with at most 60 seconds between steps, repeated 3 times,
  become suggestions unless already saved or dismissed. Saved routines keep their exact steps;
  a compiler may only choose the label.

## 3. Server rendering

```kotlin
val serverEngine = AdaptiveEngine(registry, AdaptiveScope(org.id, user.id), databasePersistence)
serverEngine.restore()
val adaptive = serverEngine.hydrationState(
    listOf(SlotRequest("invoice-toolbar", toolbarActions, AdaptiveContext("/invoices"), maxVisible = 3)),
    permissions
)
val publicState = PublicStateSlices.Empty.withAdaptive(adaptive).toPublicHydrationState()
call.respondSummonPipeline(pipeline, publicState) { InvoicePage(serverEnvironment) }
```

The client calls `engine.hydrateFromDocument()` before composing. The server layout is kept until
the cooldown passes or the user navigates, so first paint matches the HTML exactly.

## 4. Compiler chain

`defaultMacroCompilers(remote)` returns, in order:

1. **Browser built-in AI**: the Prompt API (`LanguageModel`) with a JSON Schema `responseConstraint`
   and English declared via `expectedInputs`/`expectedOutputs`. It is used only when
   `availability()` reports `available`. Verified with Chrome 154 and its on-device model: in
   the demo, "Remind overdue invoices over $500" compiled on-device for both JS and WASM with zero
   requests to the compile endpoint, and the resulting buttons ran the reminder action. Chrome
   needs 20 GB of free disk space to install the model; otherwise `availability()` stays
   `unavailable`, and the chain falls through to the next compiler.
2. **Remote endpoint** (optional): your `MacroCompilerService`.
3. **Deterministic**: always available. It saves routines verbatim with a generated label and
   matches text requests exactly against action labels, ids, and tags. Anything else is reported
   as unsupported.

The catalog a compiler sees contains only actions the user may run. A draft that fails validation,
or a compiler that is unavailable or throws, falls through to the next compiler. An *unsupported*
answer is final: the user sees its reason (for example "Slack isn't connected yet — request
logged."), and `onFeatureRequest` receives a `FeatureRequestEvent` for your backlog.

## 5. JVM compiler service

`MacroCompilerService` is framework-neutral. It rate limits each tenant and user (20 per day by
default), uses the server's own registry, strips actions the user can't run before any model sees
the catalog, validates output, and falls back to the deterministic compiler.

```kotlin
val providers = LanguageModelProviders()
    .register("anthropic") { settings -> AnthropicBackend(settings) }
    // .register("ollama") { settings -> MyOllamaBackend(settings) }

val service = MacroCompilerService(
    registry = registry,
    languageModel = providers.fromEnvironment(),   // null → deterministic only
    onFeatureRequest = backlog::record
)

// Ktor
routing {
    macroCompilerRoute(service) {
        // null → 401; resolve the caller from your session
        sessions.get<UserSession>()?.let { CompilerPrincipal(AdaptiveScope(it.tenantId, it.userId), it.adaptivePermissions()) }
    }
}

// Spring / Quarkus / Aether: call the service from your handler
// val response = service.handle(principal, requestBody)  → write response.status and response.body
```

Configure the provider with environment variables:

| Variable | Meaning |
|---|---|
| `SUMMON_ADAPTIVE_LLM_PROVIDER` | Name of a registered provider, e.g. `anthropic` |
| `SUMMON_ADAPTIVE_LLM_MODEL` | Model id |
| `SUMMON_ADAPTIVE_LLM_ENDPOINT` | Optional base URL (self-hosted models, gateways) |
| `SUMMON_ADAPTIVE_LLM_API_KEY` | Optional credential; stays on the server and is redacted from `toString()` |

Summon ships no provider clients. Implement `LanguageModelBackend` with each provider's official
SDK. For Claude, using the Anthropic Java SDK (`com.anthropic:anthropic-java`); this exact code
is compiled and tested in
`summon-adaptive/src/jvmTest/kotlin/codes/yousef/summon/adaptive/AnthropicBackendExample.kt`:

```kotlin
class AnthropicBackend(private val settings: LanguageModelSettings) : LanguageModelBackend {
    private val client: AnthropicClient = AnthropicOkHttpClient.builder()
        .apiKey(requireNotNull(settings.apiKey) { "SUMMON_ADAPTIVE_LLM_API_KEY is required" })
        .build()

    override suspend fun isAvailable(): Boolean = true

    fun params(prompt: LanguageModelPrompt): MessageCreateParams = MessageCreateParams.builder()
        .model(settings.model) // e.g. "claude-opus-5-5"
        .maxTokens(4_096L)
        .system(prompt.system)
        .addUserMessage(prompt.user)
        .build()

    override suspend fun complete(prompt: LanguageModelPrompt): String = withContext(Dispatchers.IO) {
        val message = client.messages().create(params(prompt))
        message.content().joinToString("") { block -> block.text().map { it.text() }.orElse("") }
    }
}
```

Unparseable or schema-violating answers become a compiler failure, and the chain falls back to
the deterministic compiler. Production backends should also check `message.stopReason()`: if the
model declined (`refusal`), throw, and the chain moves to the next compiler. Consider enabling the
API's server-side refusal fallbacks as well.

## End-to-end demo

`e2e-tests/fixtures/adaptive` is the Invoice Manager from the
[demo script](roadmap/v0.9.0-adaptive-demo-script.md), built for JS and WASM.
`e2e-tests/tests/adaptive-demo.spec.ts` drives it in real browsers: routine promotion with zero
compiler calls, pinning, Ctrl+K → type → Enter creating a pinned button with exactly one
compiler call, unsupported requests, persistence across reloads, the query cache, suspense,
error boundaries, forms, and a check that the page does no DOM work at rest.

```bash
cd summon/e2e-tests/fixtures/adaptive && ../../../gradlew jsBrowserDevelopmentWebpack wasmJsBrowserDevelopmentWebpack
cd ../.. && ./run-adaptive-container.sh   # pinned Playwright image: Chromium, Firefox, WebKit
```

`SUMMON_ADAPTIVE_BACKEND=jvm` serves the demo from a Ktor server that mounts the real
`MacroCompilerService` (see `e2e-tests/README.md`).

## Security notes

- All three permission uses (slot filtering, macro validation, catalog stripping) go through
  `AdaptivePermissions`.
- Browser records are keyed by an injective encoding of tenant and user ids, so data never mixes
  on shared devices.
- Behavior events store hashes of the route and context, never raw values or DOM selectors.
