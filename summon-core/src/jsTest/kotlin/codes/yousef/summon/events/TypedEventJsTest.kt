package codes.yousef.summon.events

import codes.yousef.summon.js.testutil.ensureJsDom
import kotlinx.browser.document
import org.w3c.dom.events.MouseEvent
import org.w3c.dom.events.MouseEventInit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class TypedEventJsTest {
    private val rootId = "typed-event-js-root"

    @BeforeTest
    fun setUp() {
        ensureJsDom()
        document.body!!.appendChild(document.createElement("div").also { it.id = rootId })
    }

    @AfterTest
    fun tearDown() {
        document.getElementById(rootId)?.let { it.parentNode?.removeChild(it) }
    }

    @Test
    fun typedHandlersReceiveEventData() = TypedEventDomScenarios.typedHandlersReceiveEventData(rootId) { selector, type ->
        val event = MouseEvent(type, MouseEventInit(clientX = 12, clientY = 34, bubbles = true, cancelable = true))
        document.querySelector(selector)!!.dispatchEvent(event)
        event.defaultPrevented
    }
}
