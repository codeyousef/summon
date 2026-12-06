---
name: summon
description: Use when building an app with the Summon Kotlin Multiplatform UI framework (codes.yousef:summon) — components, state, routing, forms, data fetching, styling, or server rendering. Gives the current (0.9.x) APIs and the mistakes that compile but break at runtime.
---

# Building apps with Summon

Summon is a Compose-style UI library for the browser (JS, WASM) and the JVM (server rendering). Artifact: `codes.yousef:summon:0.9.1.0` on Maven Central. Everything lives under `codes.yousef.summon`.

When unsure of a signature, read the real source rather than guessing: Gradle doesn't fetch it, but Maven Central has it at `https://repo1.maven.org/maven2/codes/yousef/summon/0.9.1.0/summon-0.9.1.0-sources.jar` (common code; `summon-js`/`summon-jvm` for platform code). Unzip it somewhere outside the project. Summon is not Jetpack Compose: `Modifier()` is a constructor call, `mutableStateOf`/`remember` come from Summon's packages, and many Compose APIs don't exist.

## Setup

```kotlin
// build.gradle.kts
kotlin {
    js(IR) { browser(); binaries.executable() }
    jvm()
    sourceSets { commonMain.dependencies { implementation("codes.yousef:summon:0.9.1.0") } }
}
```

```kotlin
// jsMain: the element must already exist in index.html (<div id="root">)
fun main() { mountComposableRoot("root") { App() } }   // codes.yousef.summon.mountComposableRoot
```

`mountComposableRoot` throws on the JVM; render HTML on the server instead (see Server rendering).

## Components and state

```kotlin
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.display.Text
import codes.yousef.summon.components.input.Button
import codes.yousef.summon.components.input.Checkbox
import codes.yousef.summon.components.input.TextField
import codes.yousef.summon.components.layout.Column
import codes.yousef.summon.components.layout.Row
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.runtime.key
import codes.yousef.summon.runtime.remember
import codes.yousef.summon.state.mutableStateOf

@Composable
fun Todos() {
    val draft = remember { mutableStateOf("") }
    val items = remember { mutableStateOf(listOf<String>()) }
    Column(modifier = Modifier().padding(16)) {
        TextField(value = draft.value, onValueChange = { draft.value = it }, placeholder = "New task")
        Button(onClick = { items.value = items.value + draft.value; draft.value = "" }, label = "Add")
        items.value.forEach { item ->
            key(item) { Row { Text(item) } }
        }
    }
}
```

- State is `mutableStateOf(x)` read and written through `.value`. Replace collections (`list + item`) rather than mutating them in place.
- `Button` takes `label: String`, not a content lambda. `Checkbox(checked, onCheckedChange, label = ...)`.
- Text styling is through `Modifier`; `Text(text, modifier)`.
- Attributes: `Modifier().attribute("data-testid", "add")`, `.id("x")`, `.className("c")`. Click on any element: `Modifier().onClick { }`.
- Size helpers take numbers as pixels: `.padding(16)`, `.borderRadius(8)`; strings for anything else: `.padding("1rem 2rem")`, `.backgroundColor("#0b0a1d")`, `.color("#fff")`.

## Keys: the runtime-only bugs

1. **`remember` is positional.** Wrap every conditional branch and every list item that holds `remember`ed state or effects in `key(...) { }` (`codes.yousef.summon.runtime.key`). Otherwise removing one item hands its state to the next.
2. **DOM nodes are matched by position in the whole tree.** When content is inserted earlier on the page, later unkeyed elements are rebuilt: CSS entrance animations replay, `Iframe`s reload, focus is lost. Give such elements a DOM key: `Modifier().attribute("key", "stable-id")`. Lists that add or remove items need both kinds of key.

## Effects

`LaunchedEffect(key) { /* suspend */ }`, `DisposableEffect(key) { ...; { cleanup } }`, `SideEffect { }`, all in `codes.yousef.summon.runtime`. There is no `onMount` or `effectWithDeps`.

## Routing

```kotlin
val router = createRouter {                     // codes.yousef.summon.routing.*
    acceptQueryParameters()                     // query strings are rejected unless you opt in
    route("/") { HomePage() }
    route("/tasks/:id") { params -> TaskPage(params["id"]) }   // or "/tasks/{id}"
    route("/tasks") { params -> TaskList(filter = params.query["filter"] ?: "all") }
}
mountComposableRoot("root") { RouterComponent(router, router.currentPath) }
// navigate: router.navigate("/tasks?filter=open"); links: Link(text = "Open", href = "/tasks/1")
```

Path parameters are `:name` or `{name}`; `*` as the last segment matches the rest. `[id]` and `[...slug]` are file-routing names and don't work in `route()`. Register more specific routes first.

## Forms

```kotlin
val form = rememberFormController(mapOf("title" to ""))   // codes.yousef.summon.components.forms
form.register("title", validators = listOf(/* Validator */))
val title = form.field("title")      // value, error, isTouched, onValueChange, onBlur
TextField(value = title.value, onValueChange = title.onValueChange)
if (title.isTouched && title.error != null) Text(title.error!!)
// in a coroutine: form.submit { values -> save(values) }  returns false if invalid
```

## Data fetching

```kotlin
val client = remember { QueryClient() }                    // codes.yousef.summon.query.*
QueryClientProvider(client) {
    val state = rememberQuery(QueryKey("tasks")) { api.loadTasks() }.value
    when {
        state.isLoading -> Text("Loading")
        state.isError -> Text("Failed: ${state.error?.message}")
        else -> state.data?.forEach { key(it.id) { TaskRow(it) } }
    }
}
// after a write: client.invalidateQueries(QueryKey("tasks"))
```

`Suspense(fallback = { ... }) { rememberSuspenseResource(id) { load(id) }.read() }` and `ErrorBoundary(fallback = { error, reset -> ... }) { ... }` are in `codes.yousef.summon.components.feedback`.

## Styling

Inline: chain `Modifier` calls. Shared rules and fonts: `TypedStyleSheet { rule(StyleSelector.className("card"), Modifier().padding(16)); fontFace(...); keyframes(...) }` rendered inside the root composable. `DocumentAttributes("data-theme" to "dark")` sets attributes on `<html>`.

## Server rendering (JVM)

With Ktor: `call.respondSummon(title = "Tasks") { App() }` (`codes.yousef.summon.integration.ktor.KtorRenderer.Companion.respondSummon`) renders a full document; `respondSummonHydrated` adds hydration. `ClientBundle("/app.js")` inside the content makes the page load your own bundle. Without Ktor: `PlatformRenderer().renderComposableRoot { App() }` or `renderComposableRootWithHydration { }`.
