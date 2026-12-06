package codes.yousef.summon.ledgerly

import codes.yousef.summon.effects.monotonicTimeMillis
import codes.yousef.summon.adaptive.behavior.AdaptiveContext
import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.behavior.BrowserAdaptivePersistence
import codes.yousef.summon.adaptive.compiler.CompilerChain
import codes.yousef.summon.adaptive.compiler.RemoteMacroCompiler
import codes.yousef.summon.adaptive.compiler.defaultMacroCompilers
import codes.yousef.summon.adaptive.engine.AdaptiveEngine
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.ui.AdaptiveCommandBar
import codes.yousef.summon.adaptive.ui.AdaptiveEnvironment
import codes.yousef.summon.adaptive.ui.AdaptiveItem
import codes.yousef.summon.adaptive.ui.AdaptiveProvider
import codes.yousef.summon.adaptive.ui.AdaptiveSlot
import codes.yousef.summon.adaptive.ui.RoutineSuggestion
import codes.yousef.summon.adaptive.ui.rememberCommandBarState
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.query.QueryClient
import codes.yousef.summon.query.QueryClientProvider
import codes.yousef.summon.query.QueryKey
import codes.yousef.summon.query.rememberQuery
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.height
import codes.yousef.summon.modifier.margin
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.launch

private const val SLOT = "invoice-toolbar"

/** Invoices with the Summon Adaptive toolbar, routines, and command bar (video 1). */
class InvoicesScreen(private val engineLabel: String) {
    private val filter = mutableStateOf("All")
    private val sort = mutableStateOf("Due date")
    private val latency = mutableStateOf<Double?>(null)
    private val overflowOpen = mutableStateOf(false)
    private val queries = QueryClient()

    private val registry = invoiceActions { invocation ->
        when (invocation.actionId) {
            "filter.overdue" -> filter.value = "Overdue"
            "sort.highest" -> sort.value = "Highest amount"
            "export.csv" -> Toasts.show("Exported invoices to CSV", "ledgerly-invoices.csv · 6 rows", icon = "download")
            "remind.overdue" -> {
                val min = invocation.double("minAmount") ?: 0.0
                Toasts.show("Reminders sent", "Overdue invoices over ${money(min)} · 3 customers", icon = "send")
            }
            "bulk.archive" -> Toasts.show("Archived paid invoices", icon = "archive")
            "bulk.print" -> Toasts.show("Sent to printer", icon = "printer", kind = "info")
            "bulk.duplicate" -> Toasts.show("Invoice duplicated as draft", icon = "copy", kind = "info")
            "bulk.mark-sent" -> Toasts.show("Marked as sent", icon = "check")
        }
    }

    private val engine = AdaptiveEngine(registry, AdaptiveScope("acme-corp", "dana"), BrowserAdaptivePersistence())
    private val environment = AdaptiveEnvironment(
        engine = engine,
        permissions = AdaptivePermissions(setOf("invoices.export", "invoices.remind")),
        compiler = CompilerChain(
            registry, engine.validator,
            defaultMacroCompilers(RemoteMacroCompiler(Api.network, "/api/adaptive/compile")),
            onFeatureRequest = { }
        ),
        scope = AppScope
    )

    init {
        // Restore this user's behavior, pins and saved macros from browser storage.
        AppScope.launch { engine.restore() }
    }

    private fun context() = AdaptiveContext("/invoices", mapOf("filter" to filter.value))

    private fun run(item: AdaptiveItem) {
        val started = monotonicTimeMillis()
        overflowOpen.value = false
        AppScope.launch {
            engine.execute(item.id, SLOT, context(), environment.permissions)
            latency.value = monotonicTimeMillis() - started
        }
    }

    @Composable
    fun Content() {
        QueryClientProvider(queries) {
            AdaptiveProvider(environment) {
                AppShell("invoices", topRight = { Hud() }) {
                    PageHead("Workspace / Invoices", "Invoices", "All invoices for Acme Corp · FY2026") {
                        Btn("btn", onClick = {}) { Icon("download", "sm"); T("Import") }
                        Btn("btn primary", onClick = { Nav.go("/app/invoices/new") }) { Icon("plus", "sm"); T("New invoice") }
                    }
                    InvoiceTable()
                }
                RoutineSuggestion()
            }
        }
    }

    @Composable
    private fun Hud() {
        val calls = NetworkLog.compilerCalls.value
        Div("hud", modifier = attr("data-hud", "true")) {
            Div("hud-seg") { Tag("i", "hud-live"); T("Engine: "); T(engineLabel, "hud-value") }
            Tag("i", "hud-sep")
            Div("hud-seg") { T("LLM calls: "); T(calls.toString(), if (calls == 0) "hud-zero" else "hud-value") }
            Tag("i", "hud-sep")
            Div("hud-seg") { T("Latency: "); T(latency.value?.let { formatMs(it) } ?: "—", "hud-value") }
        }
    }

