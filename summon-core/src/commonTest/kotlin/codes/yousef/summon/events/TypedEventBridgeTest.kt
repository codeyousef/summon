package codes.yousef.summon.events

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TypedEventBridgeTest {
    @Test
    fun classifiesDragAndPointerEvents() {
        listOf("dragstart", "dragover", "dragenter", "dragleave", "dragend", "drop").forEach { assertTrue(TypedEventBridge.isDragEvent(it), it) }
        listOf("pointerdown", "contextmenu", "click").forEach { assertFalse(TypedEventBridge.isDragEvent(it), it) }
    }

    @Test
    fun onlyDropTargetEventsCancelTheDefault() {
        assertTrue(TypedEventBridge.cancelsDefault("dragover"))
        assertTrue(TypedEventBridge.cancelsDefault("dragenter"))
        assertTrue(TypedEventBridge.cancelsDefault("drop"))
        assertFalse(TypedEventBridge.cancelsDefault("dragstart"))
        assertFalse(TypedEventBridge.cancelsDefault("contextmenu"))
    }

    @Test
    fun mergesAndLooksUpEventNamesCaseInsensitively() {
        assertEquals(setOf("click", "dragover"), TypedEventBridge.eventNames(setOf("Click"), setOf("dragover", "click")))
        val handlers = mapOf("DragOver" to 1, "click" to 2)
        assertEquals(1, TypedEventBridge.lookup(handlers, "dragover"))
        assertEquals(2, TypedEventBridge.lookup(handlers, "click"))
        assertNull(TypedEventBridge.lookup(handlers, "drop"))
    }

    @Test
    fun mapsNativeFieldsOntoSummonEvents() {
        val fields = NativeEventFields("pointerdown", 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 2, 1, true, true, true, true, 0.5f, "pen")
        val pointer = TypedEventBridge.pointer(fields)
        assertEquals(PointerEvent(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, "pointerdown", 2, 1, true, true, true, true, 0.5f, "pen"), pointer)
        val transfer = DataTransfer().apply { setData("text/plain", "INV-1") }
        val drag = TypedEventBridge.drag(fields.copy(type = "drop"), transfer)
        assertEquals("drop", drag.type)
        assertEquals(3.0, drag.clientX)
        assertEquals("INV-1", drag.dataTransfer.getData("text/plain"))
    }

    @Test
    fun dataTransferListsAndClearsFormats() {
        val transfer = DataTransfer()
        transfer.setData("a", "1"); transfer.setData("b", "2")
        assertEquals(setOf("a", "b"), transfer.types)
        transfer.clearData("a")
        assertEquals(setOf("b"), transfer.types)
        assertEquals("", transfer.getData("a"))
        transfer.clearData()
        assertTrue(transfer.types.isEmpty())
    }
}
