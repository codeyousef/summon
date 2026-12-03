package codes.yousef.summon.adaptivefixture

import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.compiler.LanguageModelBackend
import codes.yousef.summon.adaptive.compiler.LanguageModelPrompt
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.service.CompilerPrincipal
import codes.yousef.summon.adaptive.service.MacroCompilerService
import codes.yousef.summon.passkeys.PasskeyConfig
import codes.yousef.summon.passkeys.PasskeyEndpoints
import codes.yousef.summon.passkeys.PasskeyHttpResponse
import codes.yousef.summon.passkeys.PasskeyRelyingParty
import codes.yousef.summon.passkeys.PasskeyUser
import io.ktor.server.application.ApplicationCall
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticFiles
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.delay
import java.io.File

/**
 * Demo backend: serves the browser bundle and the invoice API, and mounts the real
 * [MacroCompilerService] at `/api/adaptive/compile`. The only stand-in is the language model
 * ([OfflineDemoModel]), so the suite can run offline and deterministically.
 */
fun main(args: Array<String>) {
    val port = args[0].toInt()
    val staticDir = File(args[1])
    val service = MacroCompilerService(
        registry = invoiceActionRegistry { },
        languageModel = OfflineDemoModel,
        onFeatureRequest = { println("feature request: ${it.text} (missing ${it.missingCapability})") }
    )
    // The demo user; a real app resolves this from its session.
    val principal = CompilerPrincipal(AdaptiveScope("acme-ar", "dana"), AdaptivePermissions(setOf("invoices.export", "invoices.remind")))

    // WebAuthn forbids IP addresses as RP IDs, so passkeys run on http://localhost:<port>.
    val passkeys = PasskeyEndpoints(
        PasskeyRelyingParty(PasskeyConfig(rpId = "localhost", rpName = "Invoice Manager", origins = setOf("http://localhost:$port")))
    )
    // The signed-in demo account that registers passkeys; a real app takes it from its session.
    val dana = PasskeyUser(userHandle = "ZGFuYS1hY21lLWFyLWRlbW8tdXNlci1oYW5kbGU", username = "dana@acme.example", displayName = "Dana Whitaker")

    embeddedServer(CIO, port = port, host = "localhost") {
        routing {
            get("/api/invoices") { call.respondText(INVOICES_JSON, ContentType.Application.Json) }
            get("/api/aging") {
                delay(400)
                call.respondText("\"3 invoices over 10 days\"", ContentType.Application.Json)
            }
            post("/api/adaptive/compile") {
                val response = service.handle(principal, call.receiveText())
                call.respondText(response.body, ContentType.Application.Json, HttpStatusCode.fromValue(response.status))
            }
            post("/api/passkeys/register/options") { call.respondPasskey(passkeys.registrationOptions(dana)) }
            post("/api/passkeys/register/verify") { call.respondPasskey(passkeys.verifyRegistration(dana, call.receiveText())) }
            post("/api/passkeys/login/options") { call.respondPasskey(passkeys.loginOptions(call.receiveText())) }
            post("/api/passkeys/login/verify") {
                val response = passkeys.verifyLogin(call.receiveText())
                response.signedIn?.let { println("passkey sign-in: ${it.username}") } // a real app starts its session here
                call.respondPasskey(response)
            }
            staticFiles("/", staticDir) { default("index.html") }
        }
    }.start(wait = true)
}

private suspend fun ApplicationCall.respondPasskey(response: PasskeyHttpResponse) =
    respondText(response.body, ContentType.Application.Json, HttpStatusCode.fromValue(response.status))

/**
 * Deterministic stand-in for a provider model. It answers the real prompt built by the service
 * (and sees only the permission-stripped catalog) with JSON the service parses and validates.
 */
private object OfflineDemoModel : LanguageModelBackend {
    override suspend fun isAvailable(): Boolean = true

    override suspend fun complete(prompt: LanguageModelPrompt): String {
        val user = prompt.user
        val request = user.substringAfter("Request: ", "").lowercase()
        return when {
            user.contains("Routine to save") -> {
                val steps = user.substringAfter("choose a clear label): ").trim()
                """{"status":"compiled","label":"Overdue export","steps":$steps}"""
            }
            "slack" in request ->
                """{"status":"unsupported","reason":"Slack isn't connected yet — request logged.","missingCapability":"slack"}"""
            "remind" in request && "500" in request && "\"remind.overdue\"" in user ->
                """{"status":"compiled","label":"Remind Overdue >$500","steps":[{"actionId":"filter.overdue","params":{}},{"actionId":"remind.overdue","params":{"minAmount":500}}]}"""
            else -> """{"status":"unsupported","reason":"That isn't something this app can do yet."}"""
        }
    }
}

private const val INVOICES_JSON = """[
  {"id":"INV-1042","customer":"Northwind Traders","amount":1280,"daysOverdue":12},
  {"id":"INV-1043","customer":"Contoso Ltd","amount":430,"daysOverdue":3},
  {"id":"INV-1044","customer":"Fabrikam Inc","amount":2650,"daysOverdue":0},
  {"id":"INV-1045","customer":"Adventure Works","amount":760,"daysOverdue":27},
  {"id":"INV-1046","customer":"Tailspin Toys","amount":95,"daysOverdue":0}
]"""
