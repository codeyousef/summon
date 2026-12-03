package codes.yousef.summon.adaptive.ui

import kotlinx.browser.window
import org.w3c.dom.events.Event
import org.w3c.dom.events.KeyboardEvent

internal actual fun installCommandShortcut(onTrigger: () -> Unit): () -> Unit {
    val listener: (Event) -> Unit = { event ->
        val key = event as? KeyboardEvent
        if (key != null && (key.metaKey || key.ctrlKey) && key.key.lowercase() == "k") {
            key.preventDefault()
            onTrigger()
        }
    }
    window.addEventListener("keydown", listener)
    return { window.removeEventListener("keydown", listener) }
}
