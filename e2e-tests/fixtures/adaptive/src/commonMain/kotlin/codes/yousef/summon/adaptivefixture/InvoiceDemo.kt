package codes.yousef.summon.adaptivefixture

import codes.yousef.summon.adaptive.behavior.AdaptiveContext
import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.behavior.BrowserAdaptivePersistence
import codes.yousef.summon.adaptive.compiler.CompilerChain
import codes.yousef.summon.adaptive.compiler.RemoteMacroCompiler
import codes.yousef.summon.adaptive.compiler.defaultMacroCompilers
import codes.yousef.summon.adaptive.engine.AdaptiveEngine
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.ui.AdaptiveActionBar
import codes.yousef.summon.adaptive.ui.AdaptiveCommandBar
import codes.yousef.summon.adaptive.ui.AdaptiveEnvironment
import codes.yousef.summon.adaptive.ui.AdaptiveProvider
import codes.yousef.summon.adaptive.ui.RoutineSuggestion
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.display.Text
import codes.yousef.summon.components.feedback.ErrorBoundary
import codes.yousef.summon.components.feedback.Suspense
import codes.yousef.summon.components.feedback.SuspenseResource
import codes.yousef.summon.components.forms.FormController
import codes.yousef.summon.components.forms.Validator
import codes.yousef.summon.components.input.Button
import codes.yousef.summon.components.input.TextField
import codes.yousef.summon.components.layout.Column
import codes.yousef.summon.components.layout.Row
import codes.yousef.summon.effects.HttpRequest
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.attribute
import codes.yousef.summon.network.HttpClientNetworkAdapter
import codes.yousef.summon.network.NetworkInterceptor
import codes.yousef.summon.network.withInterceptors
import codes.yousef.summon.passkeys.HttpPasskeyServerApi
import codes.yousef.summon.passkeys.PasskeyFlows
import codes.yousef.summon.passkeys.PasskeyOutcome
import codes.yousef.summon.passkeys.PasskeyRegisterButton
import codes.yousef.summon.passkeys.PasskeySignInButton
import codes.yousef.summon.query.QueryClient
import codes.yousef.summon.query.QueryClientProvider
import codes.yousef.summon.query.QueryKey
import codes.yousef.summon.query.rememberQuery
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One invoice row. */
data class Invoice(val id: String, val customer: String, val amount: Double, val daysOverdue: Int)

/**
 * Invoice Manager demo (see docs/roadmap/v0.9.0-adaptive-demo-script.md) exercising every
 * 0.9.0 feature in a real browser: adaptive toolbar, routines, command bar, query cache over the
 * network adapter, suspense, error boundaries, and the form controller.
 */
