package codes.yousef.summon.adaptive.ui

import kotlinx.browser.window
import org.w3c.dom.Element
import org.w3c.dom.events.Event
import org.w3c.dom.events.KeyboardEvent

internal actual fun installCommandBarKeys(onOpen: () -> Unit, onSubmit: () -> Unit, onClose: () -> Unit): () -> Unit {
    val listener: (Event) -> Unit = { event ->
        val key = event as? KeyboardEvent
        if (key != null) {
            val insidePalette = (key.target as? Element)?.closest("[$COMMAND_BAR_ATTRIBUTE]") != null
            when {
                (key.metaKey || key.ctrlKey) && key.key.lowercase() == "k" -> { key.preventDefault(); onOpen() }
                insidePalette && key.key == "Enter" -> { key.preventDefault(); onSubmit() }
                insidePalette && key.key == "Escape" -> onClose()
            }
        }
    }
    window.addEventListener("keydown", listener)
    return { window.removeEventListener("keydown", listener) }
}
