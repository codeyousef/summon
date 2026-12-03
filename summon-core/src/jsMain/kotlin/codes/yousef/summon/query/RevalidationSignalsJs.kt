package codes.yousef.summon.query

import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.events.Event
import org.w3c.dom.events.EventListener

actual fun platformRevalidationSignals(): RevalidationSignals = RevalidationSignals { onFocus, onReconnect ->
    val focus = EventListener { onFocus() }
    val visibility = EventListener { if (document.asDynamic().visibilityState == "visible") onFocus() }
    val online = EventListener { _: Event -> onReconnect() }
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
