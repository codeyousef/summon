package codes.yousef.summon.passkeys

import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class KtorPasskeyRoutesTest {
    private val origin = "https://invoices.example.com"
    private val dana = PasskeyUser(PasskeyUser.newUserHandle(), "dana@acme.example")

    @Test
    fun routesRunBothCeremoniesAndStartTheSession() = testApplication {
        val relyingParty = PasskeyRelyingParty(PasskeyConfig("invoices.example.com", "Invoice Manager", setOf(origin)))
        val sessions = mutableListOf<String>()
        var signedInUser: PasskeyUser? = dana
        routing {
            passkeyRoutes(PasskeyEndpoints(relyingParty), currentUser = { signedInUser }, onSignedIn = { sessions += it.username })
        }
        val authenticator = SoftwareAuthenticator(origin, "invoices.example.com")
        suspend fun post(path: String, body: String = "{}") = client.post("/api/passkeys$path") { contentType(ContentType.Application.Json); setBody(body) }
        fun ceremony(body: String) = PasskeyWire.json.decodeFromString(PasskeyCeremony.serializer(), body)
        fun answer(ceremony: PasskeyCeremony, credential: String) = PasskeyWire.json.encodeToString(
            PasskeyCeremonyResponse.serializer(),
            PasskeyCeremonyResponse(ceremony.ceremonyId, PasskeyWire.json.parseToJsonElement(credential).jsonObject)
        )

        val registration = ceremony(post("/register/options").bodyAsText())
        assertEquals(HttpStatusCode.OK, post("/register/verify", answer(registration, authenticator.register(registration.publicKey))).status)

        val login = ceremony(post("/login/options").bodyAsText())
        val verified = post("/login/verify", answer(login, authenticator.authenticate(login.publicKey)))
        assertEquals(HttpStatusCode.OK, verified.status)
        assertEquals(listOf(dana.username), sessions)

        val replay = post("/login/verify", answer(login, authenticator.authenticate(login.publicKey)))
        assertEquals(HttpStatusCode.BadRequest, replay.status)
        assertEquals(1, sessions.size, "rejected sign-ins never start a session")

        signedInUser = null
        assertEquals(HttpStatusCode.Unauthorized, post("/register/options").status)
    }
}
