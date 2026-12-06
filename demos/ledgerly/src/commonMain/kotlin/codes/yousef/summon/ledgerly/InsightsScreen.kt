package codes.yousef.summon.ledgerly

import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.alignItems
import codes.yousef.summon.modifier.gridTemplateColumns
import codes.yousef.summon.modifier.height
import codes.yousef.summon.modifier.margin
import codes.yousef.summon.modifier.marginTop
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.query.QueryClient
import codes.yousef.summon.query.QueryClientProvider
import codes.yousef.summon.query.QueryKey
import codes.yousef.summon.query.QueryOptions
import codes.yousef.summon.query.rememberMutation
import codes.yousef.summon.query.rememberQuery
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer

private val METRICS = QueryKey("metrics")
private val REVENUE = QueryKey("revenue")
private val CUSTOMERS = QueryKey("customers")

/** Customers & revenue on the query cache, with a network inspector built on an interceptor (video 3). */
class InsightsScreen {
    private val client = QueryClient(defaultOptions = QueryOptions(staleTimeMillis = 60_000))
    private val tab = mutableStateOf("overview")
    private val cacheNote = mutableStateOf<String?>(null)
    private val paying = mutableStateOf<String?>(null)

    private fun switchTo(target: String) {
        if (tab.value == target) return
        val before = NetworkLog.entries.value.firstOrNull()?.seq
        tab.value = target
        cacheNote.value = null
        AppScope.launch {
            delay(700)
            if (NetworkLog.entries.value.firstOrNull()?.seq == before) {
                cacheNote.value = "Rendered from cache — 0 requests"
            }
        }
    }

    @Composable
    fun Content() {
        QueryClientProvider(client) {
            AppShell("insights") {
                PageHead("Workspace / Customers", "Customers", "Balances, payments and revenue across your accounts.") {
                    Div("tabs") {
                        Div(if (tab.value == "overview") "tab on" else "tab", modifier = attr("data-tab", "overview"), onClick = { switchTo("overview") }) { T("Overview") }
                        Div(if (tab.value == "customers") "tab on" else "tab", modifier = attr("data-tab", "customers"), onClick = { switchTo("customers") }) { T("Accounts") }
                    }
                }
                Div("grid", modifier = Modifier().gridTemplateColumns("1fr 400px").alignItems("start")) {
                    Div {
                        if (tab.value == "overview") Overview() else Accounts()
                    }
                    Inspector()
                }
            }
        }
    }

    @Composable
    private fun Overview() {
        val metrics = rememberQuery(METRICS) { Api.get("/api/metrics", Metrics.serializer()) }.value
        val customers = rememberQuery(CUSTOMERS) { Api.get("/api/customers", ListSerializer(Customer.serializer())) }.value
        Div("grid kpis", modifier = Modifier().gridTemplateColumns("repeat(2, 1fr)")) {
            val m = metrics.data
            if (m == null) repeat(4) { KpiSkeleton() } else {
                Kpi("Outstanding", money(m.outstanding), "invoice", "violet", "+4.2%", true, "across all accounts")
                Kpi("Overdue", money(m.overdue), "alert", "red", "needs follow-up", false, "")
                Kpi("Collected · 30d", money(m.collected30d), "check-circle", "green", "+12.8%", true, "vs prior 30d")
                Kpi("Active customers", customers.data?.size?.toString() ?: "…", "users", "blue", null, true, "same query as the list below")
            }
        }
        RevenueCard()
        Div("card", modifier = Modifier().marginTop("16px")) {
            Div("card-head") { Div("grow") { Div("card-title") { T("Largest balances") }; Div("card-sub") { T("Shares the customers query with the KPI above") } } }
            Div("card-body") {
                val rows = customers.data
                if (rows == null) repeat(4) { Div("skel", modifier = Modifier().height("36px").margin("8px 0")) }
                else rows.sortedByDescending { it.outstanding }.take(4).forEach { c ->
                    Div("list-row") {
                        Avatar(c.name)
                        Div("grow who-text") { T(c.name, "who-name"); T(c.contact, "who-sub") }
                        T(money(c.outstanding, cents = true), "amount num")
                    }
                }
            }
        }
    }