    @Composable
    private fun InvoiceTable() {
        val state = rememberQuery(QueryKey("invoices")) { Api.invoices() }.value
        val all = state.data.orEmpty()
        val overdue = all.filter { it.status == "Overdue" }
        Div("grid kpis") {
            Kpi("Outstanding", money(all.filter { it.status != "Paid" }.sumOf { it.amount }), "invoice", "violet", "+4.2%", true, "vs last month")
            Kpi("Overdue", money(overdue.sumOf { it.amount }), "alert", "red", "${overdue.size} invoices", false, "need attention")
            Kpi("Collected · 30d", "$212,480", "check-circle", "green", "+12.8%", true, "vs prior 30d")
            Kpi("Avg. days to pay", "31 days", "clock", "blue", "-3d", true, "improving")
        }
        Div("card table-card") {
            Div("toolbar") {
                AdaptiveSlot(SLOT, toolbarActions, context(), maxVisible = 4) { visible, overflow ->
                    visible.forEach { ToolButton(it) }
                    if (overflow.isNotEmpty()) Overflow(overflow)
                }
                CommandButton()
                Div("grow")
                Div("view-chips") {
                    if (filter.value != "All") Pill("", "accent", dot = false, onClick = { filter.value = "All" }) { Icon("filter", "sm"); T("Overdue"); Icon("x", "sm") }
                    if (sort.value != "Due date") Pill("", "accent", dot = false, onClick = { sort.value = "Due date" }) { Icon("sort", "sm"); T("Highest first"); Icon("x", "sm") }
                    T("${rows(all).size} of ${all.size} invoices")
                }
            }
            when {
                state.isLoading -> Div("card-body") { repeat(6) { Div("skel", modifier = Modifier().height(40).margin("8px 0")) } }
                state.isError -> Div("card-body") { T("Invoices are unavailable right now.") }
                else -> Table(rows(all))
            }
        }
    }

    private fun rows(all: List<Invoice>): List<Invoice> {
        var rows = all
        if (filter.value == "Overdue") rows = rows.filter { it.status == "Overdue" }
        rows = if (sort.value == "Highest amount") rows.sortedByDescending { it.amount } else rows
        return rows
    }

    @Composable
    private fun ToolButton(item: AdaptiveItem) {
        val cls = when {
            item.isMacro -> "tool macro"
            item.isPinned -> "tool pinned"
            else -> "tool"
        }
        Div(cls, modifier = attr("data-tool", item.id)) {
            Btn("tool-main", onClick = { run(item) }) {
                Icon(if (item.isMacro) "zap" else actionIcon(item.id), "sm")
                T(item.label)
            }
            Btn("tool-pin", modifier = attr("aria-label", (if (item.isPinned) "Unpin " else "Pin ") + item.label), onClick = item.onTogglePin) {
                Icon("pin", "sm")
            }
        }
    }

    @Composable
    private fun Overflow(items: List<AdaptiveItem>) {
        Div("overflow") {
            Btn("btn", modifier = attr("data-overflow", "true"), onClick = { overflowOpen.value = !overflowOpen.value }) {
                Icon("more", "sm"); T("More"); Icon("chevron", "sm")
            }
            if (overflowOpen.value) {
                Div("overflow-menu") {
                    items.forEach { item ->
                        Div("menu-item", modifier = attr("data-menu-item", item.id), onClick = { run(item) }) {
                            Icon(if (item.isMacro) "zap" else actionIcon(item.id), "sm")
                            T(item.label)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun CommandButton() {
        val palette = rememberCommandBarState()
        Btn("add-action", onClick = { palette.open() }) { Icon("sparkles", "sm"); T("Custom action") }
        Div("cmd-host") {
            AdaptiveCommandBar(SLOT, palette, placeholder = "Describe a button or workflow…")
        }
    }

    @Composable
    private fun Table(rows: List<Invoice>) {
        Tag("table", "tbl") {
            Tag("thead") {
                Tag("tr") {
                    listOf("Invoice", "Customer", "Issued", "Due", "Status").forEach { Tag("th") { T(it) } }
                    Tag("th", "right") { T("Amount") }
                }
            }
            Tag("tbody") {
                rows.forEach { invoice ->
                    Tag("tr") {
                        Tag("td") { T(invoice.id, "mono") }
                        Tag("td") {
                            Div("who") {
                                Avatar(invoice.customer)
                                Div("who-text") { T(invoice.customer, "who-name"); T(invoice.contact, "who-sub") }
                            }
                        }
                        Tag("td") { T(invoice.issued) }
                        Tag("td") {
                            Div("who-text") {
                                T(invoice.due)
                                if (invoice.daysOverdue > 0) T("${invoice.daysOverdue} days late", "who-sub")
                            }
                        }
                        Tag("td") { Pill(invoice.status, statusClass(invoice.status)) }
                        Tag("td", "right amount") { T(money(invoice.amount, cents = true)) }
                    }
                }
            }
        }
    }
}
