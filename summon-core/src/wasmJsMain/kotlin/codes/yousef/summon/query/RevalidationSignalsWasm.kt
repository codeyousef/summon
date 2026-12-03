package codes.yousef.summon.query

import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.events.Event

actual fun platformRevalidationSignals(): RevalidationSignals = RevalidationSignals { onFocus, onReconnect ->
    val focus: (Event) -> Unit = { onFocus() }
    val visibility: (Event) -> Unit = { if (isDocumentVisible()) onFocus() }
    val online: (Event) -> Unit = { onReconnect() }
    window.addEventListener("focus", focus)
    document.addEventListener("visibilitychange", visibility)
    window.addEventListener("online", online)
    val remove = {
        window.removeEventListener("focus", focus)
        document.removeEventListener("visibilitychange", visibility)
        window.removeEventListener("online", online)
    }
    remove
}

private fun isDocumentVisible(): Boolean = js("document.visibilityState === 'visible'")
