package codes.yousef.summon.ledgerly

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.height
import codes.yousef.summon.modifier.marginTop
import codes.yousef.summon.modifier.width
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** App-wide coroutine scope for the browser showcase. */
val AppScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

data class Toast(val id: Int, val title: String, val sub: String?, val kind: String, val icon: String)

/** Transient notifications in the bottom-right corner. */
object Toasts {
    val items = mutableStateOf(listOf<Toast>())
    private var next = 0
    fun show(title: String, sub: String? = null, kind: String = "ok", icon: String = "check-circle", millis: Long = 3200) {
        val toast = Toast(next++, title, sub, kind, icon)
        items.value = items.value + toast
        AppScope.launch {
            delay(millis)
            items.value = items.value.filterNot { it.id == toast.id }
        }
    }

    @Composable
    fun Host() {
        Div("toasts") {
            items.value.forEach { toast ->
                Div("toast ${toast.kind}") {
                    Div("t-ico") { Icon(toast.icon) }
                    Div("toast-text") {
                        T(toast.title)
                        toast.sub?.let { T(it, "toast-sub") }
                    }
                }
            }
        }
    }
}

/** The signed-in member, resolved by the server from the session cookie. */
object Session {
    val member = mutableStateOf<Member?>(null)
    val name: String get() = member.value?.name ?: "Dana Whitaker"
    val email: String get() = member.value?.email ?: "dana@acme.example"
    fun load() {
        AppScope.launch { member.value = runCatching { Api.get("/api/me", Member.serializer()) }.getOrNull() }
    }
}

private data class NavEntry(val id: String, val label: String, val icon: String, val href: String, val count: Int? = null)

private val nav = listOf(
    NavEntry("dashboard", "Dashboard", "dashboard", "/app/dashboard"),
    NavEntry("invoices", "Invoices", "invoice", "/app/invoices", 6),
    NavEntry("insights", "Customers", "users", "/app/insights"),
    NavEntry("reports", "Reports", "chart", "/app/reports"),
    NavEntry("collections", "Collections", "inbox", "/app/collections"),
)

/** Sidebar + top bar frame shared by every app screen. */
@Composable
fun AppShell(active: String, topRight: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Div("app") {
        Tag("aside", "sidebar") {
            Div("brand") {
                Div("logo") { T("L") }
                T("Ledgerly", "brand-name")
            }
            Div("workspace") {
                Div("ws-mark") { T("AC") }
                Div("ws-text") {
                    T("Acme Corp", "ws-name")
                    T("Business plan", "ws-plan")
                }
                Icon("chevron", "sm")
            }
            T("Workspace", "nav-label")
            nav.forEach { item ->
                Div(if (item.id == active) "nav-item active" else "nav-item", onClick = { if (item.id != active) Nav.go(item.href) }) {
                    Icon(item.icon)
                    T(item.label)
                    item.count?.let { T(it.toString(), "count") }
                }
            }
            T("Account", "nav-label")
            Div("nav-item") { Icon("settings"); T("Settings") }
            Div("sidebar-foot") {
                Avatar(Session.name)
                Div("user-text") {
                    T(Session.name, "user-name")
                    T(Session.email, "user-mail")
                }
            }
        }
        Div("main") {
            Tag("header", "topbar") {
                Div("search") {
                    Icon("search", "sm")
                    T("Search invoices, customers…", "search-text")
                    T("⌘K", "kbd")
                }
                Div("spacer")
                topRight()
                Div("icon-btn") { Icon("bell"); Tag("i", "dot") }
            }
            Tag("main", "content") { content() }
        }
    }
    Toasts.Host()
}

@Composable
fun PageHead(crumb: String, title: String, sub: String, actions: @Composable () -> Unit = {}) {
    Div("page-head") {
        Div("grow") {
            Div("crumb") { T(crumb) }
            Tag("h1") { T(title) }
            Div("sub") { T(sub) }
        }
        actions()
    }
}

@Composable
fun Kpi(label: String, value: String, icon: String, tone: String, delta: String? = null, up: Boolean = true, foot: String = "") {
    Div("card kpi") {
        Div("kpi-label") {
            Div("kpi-ico $tone") { Icon(icon, "sm") }
            T(label)
        }
        Div("kpi-value") { T(value) }
        Div("kpi-foot") {
            delta?.let { T(it, if (up) "delta up" else "delta down") }
            T(foot)
        }
    }
}

@Composable
fun KpiSkeleton() {
    Div("card kpi") {
        Div("skel", modifier = Modifier().height(14).width("55%"))
        Div("skel", modifier = Modifier().height(28).width("70%").marginTop(12))
        Div("skel", modifier = Modifier().height(12).width("40%").marginTop(12))
    }
}
