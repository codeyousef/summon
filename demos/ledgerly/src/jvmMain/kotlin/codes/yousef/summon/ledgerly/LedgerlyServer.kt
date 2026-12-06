package codes.yousef.summon.ledgerly

import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.compiler.LanguageModelBackend
import codes.yousef.summon.adaptive.compiler.LanguageModelPrompt
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.service.CompilerPrincipal
import codes.yousef.summon.adaptive.service.MacroCompilerService
import codes.yousef.summon.adaptive.service.macroCompilerRoute
import codes.yousef.summon.passkeys.PasskeyConfig
import codes.yousef.summon.passkeys.PasskeyEndpoints
import codes.yousef.summon.passkeys.PasskeyRelyingParty
import codes.yousef.summon.passkeys.PasskeyUser
import codes.yousef.summon.passkeys.passkeyRoutes
import codes.yousef.summon.ssr.middleware.RequestAttributeKey
import codes.yousef.summon.ssr.middleware.SsrMiddleware
import codes.yousef.summon.ssr.middleware.SsrPipeline
import codes.yousef.summon.ssr.middleware.SsrRequest
import codes.yousef.summon.ssr.middleware.provideAttribute
import codes.yousef.summon.ssr.middleware.responseHeader
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import codes.yousef.summon.components.foundation.ClientBundle
import codes.yousef.summon.routing.QueryParameters
import io.ktor.server.http.content.staticResources
import codes.yousef.summon.integration.ktor.KtorRenderer.Companion.respondSummon
import io.ktor.server.application.ApplicationCall
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticFiles
import io.ktor.server.request.path
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.delay
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean


private val currentMember = RequestAttributeKey<Member>("member")
private val sessions = ConcurrentHashMap<String, Member>()
private val dana = Member("Dana Whitaker", "dana@acme.example")

/** Usage: ledgerly-showcase <port> <static-dir> */
fun main(args: Array<String>) {
    val port = args[0].toInt()
    val staticDir = File(args[1])
    val data = DemoData()
    val forecastOutage = AtomicBoolean(false)

    val compiler = MacroCompilerService(
        registry = invoiceActions { },
        languageModel = OfflineDemoModel,
        onFeatureRequest = { println("feature request logged: ${it.text} (missing ${it.missingCapability})") }
    )
    val principal = CompilerPrincipal(AdaptiveScope("acme-corp", "dana"), AdaptivePermissions(setOf("invoices.export", "invoices.remind")))
    val passkeys = PasskeyEndpoints(PasskeyRelyingParty(PasskeyConfig(rpId = "localhost", rpName = "Ledgerly", origins = setOf("http://localhost:$port"))))
    val danaPasskeyUser = PasskeyUser(userHandle = "ZGFuYS1hY21lLWNvcnAtbGVkZ2VybHk", username = dana.email, displayName = dana.name)

    // Pages: the session cookie resolves the member; /app requires one; the member is rendered into the page.
    val pages = SsrPipeline(
        provideAttribute(currentMember) { request -> request.cookies["ledgerly_session"]?.let(sessions::get) },
        SsrMiddleware { call, next ->
            if (call.request.path.startsWith("/app") && currentMember !in call.context) {
                call.redirect("/login?" + QueryParameters.of("next" to call.request.path).encode())
            } else next()
        },
        responseHeader("Cache-Control", "private, no-store")
    )

    embeddedServer(CIO, port = port, host = "localhost") {
        routing {
            get("/api/invoices") { call.json(LedgerJson.encodeToString(ListSerializer(Invoice.serializer()), data.invoices)) }
            get("/api/invoices/exists") {
                delay(650)
                val number = call.request.queryParameters["number"].orEmpty()
                call.json("""{"exists":${data.invoices.any { it.id.equals(number, ignoreCase = true) }}}""")
            }
            post("/api/invoices") {
                delay(1100)
                val body = LedgerJson.parseToJsonElement(call.receiveText()).jsonObject
                val created = data.create(body["number"]!!.jsonPrimitive.content, body["customer"]!!.jsonPrimitive.content,
                    body["email"]!!.jsonPrimitive.content, body["amount"]!!.jsonPrimitive.content.replace(",", "").toDouble())
                call.json(LedgerJson.encodeToString(CreatedInvoice.serializer(), created))
            }
            get("/api/metrics") { delay(450); call.json(LedgerJson.encodeToString(Metrics.serializer(), data.metrics())) }
            get("/api/revenue") { delay(600); call.json(LedgerJson.encodeToString(ListSerializer(Point.serializer()), data.revenue)) }
            get("/api/customers") { delay(520); call.json(LedgerJson.encodeToString(ListSerializer(Customer.serializer()), data.customers)) }
            post("/api/customers/{id}/payments") {
                delay(900)
                val result = data.recordPayment(call.parameters["id"]!!)
                call.json(LedgerJson.encodeToString(PaymentResult.serializer(), result))
            }
            get("/api/reports/aging") { delay(1500); call.json(LedgerJson.encodeToString(ListSerializer(AgingBucket.serializer()), data.aging)) }
            get("/api/reports/debtors") { delay(900); call.json(LedgerJson.encodeToString(ListSerializer(Debtor.serializer()), data.debtors)) }
            get("/api/reports/dso") { delay(2100); call.json(LedgerJson.encodeToString(ListSerializer(Point.serializer()), data.dso)) }
            get("/api/reports/forecast") {
                delay(1200)
                if (forecastOutage.getAndSet(false)) {
                    call.respondText("""{"error":"The forecasting service timed out after 1.2 s."}""", ContentType.Application.Json, HttpStatusCode.ServiceUnavailable)
                } else call.json(LedgerJson.encodeToString(ListSerializer(Point.serializer()), data.forecast))
            }
            // Recording control: the next forecast request fails once. Not reachable from the UI.
            post("/__demo/forecast-outage") { forecastOutage.set(true); call.respondText("armed") }
            post("/__demo/session") {
                val token = "demo-" + System.nanoTime()
                sessions[token] = dana
                call.response.header("Set-Cookie", "ledgerly_session=$token; Path=/; HttpOnly; SameSite=Lax")
                call.respondText("ok")
            }
            post("/__demo/reset") { data.reset(); sessions.clear(); call.respondText("reset") }

            macroCompilerRoute(compiler) { principal }
            passkeyRoutes(passkeys, currentUser = { danaPasskeyUser }, onSignedIn = { signedIn ->
                val token = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(24).also(SecureRandom()::nextBytes))
                sessions[token] = Member(dana.name, signedIn.username)
                response.header("Set-Cookie", "ledgerly_session=$token; Path=/; HttpOnly; SameSite=Lax")
            })

            get("/api/me") {
                val member = call.request.cookies["ledgerly_session"]?.let(sessions::get)
                if (member == null) call.respondText("""{"error":"Not signed in"}""", ContentType.Application.Json, HttpStatusCode.Unauthorized)
                else call.json(LedgerJson.encodeToString(Member.serializer(), member))
            }
            for (page in listOf("/", "/login", "/handoff", "/preview", "/app", "/app/{...}")) {
                get(page) { call.respondPage(pages, "/ledgerly.js") }
            }
            // The recording stage is part of the JS build; a WASM deployment ships it as stage.js.
            val stageBundle = if (File(staticDir, "stage.js").exists()) "/stage.js" else "/ledgerly.js"
            get("/stage") { call.respondPage(pages, stageBundle) }
            staticResources("/fonts", "fonts")
            staticFiles("/", staticDir)
        }
    }.start(wait = true)
}

