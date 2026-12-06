package codes.yousef.summon.components.foundation

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.DisposableEffect
import codes.yousef.summon.runtime.LocalPlatformRenderer

private val documentAttributeName = Regex("[A-Za-z][A-Za-z0-9_.:-]{0,63}")

/**
 * Sets attributes on the document root element (`<html>`) while this composable is in the
 * composition, e.g. `DocumentAttributes("data-theme" to "dark")`. Server rendering writes them into
 * the document, so the first paint already has them; in the browser they are removed again when
 * the composable leaves the composition.
 *
 * Event-handler attributes (`on*`) are rejected.
 */
@Composable
fun DocumentAttributes(attributes: Map<String, String>) {
    attributes.forEach { (name, value) ->
        require(name.matches(documentAttributeName)) { "Invalid document attribute name: $name" }
        require(!name.startsWith("on", ignoreCase = true)) { "Event-handler attributes are not allowed on the document root" }
        require(value.none { it.code < 0x20 && it != '\t' }) { "Document attribute values may not contain control characters" }
    }
    val renderer = LocalPlatformRenderer.current
    renderer.renderDocumentAttributes(attributes)
    DisposableEffect(attributes.keys.sorted()) {
        { renderer.renderDocumentAttributes(attributes.keys.associateWith { null }) }
    }
}

/** Sets attributes on the document root element; see the map overload. */
@Composable
fun DocumentAttributes(vararg attributes: Pair<String, String>) = DocumentAttributes(attributes.toMap())

/**
 * Uses [src], a root-relative first-party script such as `/app.js`, as the client entry point of
 * a hydrated server document instead of Summon's bootloader. Use it when your own Kotlin/JS or
 * Kotlin/Wasm bundle mounts the page.
 */
@Composable
fun ClientBundle(src: String) {
    require(src.startsWith("/") && !src.startsWith("//") && '\\' !in src && src.none { it.isWhitespace() || it == '"' || it == '<' }) {
        "ClientBundle src must be a root-relative first-party URL"
    }
    LocalPlatformRenderer.current.renderClientBundle(src)
}