class InvoiceDemo(private val engineLabel: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val activity = mutableStateOf(listOf<String>())
    private val filter = mutableStateOf("All")
    private val sort = mutableStateOf("Due date")
    private val compilerCalls = mutableStateOf(0)
    private val widgetBroken = mutableStateOf(false)
    private val form = FormController(mapOf("customer" to "", "amount" to "")).apply {
        register("customer", listOf(Validator.Required("Customer is required")))
        register("amount", listOf(Validator.Required("Amount is required")))
    }

    private val network = HttpClientNetworkAdapter().withInterceptors(
        NetworkInterceptor { request, proceed ->
            if (request.url.startsWith("/api/adaptive")) compilerCalls.value += 1
            proceed(request)
        }
    )
    private val queries = QueryClient()
    private val passkeys = PasskeyFlows(HttpPasskeyServerApi(network, "/api/passkeys"))
    private val passkeyStatus = mutableStateOf("Not signed in")
    private val aging = SuspenseResource.load(scope) {
        network.execute(HttpRequest("/api/aging")).body
    }

    private fun log(entry: String) {
        activity.value = (listOf(entry) + activity.value).take(6)
    }

    private val registry = invoiceActionRegistry { invocation ->
        when (invocation.actionId) {
            "filter.overdue" -> { filter.value = "Overdue"; log("Filtered to overdue invoices") }
            "sort.highest" -> { sort.value = "Highest amount"; log("Sorted by highest amount") }
            "export.csv" -> log("Exported CSV")
            "remind.overdue" -> log("Reminders sent for overdue invoices over $${invocation.double("minAmount")?.toLong()}")
            "archive.paid" -> log("Archived paid invoices")
            "print" -> log("Sent to printer")
        }
    }

    private val engine = AdaptiveEngine(registry, AdaptiveScope("acme-ar", "dana"), BrowserAdaptivePersistence())
    private val environment = AdaptiveEnvironment(
        engine = engine,
        permissions = AdaptivePermissions(setOf("invoices.export", "invoices.remind")),
        compiler = CompilerChain(
            registry, engine.validator,
            defaultMacroCompilers(RemoteMacroCompiler(network, "/api/adaptive/compile")),
            onFeatureRequest = { log("Backlog: ${it.text}") }
        ),
        scope = scope
    )

    /** Restores persisted behavior; call once after mounting. */
    fun start() {
        scope.launch { engine.restore() }
    }

    private val toolbar = listOf("filter.overdue", "sort.highest", "export.csv", "remind.overdue", "archive.paid", "print")

    /** The page. */
    @Composable
    fun Content() {
        QueryClientProvider(queries) {
            AdaptiveProvider(environment) {
                Column(modifier = Modifier().attribute("data-demo", "invoice-manager")) {
                    Text("Engine: $engineLabel | LLM Calls: ${compilerCalls.value}", modifier = Modifier().attribute("data-hud", "true"))
                    AdaptiveActionBar("invoice-toolbar", toolbar, AdaptiveContext("/invoices", mapOf("filter" to filter.value)), maxVisible = 3)
                    RoutineSuggestion()
                    AdaptiveCommandBar("invoice-toolbar")
                    Text("Filter: ${filter.value} · Sort: ${sort.value}", modifier = Modifier().attribute("data-view", "true"))
                    InvoiceTable()
                    Suspense(fallback = { Text("Loading aging report…") }) {
                        Text("Aging report: ${aging.read()}", modifier = Modifier().attribute("data-aging", "true"))
                    }
                    ErrorBoundary(fallback = { error, reset ->
                        Text("Widget failed: ${error.message}", modifier = Modifier().attribute("data-widget-error", "true"))
                        Button(onClick = { widgetBroken.value = false; reset() }, label = "Retry widget")
                    }) {
                        if (widgetBroken.value) error("cash-flow service unavailable")
                        Text("Cash flow: healthy")
                        Button(onClick = { widgetBroken.value = true }, label = "Simulate widget crash")
                    }
                    NewInvoiceForm()
                    PasskeyPanel()
                    Column(modifier = Modifier().attribute("data-activity", "true")) {
                        activity.value.forEach { Text(it) }
                    }
                }
            }
        }
    }

    @Composable
    private fun InvoiceTable() {
        val invoices = rememberQuery(QueryKey("invoices")) {
            val body = network.execute(HttpRequest("/api/invoices")).body
            Json.parseToJsonElement(body).jsonArray.map {
                val row = it.jsonObject
                Invoice(row.getValue("id").jsonPrimitive.content, row.getValue("customer").jsonPrimitive.content,
                    row.getValue("amount").jsonPrimitive.double, row.getValue("daysOverdue").jsonPrimitive.int)
            }
        }.value
        when {
            invoices.isLoading -> Text("Loading invoices…")
            invoices.isError -> Text("Invoices unavailable")
            else -> {
                var rows = invoices.data.orEmpty()
                if (filter.value == "Overdue") rows = rows.filter { it.daysOverdue > 0 }
                if (sort.value == "Highest amount") rows = rows.sortedByDescending { it.amount }
                Column(modifier = Modifier().attribute("data-invoices", rows.size.toString())) {
                    rows.forEach { Text("${it.id} · ${it.customer} · $${it.amount.toLong()}", modifier = Modifier().attribute("data-invoice", it.id)) }
                }
            }
        }
    }

    @Composable
    private fun PasskeyPanel() {
        val report: (PasskeyOutcome) -> Unit = { outcome ->
            passkeyStatus.value = when (outcome) {
                is PasskeyOutcome.Registered -> "Passkey created for ${outcome.username}"
                is PasskeyOutcome.SignedIn -> "Signed in as ${outcome.username}"
                PasskeyOutcome.Cancelled -> "No passkey was selected"
                PasskeyOutcome.Unsupported -> "Passkeys are not supported here"
                is PasskeyOutcome.Failed -> "Passkey error: ${outcome.message}"
            }
        }
        Column(modifier = Modifier().attribute("data-passkeys", "true")) {
            PasskeyRegisterButton(passkeys, report)
            PasskeySignInButton(passkeys, report)
            Text(passkeyStatus.value, modifier = Modifier().attribute("data-passkey-status", "true"))
        }
    }

    @Composable
    private fun NewInvoiceForm() {
        val customer = form.field("customer")
        val amount = form.field("amount")
        Row(modifier = Modifier().attribute("data-form", "new-invoice")) {
            TextField(value = customer.value, onValueChange = customer.onValueChange, placeholder = "Customer",
                modifier = Modifier().attribute("aria-label", "Customer"))
            TextField(value = amount.value, onValueChange = amount.onValueChange, placeholder = "Amount",
                modifier = Modifier().attribute("aria-label", "Amount"))
            Button(onClick = {
                scope.launch {
                    form.submit { values -> log("Created invoice for ${values["customer"]}") }
                }
            }, label = "Add invoice")
        }
        customer.error?.let { Text(it, modifier = Modifier().attribute("data-field-error", "customer")) }
        amount.error?.let { Text(it, modifier = Modifier().attribute("data-field-error", "amount")) }
    }
}
