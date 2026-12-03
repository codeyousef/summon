package codes.yousef.summon.passkeys

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route

/**
 * Mounts the four passkey routes (`POST {basePath}/register/options`, `/register/verify`,
 * `/login/options`, `/login/verify`) that [HttpPasskeyServerApi] calls.
 *
 * @param endpoints Endpoint logic.
 * @param basePath Route prefix.
 * @param currentUser Resolves the signed-in account for registration; return null to reject with 401.
 * @param onSignedIn Starts the host's session after a verified sign-in.
 */
fun Route.passkeyRoutes(
    endpoints: PasskeyEndpoints,
    basePath: String = "/api/passkeys",
    currentUser: suspend ApplicationCall.() -> PasskeyUser?,
    onSignedIn: suspend ApplicationCall.(AuthenticatedPasskey) -> Unit
) {
    route(basePath) {
        post("/register/options") {
            val user = call.currentUser() ?: return@post call.respondUnauthorized()
            call.respondPasskey(endpoints.registrationOptions(user))
        }
        post("/register/verify") {
            val user = call.currentUser() ?: return@post call.respondUnauthorized()
            call.respondPasskey(endpoints.verifyRegistration(user, call.receiveText()))
        }
        post("/login/options") { call.respondPasskey(endpoints.loginOptions(call.receiveText())) }
        post("/login/verify") {
            val response = endpoints.verifyLogin(call.receiveText())
            response.signedIn?.let { call.onSignedIn(it) }
            call.respondPasskey(response)
        }
    }
}

private suspend fun ApplicationCall.respondPasskey(response: PasskeyHttpResponse) =
    respondText(response.body, ContentType.Application.Json, HttpStatusCode.fromValue(response.status))

private suspend fun ApplicationCall.respondUnauthorized() = respondText(
    PasskeyWire.json.encodeToString(PasskeyVerification.serializer(), PasskeyVerification(ok = false, message = "Sign in before adding a passkey")),
    ContentType.Application.Json,
    HttpStatusCode.Unauthorized
)
