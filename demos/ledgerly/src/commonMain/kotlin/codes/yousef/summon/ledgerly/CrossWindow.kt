package codes.yousef.summon.ledgerly

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.desktop.communication.DragCoordinator
import codes.yousef.summon.desktop.communication.DragData
import codes.yousef.summon.desktop.communication.DragEventListener
import codes.yousef.summon.desktop.communication.createTypedBroadcastChannel
import codes.yousef.summon.desktop.storage.createSyncedStringStorage
import codes.yousef.summon.desktop.window.WindowManager
import codes.yousef.summon.desktop.window.WindowOptions
import codes.yousef.summon.events.DragEvent
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.draggable
import codes.yousef.summon.modifier.left
import codes.yousef.summon.modifier.onDragEnd
import codes.yousef.summon.modifier.onDragOver
import codes.yousef.summon.modifier.onDragStart
import codes.yousef.summon.modifier.onDrop
import codes.yousef.summon.modifier.top
import codes.yousef.summon.modifier.attribute
import codes.yousef.summon.modifier.event
import codes.yousef.summon.modifier.gap
import codes.yousef.summon.modifier.gridTemplateColumns
import codes.yousef.summon.modifier.maxWidth
import codes.yousef.summon.modifier.minHeight
import codes.yousef.summon.modifier.padding
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** Messages between the main window and the preview window. */
@Serializable
data class WindowMessage(val kind: String, val invoice: Invoice? = null, val ids: List<String> = emptyList())

private const val INVOICE_DRAG = "application/x-ledgerly-invoice"

/** Shared cross-window plumbing: a typed channel, the synced theme, and the drag coordinator. */
private class WindowLink {
    val channel = createTypedBroadcastChannel(
        "ledgerly-windows",
        serializer = { m: WindowMessage -> LedgerJson.encodeToString(WindowMessage.serializer(), m) },
        deserializer = { s: String -> LedgerJson.decodeFromString(WindowMessage.serializer(), s) }
    )
    private val theme = createSyncedStringStorage("ledgerly.theme", "light")
    val drags = DragCoordinator("ledgerly-drag")

    init {
        Theme.dark.value = theme.value == "dark"
        theme.addChangeListener { value -> Theme.dark.value = value == "dark" }
    }

    fun toggleTheme() {
        val next = if (Theme.dark.value) "light" else "dark"
        theme.value = next
        Theme.dark.value = next == "dark"
    }

    @Composable
    fun ThemeButton() {
        Div("icon-btn", modifier = attr("data-theme-toggle", "true"), onClick = { toggleTheme() }) {
            Icon(if (Theme.dark.value) "sun" else "moon")
        }
    }
}

/** Main window: overdue invoices you can preview in, or drag into, a second window (video 7). */
class CollectionsScreen {
    private val link = WindowLink()
    private val invoices = mutableStateOf(listOf<Invoice>())
    private val selected = mutableStateOf<String?>(null)
    private val dragging = mutableStateOf<String?>(null)
    private val ghost = mutableStateOf<Pair<Double, Double>?>(null)
    private val leaving = mutableStateOf(setOf<String>())
    private val accepted = mutableSetOf<String>()
    private val windowId = WindowManager.currentWindowId ?: "main"

    init {
        AppScope.launch { invoices.value = Api.invoices().filter { it.status == "Overdue" || it.status == "Due soon" } }
        link.channel.onMessage { message ->
            when (message.kind) {
                "ready" -> selected.value?.let { id -> invoices.value.firstOrNull { it.id == id }?.let(::select) }
                "reminded" -> Toasts.show("Reminders sent from the preview window", "${message.ids.size} customers notified", icon = "send")
            }
        }
        link.drags.addListener(object : DragEventListener {
            override fun onDragStart(data: DragData) {}
            override fun onDragMove(dragId: String, x: Double, y: Double) {}
            override fun onDragEnd(dragId: String, cancelled: Boolean) {}
            override fun onDropAccepted(dragId: String, targetWindow: String) {
                accepted += dragId
                dragging.value = null
                leaving.value = leaving.value + dragId
                AppScope.launch {
                    delay(450)
                    invoices.value = invoices.value.filterNot { it.id == dragId }
                    leaving.value = leaving.value - dragId
                }
                Toasts.show("$dragId moved to the reminder batch", "Dropped into the preview window", kind = "info", icon = "swap")
            }
        })
    }

    private fun select(invoice: Invoice) {
        selected.value = invoice.id
        link.channel.postMessage(WindowMessage("show", invoice))
    }

    private fun openPreview() {
        WindowManager.open("/preview", "ledgerly-preview", WindowOptions(width = 720, height = 900, title = "Invoice preview"))
    }

    private fun payload(invoice: Invoice) = LedgerJson.encodeToString(Invoice.serializer(), invoice)