private suspend fun ApplicationCall.json(body: String) = respondText(body, ContentType.Application.Json)

/** Runs the SSR middleware, then server-renders the page shell with Summon: title, root element and client bundle. */
private suspend fun ApplicationCall.respondPage(pipeline: SsrPipeline, bundle: String) {
    val request = SsrRequest(
        method = "GET",
        path = request.path(),
        queryParameters = request.queryParameters.entries().associate { it.key to it.value },
        cookies = request.cookies.rawCookies
    )
    var member: Member? = null
    val response = pipeline.handle(request) { call -> member = call.context[currentMember]; "" }
    response.headers.filterNot { it.first.equals("Content-Type", true) }.forEach { (name, value) -> this.response.header(name, value) }
    if (response.location != null) {
        respondText("", status = HttpStatusCode.fromValue(response.status))
        return
    }
    respondSummon(title = member?.let { "Ledgerly · ${it.name}" } ?: "Ledgerly") {
        Div(modifier = attr("id", "root"))
        ClientBundle(bundle)
    }
}

/**
 * Deterministic stand-in for a hosted model so recordings run offline. It answers the real
 * prompt built by MacroCompilerService, which still validates every step it returns.
 */
private object OfflineDemoModel : LanguageModelBackend {
    override suspend fun isAvailable(): Boolean = true

    override suspend fun complete(prompt: LanguageModelPrompt): String {
        delay(700)
        val user = prompt.user
        val request = user.substringAfter("Request: ", "").lowercase()
        return when {
            user.contains("Routine to save") -> {
                val steps = user.substringAfter("choose a clear label): ").trim()
                """{"status":"compiled","label":"Overdue → CSV","steps":$steps}"""
            }
            "slack" in request ->
                """{"status":"unsupported","reason":"Slack isn't connected yet — request logged.","missingCapability":"slack"}"""
            "remind" in request && "500" in request && "\"remind.overdue\"" in user ->
                """{"status":"compiled","label":"Remind Overdue >$500","steps":[{"actionId":"filter.overdue","params":{}},{"actionId":"remind.overdue","params":{"minAmount":500}}]}"""
            else -> """{"status":"unsupported","reason":"That isn't something Ledgerly can do yet."}"""
        }
    }
}
