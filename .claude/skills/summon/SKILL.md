---
name: summon
description: Use when changing the Summon framework itself (renderers, components, modifiers, routing, SSR, events) or building apps with it.
---

# Working on Summon

The tests and docs are the reference; read them rather than relying on memory of the API.

- **Renderer parity.** Browser behaviour is implemented twice: `summon-core/src/jsMain/kotlin/codes/yousef/summon/runtime/PlatformRenderer.kt` and `summon-core/src/wasmJsMain/kotlin/codes/yousef/summon/runtime/PlatformRenderer.kt`. Change both together. `PlatformRenderer` is an `expect` class, so a new method also needs a JVM actual.
- **Shared browser tests.** Write a DOM scenario once in `commonTest` and call it from a small JS test and a small WASM test. For an example, see `summon-core/src/commonTest/kotlin/codes/yousef/summon/components/foundation/DocumentDomScenarios.kt` and its `DocumentJsTest` and `DocumentWasmTest` callers.
- **Events.** Handlers that need event data are stored as `complexEventHandlers`. Both renderers deliver them through `summon-core/src/commonMain/kotlin/codes/yousef/summon/events/TypedEventBridge.kt`, so extend that bridge rather than adding per-platform paths.
- **Styling.** App code uses `Modifier` and `TypedStyleSheet`, not CSS strings, and never manipulates the DOM directly. Global CSS goes through `renderGlobalStyle`.
- **Where things are documented.** User-facing behaviour lives in `docs/` (routing, styling, SSR, events, application architecture). Update the relevant page and `CHANGELOG.md` when behaviour changes.