    /** Native drag start: the payload rides in the DataTransfer, and DragCoordinator tells other windows. */
    private fun dragStarted(invoice: Invoice, event: DragEvent) {
        event.dataTransfer.setData(INVOICE_DRAG, payload(invoice))
        dragging.value = invoice.id
        link.drags.startDrag(DragData(invoice.id, INVOICE_DRAG, payload(invoice), windowId))
    }

    private fun dragEnded(invoice: Invoice) {
        if (invoice.id !in accepted) link.drags.endDrag(invoice.id, cancelled = true)
        if (dragging.value == invoice.id) dragging.value = null
        ghost.value = null
    }

    /** Keyboard-friendly alternative to dragging: pick up here, drop in any window. */
    private fun toggleMove(invoice: Invoice) {
        if (dragging.value == invoice.id) {
            link.drags.endDrag(invoice.id, cancelled = true)
            dragging.value = null
        } else {
            dragging.value?.let { link.drags.endDrag(it, cancelled = true) }
            dragging.value = invoice.id
            link.drags.startDrag(DragData(invoice.id, INVOICE_DRAG, payload(invoice), windowId))
        }
    }

    @Composable
    fun Content() {
        val root = Modifier().onDragOver { e: DragEvent -> if (dragging.value != null) ghost.value = e.clientX to e.clientY }
            .event("dragleave") { ghost.value = null }
        Div(modifier = root) {
            AppShell("collections", topRight = {
                link.ThemeButton()
                Btn("btn primary", modifier = attr("data-open-preview", "true"), onClick = { openPreview() }) { Icon("external", "sm"); T("Open preview window") }
            }) {
                PageHead("Workspace / Collections", "Collections", "Select an invoice to preview it. Drag one into another window to queue a reminder.")
                Div("grid", modifier = Modifier().gridTemplateColumns("1fr").gap("10px").maxWidth("760px")) {
                    invoices.value.forEach { invoice -> Card(invoice) }
                }
            }
            DragGhost(ghost.value, invoices.value.firstOrNull { it.id == dragging.value })
        }
    }

    @Composable
    private fun Card(invoice: Invoice) {
        val cls = buildString {
            append("drag-card")
            if (selected.value == invoice.id) append(" selected")
            if (dragging.value == invoice.id) append(" dragging")
            if (invoice.id in leaving.value) append(" leaving")
        }
        val drag = attr("data-card", invoice.id).draggable(true)
            .onDragStart { e: DragEvent -> dragStarted(invoice, e) }
            .onDragEnd { _: DragEvent -> dragEnded(invoice) }
        Div(cls, modifier = drag, onClick = { select(invoice) }) {
            Btn("icon-btn", modifier = Modifier().attribute("data-pick", invoice.id).attribute("aria-label", "Move ${invoice.id} to another window"), onClick = { toggleMove(invoice) }) {
                Icon(if (dragging.value == invoice.id) "hand" else "grip", "sm")
            }
            Avatar(invoice.customer)
            Div("card-text") { T(invoice.customer, "who-name"); T("${invoice.id} · due ${invoice.due}", "who-sub") }
            if (dragging.value == invoice.id) Pill("Drop it in another window", "accent", dot = false)
            else Pill(invoice.status, statusClass(invoice.status))
            T(money(invoice.amount, cents = true), "amount num")
        }
    }
}

/** A card that follows the cursor during a drag, drawn by whichever window the cursor is over. */
@Composable
private fun DragGhost(position: Pair<Double, Double>?, invoice: Invoice?) {
    if (position == null || invoice == null) return
    Div("drag-card drag-ghost", modifier = Modifier().left("${position.first}px").top("${position.second}px")) {
        Icon("grip", "sm"); Avatar(invoice.customer)
        Div("card-text") { T(invoice.customer, "who-name"); T(invoice.id, "who-sub") }
        T(money(invoice.amount, cents = true), "amount num")
    }
}

/** The pop-out window: follows the selection live, shares the theme, and accepts dropped invoices. */
class PreviewWindow {
    private val link = WindowLink()
    private val invoice = mutableStateOf<Invoice?>(null)
    private val incoming = mutableStateOf<Pair<String, Invoice>?>(null)
    private val hovering = mutableStateOf(false)
    private val ghost = mutableStateOf<Pair<Double, Double>?>(null)
    private val queue = mutableStateOf(listOf<Invoice>())
    private val sent = mutableStateOf(false)

    init {
        link.channel.onMessage { message -> if (message.kind == "show") invoice.value = message.invoice }
        link.channel.postMessage(WindowMessage("ready"))
        link.drags.addListener(object : DragEventListener {
            override fun onDragStart(data: DragData) {
                if (data.dataType == INVOICE_DRAG) incoming.value = data.dragId to LedgerJson.decodeFromString(Invoice.serializer(), data.payload)
            }
            override fun onDragMove(dragId: String, x: Double, y: Double) {}
            override fun onDragEnd(dragId: String, cancelled: Boolean) {
                if (incoming.value?.first == dragId) { incoming.value = null; ghost.value = null; hovering.value = false }
            }
            override fun onDropAccepted(dragId: String, targetWindow: String) {}
        })
    }

