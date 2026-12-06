package codes.yousef.summon.ledgerly

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.foundation.DocumentAttributes
import codes.yousef.summon.mountComposableRoot
import codes.yousef.summon.routing.RouteParams
import codes.yousef.summon.routing.Router
import codes.yousef.summon.routing.RouterBuilder
import codes.yousef.summon.routing.RouterComponent
import codes.yousef.summon.routing.createRouter
import codes.yousef.summon.state.mutableStateOf
import codes.yousef.summon.runtime.remember

/** Client-side navigation through the Summon router. */
object Nav {
    var router: Router? = null
    fun go(path: String) { router?.navigate(path) }
}

/** Light or dark; written to `<html data-theme>` so every token switches at once. */
object Theme {
    val dark = mutableStateOf(false)
}

/** Mounts Ledgerly; [extraRoutes] lets a platform add its own pages (the JS build adds the recording stage). */
fun startLedgerly(engineLabel: String, extraRoutes: RouterBuilder.() -> Unit = {}) {
    val router = createRouter {
        acceptQueryParameters()
        route("/login") { params: RouteParams -> remember { LoginScreen(params.query["next"]?.takeIf { it.startsWith("/app/") }) }.Content() }
        route("/handoff") { params: RouteParams -> remember { HandoffScreen(params.query.getOrDefault("device", "desk")) }.Content() }
        route("/preview") { remember { PreviewWindow() }.Content() }
        route("/app/invoices/new") { remember { NewInvoiceScreen() }.Content() }
        route("/app/invoices") { remember { InvoicesScreen(engineLabel) }.Content() }
        route("/app/insights") { remember { InsightsScreen() }.Content() }
        route("/app/reports") { remember { ReportsScreen() }.Content() }
        route("/app/collections") { remember { CollectionsScreen() }.Content() }
        route("/app/dashboard") { remember { DashboardScreen() }.Content() }
        route("/") { remember { DashboardScreen() }.Content() }
        extraRoutes()
    }
    Nav.router = router
    Session.load()
    mountComposableRoot("root") {
        LedgerlyStyles()
        DocumentAttributes("data-theme" to if (Theme.dark.value) "dark" else "light")
        Div("lroot") {
            RouterComponent(router, router.currentPath)
        }
    }
}

