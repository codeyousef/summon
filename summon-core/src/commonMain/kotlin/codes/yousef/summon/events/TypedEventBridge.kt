package codes.yousef.summon.events

/**
 * Native pointer/drag fields extracted by a browser renderer before dispatching a typed handler
 * registered through `Modifier.complexEventHandlers`.
 */
internal data class NativeEventFields(
    val type: String,
    val offsetX: Double = 0.0,
    val offsetY: Double = 0.0,
    val clientX: Double = 0.0,
    val clientY: Double = 0.0,
    val screenX: Double = 0.0,
    val screenY: Double = 0.0,
    val button: Int = 0,
    val buttons: Int = 0,
    val ctrlKey: Boolean = false,
    val shiftKey: Boolean = false,
    val altKey: Boolean = false,
    val metaKey: Boolean = false,
    val pressure: Float = 0f,
    val pointerType: String = "mouse"
)

/** Maps native browser events onto Summon's [DragEvent] and [PointerEvent] for typed handlers. */
internal object TypedEventBridge {
    /** Drag-and-drop events receive a [DragEvent]; everything else receives a [PointerEvent]. */
    fun isDragEvent(eventName: String): Boolean = eventName.startsWith("drag") || eventName == "drop"

    /**
     * A typed `dragover`/`dragenter` handler marks its element as a drop target, which requires the
     * browser default to be cancelled; `drop` is cancelled so the browser doesn't open the data.
     */
    fun cancelsDefault(eventName: String): Boolean = eventName == "dragover" || eventName == "dragenter" || eventName == "drop"

    fun pointer(fields: NativeEventFields): PointerEvent = PointerEvent(
        x = fields.offsetX, y = fields.offsetY, clientX = fields.clientX, clientY = fields.clientY,
        screenX = fields.screenX, screenY = fields.screenY, type = fields.type, button = fields.button,
        buttons = fields.buttons, ctrlKey = fields.ctrlKey, shiftKey = fields.shiftKey, altKey = fields.altKey,
        metaKey = fields.metaKey, pressure = fields.pressure, pointerType = fields.pointerType
    )

    fun drag(fields: NativeEventFields, transfer: DataTransfer): DragEvent = DragEvent(
        x = fields.offsetX, y = fields.offsetY, clientX = fields.clientX, clientY = fields.clientY,
        screenX = fields.screenX, screenY = fields.screenY, dataTransfer = transfer, type = fields.type
    )

    /** Event names with a zero-argument handler, a typed handler, or both, lower-cased. */
    fun eventNames(simple: Set<String>, typed: Set<String>): Set<String> =
        (simple + typed).map { it.lowercase() }.toCollection(LinkedHashSet())

    fun <T> lookup(handlers: Map<String, T>, eventName: String): T? =
        handlers[eventName] ?: handlers.entries.firstOrNull { it.key.equals(eventName, ignoreCase = true) }?.value
}
