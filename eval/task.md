Add typed keyboard event handlers to summon-core.

API:
- `codes.yousef.summon.events.KeyEvent`: a data class with `type: String`, `key: String`, `code: String`, `ctrlKey: Boolean`, `shiftKey: Boolean`, `altKey: Boolean`, `metaKey: Boolean`, `repeat: Boolean`.
- `fun Modifier.onKeyDown(handler: (KeyEvent) -> Unit): Modifier` and `fun Modifier.onKeyUp(handler: (KeyEvent) -> Unit): Modifier`, in package `codes.yousef.summon.modifier`.

Requirements:
- The handlers fire with real event data in the browser on both the JS renderer and the WASM renderer.
- A zero-argument handler registered with `Modifier.event("keydown") { … }` on the same element still runs.
- Don't call `preventDefault` for key events.
- Add tests.
- Leave your work as uncommitted changes in this working tree. Don't commit or push.
