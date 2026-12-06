package codes.yousef.summon.events

import codes.yousef.summon.components.layout.Box
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.attribute
import codes.yousef.summon.modifier.event
import codes.yousef.summon.modifier.onContextMenu
import codes.yousef.summon.modifier.onDragOver
import codes.yousef.summon.modifier.onDrop
import codes.yousef.summon.mountComposableRoot
import codes.yousef.summon.runtime.ImmediateScheduler
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Typed event handlers (registered with event data) on the JS and WASM renderers. [dispatch]
 * fires a cancelable mouse event of the given type at clientX=12, clientY=34 on the element
 * matching the selector and returns whether its default was prevented.
 */
internal object TypedEventDomScenarios {
    fun typedHandlersReceiveEventData(rootId: String, dispatch: (selector: String, type: String) -> Boolean) {
        var pointer: PointerEvent? = null
        var over: DragEvent? = null
        var dropped: DragEvent? = null
        var plainClicks = 0
        val mounted = mountComposableRoot(rootId, ImmediateScheduler()) {
            Box(modifier = Modifier().attribute("data-typed", "menu").onContextMenu { e: PointerEvent -> pointer = e }.event("contextmenu") { plainClicks++ }) {}
            Box(modifier = Modifier().attribute("data-typed", "zone").onDragOver { e: DragEvent -> over = e }.onDrop { e: DragEvent -> dropped = e }) {}
        }
        try {
            assertEquals(false, dispatch("[data-typed='menu']", "contextmenu"))
            val received = assertNotNull(pointer, "onContextMenu must receive a PointerEvent")
            assertEquals(12.0, received.clientX)
            assertEquals(34.0, received.clientY)
            assertEquals("contextmenu", received.type)
            assertEquals(1, plainClicks, "a zero-argument handler on the same event still runs")

            assertTrue(dispatch("[data-typed='zone']", "dragover"), "a typed dragover handler must cancel the default so drops can fire")
            assertEquals("dragover", assertNotNull(over).type)
            assertTrue(dispatch("[data-typed='zone']", "drop"))
            val drop = assertNotNull(dropped, "onDrop must receive a DragEvent")
            assertEquals(12.0, drop.clientX)
            assertEquals(34.0, drop.clientY)
        } finally {
            mounted.dispose()
        }
    }
}