    /** Accepts the invoice announced by DragCoordinator, preferring the payload in the native DataTransfer. */
    private fun drop(transfer: String?) {
        val announced = incoming.value
        val dropped = transfer?.takeIf { it.isNotEmpty() }?.let { runCatching { LedgerJson.decodeFromString(Invoice.serializer(), it) }.getOrNull() }
            ?: announced?.second ?: return
        link.drags.acceptDrop(dropped.id)
        link.drags.endDrag(dropped.id)
        queue.value = queue.value + dropped
        incoming.value = null
        ghost.value = null
        hovering.value = false
        sent.value = false
    }

    private fun sendReminders() {
        val ids = queue.value.map { it.id }
        if (ids.isEmpty()) return
        link.channel.postMessage(WindowMessage("reminded", ids = ids))
        sent.value = true
    }

    @Composable
    fun Content() {
        val root = Modifier().onDragOver { e: DragEvent -> if (incoming.value != null) ghost.value = e.clientX to e.clientY }
            .event("dragleave") { ghost.value = null }
        Div("preview-shell", modifier = root) {
            Div("preview-bar") {
                Div("logo") { T("L") }
                Div("user-text") { T("Invoice preview", "user-name"); T("Ledgerly · second window", "user-mail") }
                Div("grow")
                Tag("span", "live-badge") { Tag("i", "live-dot"); T("Live with main window") }
                link.ThemeButton()
            }
            Div("preview-body") {
                val current = invoice.value
                if (current == null) {
                    Div("paper") { Div("dz-empty", modifier = Modifier().minHeight("300px")) { Icon("invoice"); T("Select an invoice in the main window") } }
                } else Paper(current)
                DropZone()
            }
            DragGhost(ghost.value, incoming.value?.second)
        }
        Toasts.Host()
    }

    @Composable
    private fun DropZone() {
        val armed = incoming.value != null
        val cls = when {
            armed && hovering.value -> "dropzone hot"
            armed -> "dropzone armed"
            else -> "dropzone"
        }
        val zone = attr("data-dropzone", "true")
            .onDragOver { _: DragEvent -> hovering.value = true }
            .onDrop { e: DragEvent -> drop(e.dataTransfer.getData(INVOICE_DRAG)) }
            .event("dragleave") { hovering.value = false }
            .event("pointerenter") { hovering.value = true }
            .event("pointerleave") { hovering.value = false }
        Div(cls, modifier = zone, onClick = { if (incoming.value != null) drop(null) }) {
            Div("card-head", modifier = Modifier().padding("0")) {
                Div("grow") { Div("card-title") { T("Reminder batch") }; Div("card-sub") { T("Drop invoices here from any Ledgerly window") } }
                if (queue.value.isNotEmpty()) {
                    Btn(if (sent.value) "btn sm" else "btn primary sm", modifier = attr("data-send", "true"), onClick = { sendReminders() }) {
                        Icon(if (sent.value) "check" else "send", "sm"); T(if (sent.value) "Sent" else "Send ${queue.value.size} reminder${if (queue.value.size == 1) "" else "s"}")
                    }
                }
            }
            incoming.value?.let { (_, inv) ->
                Div("queue-item") { Avatar(inv.customer); Div("queue-name") { T("Drop ${inv.customer} here") }; T(inv.id, "mono") }
            }
            if (queue.value.isEmpty() && incoming.value == null) Div("dz-empty") { Icon("inbox"); T("Nothing queued yet") }
            queue.value.forEach { q ->
                Div("queue-item") { Avatar(q.customer); Div("queue-name") { T(q.customer) }; T(q.id, "mono"); T(money(q.amount, cents = true), "amount num") }
            }
        }
    }

    @Composable
    private fun Paper(inv: Invoice) {
        Div("paper") {
            Div("paper-head") {
                Div("paper-brand") { Div("logo") { T("A") }; Div("user-text") { T("Acme Corp"); T("billing@acme.example", "who-sub") } }
                Div("paper-no") { Div("lbl") { T("Invoice") }; Div("val mono") { T(inv.id) } }
            }
            Div("paper-meta") {
                Div { Div("lbl") { T("Bill to") }; Div("val") { T(inv.customer) }; T(inv.contact, "who-sub") }
                Div { Div("lbl") { T("Due") }; Div("val") { T(inv.due) }; T(if (inv.daysOverdue > 0) "${inv.daysOverdue} days overdue" else inv.status, "who-sub") }
            }
            Div("line") { T("Platform subscription"); T(money(inv.amount * 0.7, cents = true), "num") }
            Div("line") { T("Implementation services"); T(money(inv.amount * 0.3, cents = true), "num") }
            Div("line total") { T("Total due"); T(money(inv.amount, cents = true), "num") }
        }
    }
}