    @Composable
    private fun RevenueCard() {
        val revenue = rememberQuery(REVENUE) { Api.get("/api/revenue", ListSerializer(Point.serializer())) }.value
        Div("card") {
            Div("card-head") { Div("grow") { Div("card-title") { T("Revenue") }; Div("card-sub") { T("Invoiced per month") } } }
            Div("card-body") {
                val points = revenue.data
                if (points == null) Div("skel", modifier = Modifier().height("190px")) else {
                    val max = points.maxOf { it.amount }
                    Div("bars") {
                        points.forEachIndexed { i, p ->
                            Div("bar-col") {
                                T(compactMoney(p.amount), "bar-val")
                                Div(if (i == points.lastIndex) "bar" else "bar alt", modifier = Modifier().height("${(p.amount / max * 100).toInt()}%"))
                                T(p.label, "bar-lbl")
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Accounts() {
        val customers = rememberQuery(CUSTOMERS) { Api.get("/api/customers", ListSerializer(Customer.serializer())) }.value
        val pay = rememberMutation<Customer, PaymentResult>(
            invalidates = { _, _ -> listOf(CUSTOMERS, METRICS) },
            onSuccess = { c, r -> Toasts.show("Payment of ${money(r.amount, cents = true)} recorded", "${c.name} · balance now ${money(r.remaining, cents = true)}") }
        ) { c -> Api.post("/api/customers/${c.id}/payments", "{}", PaymentResult.serializer()) }
        val pending = if (pay.state.value.isPending) paying.value else null
        Div("card table-card") {
            Tag("table", "tbl") {
                Tag("thead") { Tag("tr") {
                    Tag("th") { T("Customer") }; Tag("th") { T("Invoices") }
                    Tag("th", "right") { T("Paid YTD") }; Tag("th", "right") { T("Balance") }; Tag("th", "right") { T("") }
                } }
                Tag("tbody") {
                    customers.data.orEmpty().forEach { c ->
                        Tag("tr", modifier = attr("data-customer", c.id)) {
                            Tag("td") { Div("who") { Avatar(c.name); Div("who-text") { T(c.name, "who-name"); T(c.contact, "who-sub") } } }
                            Tag("td") { T("${c.invoices} open") }
                            Tag("td", "right num") { T(money(c.paidYtd)) }
                            Tag("td", "right amount") { T(money(c.outstanding, cents = true)) }
                            Tag("td", "right") {
                                if (c.outstanding <= 0.0) Pill("Settled", "paid")
                                else Btn(if (pending == c.id) "btn sm busy" else "btn sm", modifier = attr("data-pay", c.id), onClick = { paying.value = c.id; pay.mutate(c) }) {
                                    if (pending == c.id) { Spinner(); T("Recording…") } else T("Record payment")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Inspector() {
        val entries = NetworkLog.entries.value
        Div("inspector", modifier = attr("data-inspector", "true")) {
            Div("insp-head") {
                Icon("zap", "sm"); T("Network"); Div("grow")
                T("${entries.size} request${if (entries.size == 1) "" else "s"}", "insp-count")
            }
            cacheNote.value?.let { Div("cache-note") { Icon("check-circle", "sm"); T(it) } }
            if (entries.isEmpty()) Div("insp-empty") { T("Waiting for requests…") }
            entries.forEach { e ->
                Div("insp-row") {
                    T(e.method, if (e.method == "POST") "insp-method post" else "insp-method")
                    T(e.url)
                    T(e.status.toString(), if (e.status < 400) "insp-ok" else "insp-bad")
                    T("${e.millis} ms", "insp-ms")
                    e.workspace?.let { T("X-Workspace: $it  ← interceptor", "insp-hdr") }
                }
            }
        }
    }
}
