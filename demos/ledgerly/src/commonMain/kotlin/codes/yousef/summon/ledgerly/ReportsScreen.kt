package codes.yousef.summon.ledgerly

import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.background
import codes.yousef.summon.modifier.borderRadius
import codes.yousef.summon.modifier.display
import codes.yousef.summon.modifier.flex
import codes.yousef.summon.modifier.flexDirection
import codes.yousef.summon.modifier.fontSize
import codes.yousef.summon.modifier.height
import codes.yousef.summon.modifier.marginTop
import codes.yousef.summon.modifier.maxWidth
import codes.yousef.summon.modifier.width
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.feedback.ErrorBoundary
import codes.yousef.summon.components.feedback.Suspense
import codes.yousef.summon.components.feedback.SuspenseResource
import kotlinx.serialization.builtins.ListSerializer

/** Reports: each widget suspends on its own data; the forecast sits in an error boundary (video 5). */
class ReportsScreen {
    private val aging = SuspenseResource.load(AppScope) { Api.get("/api/reports/aging", ListSerializer(AgingBucket.serializer())) }
    private val forecast = SuspenseResource.load(AppScope) {
        try {
            Api.get("/api/reports/forecast", ListSerializer(Point.serializer()))
        } catch (e: codes.yousef.summon.effects.HttpError.ServerError) {
            throw IllegalStateException("The forecasting service didn't respond (HTTP ${e.status}).")
        }
    }
    private val debtors = SuspenseResource.load(AppScope) { Api.get("/api/reports/debtors", ListSerializer(Debtor.serializer())) }
    private val dso = SuspenseResource.load(AppScope) { Api.get("/api/reports/dso", ListSerializer(Point.serializer())) }

    private fun refreshAll() {
        aging.refresh(); forecast.refresh(); debtors.refresh(); dso.refresh()
    }

    @Composable
    fun Content() {
        AppShell("reports") {
            PageHead("Workspace / Reports", "Reports", "Receivables health for Acme Corp, updated live.") {
                Btn("btn", modifier = attr("data-refresh", "true"), onClick = { refreshAll() }) { Icon("refresh", "sm"); T("Refresh data") }
                Btn("btn primary", onClick = {}) { Icon("download", "sm"); T("Export PDF") }
            }
            Div("grid widgets") {
                Widget("Accounts receivable aging", "Open balance by days past due") {
                    Suspense(fallback = { BarsSkeleton() }) { AgingBody(aging.read()) }
                }
                Widget("Cash-flow forecast", "Expected collections, next 6 weeks") {
                    ErrorBoundary(fallback = { error, reset ->
                        Div("error-card", modifier = attr("data-widget-error", "forecast")) {
                            Div("error-ico") { Icon("alert", "lg") }
                            Div("error-title") { T("Forecast couldn't load") }
                            Div("error-sub") { T(error.message ?: "Something went wrong.") }
                            Div("sub", modifier = Modifier().fontSize("12.5px")) { T("The rest of the page keeps working.") }
                            Btn("btn", modifier = attr("data-retry", "forecast").let { it }, onClick = { forecast.refresh(); reset() }) { Icon("refresh", "sm"); T("Try again") }
                        }
                    }) {
                        Suspense(fallback = { BarsSkeleton() }) { ForecastBody(forecast.read()) }
                    }
                }
                Widget("Largest overdue balances", "Customers to call first") {
                    Suspense(fallback = { ListSkeleton() }) { DebtorsBody(debtors.read()) }
                }
                Widget("Days sales outstanding", "Average days to collect, by month") {
                    Suspense(fallback = { BarsSkeleton() }) { DsoBody(dso.read()) }
                }
            }
        }
    }

    @Composable
    private fun Widget(title: String, sub: String, body: @Composable () -> Unit) {
        Div("card widget") {
            Div("card-head") { Div("grow") { Div("card-title") { T(title) }; Div("card-sub") { T(sub) } } }
            Div("card-body", modifier = Modifier().flex("1").display("flex").flexDirection("column")) { body() }
        }
    }

    @Composable
    private fun BarsSkeleton() {
        Div("bars", modifier = attr("data-skeleton", "true")) {
            listOf(55, 80, 40, 92, 66, 74).forEach { h -> Div("bar-col") { Div("skel", modifier = Modifier().width("100%").maxWidth("46px").height("$h%")); Div("skel", modifier = Modifier().width("28px").height("10px")) } }
        }
    }

    @Composable
    private fun ListSkeleton() {
        Div(modifier = attr("data-skeleton", "true")) {
            repeat(4) {
                Div("list-row") {
                    Div("skel", modifier = Modifier().width("32px").height("32px").borderRadius("50%"))
                    Div("grow") { Div("skel", modifier = Modifier().height("12px").width("60%")); Div("skel", modifier = Modifier().height("10px").width("35%").marginTop("8px")) }
                    Div("skel", modifier = Modifier().height("14px").width("70px"))
                }
            }
        }
    }

    @Composable
    private fun AgingBody(buckets: List<AgingBucket>) {
        val max = buckets.maxOf { it.amount }
        val tones = listOf("#10b981", "#f59e0b", "#f97316", "#e11d48")
        Div("fade-up") {
            buckets.forEachIndexed { i, b ->
                Div("aging-row") {
                    Div("who-text") { T(b.label, "who-name"); T("${b.count} invoices", "who-sub") }
                    Div("track") { Tag("i", "track-fill", modifier = Modifier().width("${(b.amount / max * 100).toInt()}%").background(tones[i % 4])) }
                    T(compactMoney(b.amount), "amount num right")
                }
            }
        }
    }

    @Composable
    private fun ForecastBody(points: List<Point>) {
        val max = points.maxOf { it.amount }
        Div("bars") {
            points.forEachIndexed { i, p ->
                Div("bar-col") {
                    T(compactMoney(p.amount), "bar-val")
                    Div("bar", modifier = Modifier().height("${(p.amount / max * 100).toInt()}%"))
                    T(p.label, "bar-lbl")
                }
            }
        }
    }

    @Composable
    private fun DebtorsBody(rows: List<Debtor>) {
        Div {
            rows.forEach { d ->
                Div("list-row fade-up") {
                    Avatar(d.customer)
                    Div("grow who-text") { T(d.customer, "who-name"); T("${d.days} days overdue", "who-sub") }
                    T(money(d.amount, cents = true), "amount num")
                }
            }
        }
    }

    @Composable
    private fun DsoBody(points: List<Point>) {
        val max = points.maxOf { it.amount }
        Div("bars") {
            points.forEachIndexed { i, p ->
                Div("bar-col") {
                    T("${p.amount.toInt()}d", "bar-val")
                    Div(if (p.amount > 40) "bar warn" else "bar alt", modifier = Modifier().height("${(p.amount / max * 100).toInt()}%"))
                    T(p.label, "bar-lbl")
                }
            }
        }
    }
}
