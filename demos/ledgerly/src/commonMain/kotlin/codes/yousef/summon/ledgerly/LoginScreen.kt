package codes.yousef.summon.ledgerly

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.passkeys.HttpPasskeyServerApi
import codes.yousef.summon.passkeys.PasskeyFlows
import codes.yousef.summon.passkeys.PasskeyOutcome
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.gridTemplateColumns
import codes.yousef.summon.modifier.height
import codes.yousef.summon.modifier.margin
import codes.yousef.summon.modifier.marginBottom
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Passkey sign-in; the server's SSR middleware redirects here from /app/... (video 2). */
class LoginScreen(private val redirectedFrom: String?) {
    private val flows = PasskeyFlows(HttpPasskeyServerApi(Api.network, "/api/passkeys"))
    private val busy = mutableStateOf<String?>(null)
    private val notice = mutableStateOf<Pair<String, String>?>(null)
    private val next = redirectedFrom ?: "/app/dashboard"

    private fun run(kind: String, block: suspend () -> PasskeyOutcome) {
        if (busy.value != null) return
        busy.value = kind
        notice.value = null
        AppScope.launch {
            val outcome = block()
            busy.value = null
            notice.value = when (outcome) {
                is PasskeyOutcome.Registered -> "ok" to "Passkey saved for ${outcome.username}. You can sign in with it now."
                is PasskeyOutcome.SignedIn -> "ok" to "Welcome back — signed in as ${outcome.username}"
                PasskeyOutcome.Cancelled -> "err" to "No passkey was selected."
                PasskeyOutcome.Unsupported -> "err" to "This browser doesn't support passkeys."
                is PasskeyOutcome.Failed -> "err" to outcome.message
            }
            if (outcome is PasskeyOutcome.SignedIn) {
                delay(1100)
                Session.load()
                Nav.go(next)
            }
        }
    }

    @Composable
    fun Content() {
        Div("login") {
            Div("login-art") {
                Div("brand") { Div("logo") { T("L") }; T("Ledgerly", "brand-name") }
                Div("art-card") {
                    Div("art-row") { T("Northwind Traders"); T("$12,480.00") }
                    Div("art-row") { T("Kestrel Robotics"); T("$8,950.00") }
                    Div("art-row") { T("Harbor & Pine"); T("$4,320.00") }
                    Div("art-row") { T("Lumen Health"); T("$21,600.00") }
                }
                Div("art-quote") {
                    Div("art-q") { T("We closed the month four days faster after moving receivables to Ledgerly.") }
                    Div("art-by") { Avatar("Maya Okafor", "lg"); Div("user-text") { T("Maya Okafor", "user-name"); T("Controller, Brightline Logistics") } }
                }
            }
            Div("login-panel") {
                Div("login-box") {
                    Div("passkey-hero") { Icon("fingerprint") }
                    Tag("h1") { T("Sign in to Ledgerly") }
                    Div("sub", modifier = Modifier().marginBottom(26)) { T("Use the passkey on this device. There's no password to type, leak, or phish.") }
                    if (redirectedFrom != null) {
                        Div("notice info", modifier = Modifier().margin("0 0 18px")) {
                            Icon("shield")
                            T("Sign in to continue to $next")
                        }
                    }
                    Btn("btn primary lg block", modifier = attr("data-passkey", "signin"), onClick = { run("signin") { flows.signIn() } }) {
                        if (busy.value == "signin") Spinner() else Icon("fingerprint")
                        T(if (busy.value == "signin") "Waiting for your passkey…" else "Sign in with a passkey")
                    }
                    Div("divider") { Tag("i", "divider-line"); T("New to the Acme workspace?"); Tag("i", "divider-line") }
                    Btn("btn lg block", modifier = attr("data-passkey", "register"), onClick = { run("register") { flows.register() } }) {
                        if (busy.value == "register") Spinner() else Icon("key")
                        T(if (busy.value == "register") "Creating passkey…" else "Create a passkey for dana@acme.example")
                    }
                    notice.value?.let { (kind, text) ->
                        Div("notice $kind") { Icon(if (kind == "ok") "check-circle" else "alert"); T(text) }
                    }
                    Div("fine") { Icon("shield", "sm"); T("Passkeys are bound to ledgerly and never leave your device.") }
                }
            }
        }
    }
}

/** Landing page after sign-in; the greeting comes from the SSR middleware's request attribute. */
class DashboardScreen {

    @Composable
    fun Content() {
        AppShell("dashboard", topRight = {
            Pill("Signed in with passkey", "paid")
        }) {
            PageHead("Workspace / Dashboard", "Good afternoon, ${Session.name.substringBefore(' ')}", "Here's where Acme Corp's receivables stand today.") {
                Btn("btn", onClick = { Nav.go("/app/reports") }) { Icon("chart", "sm"); T("Reports") }
                Btn("btn primary", onClick = { Nav.go("/app/invoices/new") }) { Icon("plus", "sm"); T("New invoice") }
            }
            Div("grid kpis") {
                Kpi("Outstanding", "$184,920", "invoice", "violet", "+4.2%", true, "vs last month")
                Kpi("Overdue", "$38,410", "alert", "red", "6 invoices", false, "need attention")
                Kpi("Collected · 30d", "$212,480", "check-circle", "green", "+12.8%", true, "vs prior 30d")
                Kpi("Avg. days to pay", "31 days", "clock", "blue", "-3d", true, "improving")
            }
            Div("grid", modifier = Modifier().gridTemplateColumns("1.5fr 1fr")) {
                Div("card") {
                    Div("card-head") { Div("grow") { Div("card-title") { T("Cash collected") }; Div("card-sub") { T("Last 6 months") } } }
                    Div("card-body") {
                        Div("bars") {
                            listOf("Jul" to 62, "Aug" to 71, "Sep" to 58, "Oct" to 84, "Nov" to 77, "Dec" to 96).forEachIndexed { i, (m, v) ->
                                Div("bar-col") {
                                    T("$${v * 2}k", "bar-val")
                                    Div(if (i == 5) "bar" else "bar alt", modifier = Modifier().height("${v}%"))
                                    T(m, "bar-lbl")
                                }
                            }
                        }
                    }
                }
                Div("card") {
                    Div("card-head") { Div("grow") { Div("card-title") { T("Security") }; Div("card-sub") { T("Your account") } } }
                    Div("card-body") {
                        Div("list-row") { Div("kpi-ico green") { Icon("fingerprint", "sm") }; Div("grow") { T("Passkey on this device") }; Pill("Active", "paid") }
                        Div("list-row") { Div("kpi-ico violet") { Icon("shield", "sm") }; Div("grow") { T("Session") }; Pill("Server-verified", "accent", dot = false) }
                        Div("list-row") { Div("kpi-ico blue") { Icon("key", "sm") }; Div("grow") { T("Password") }; Pill("None — not needed", "draft", dot = false) }
                    }
                }
            }
        }
    }
}
