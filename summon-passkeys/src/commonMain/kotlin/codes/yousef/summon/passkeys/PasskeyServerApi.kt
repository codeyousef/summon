package codes.yousef.summon.passkeys

import codes.yousef.summon.effects.HttpMethod
import codes.yousef.summon.effects.HttpRequest
import codes.yousef.summon.network.NetworkAdapter
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Server's answer to an options request: the ceremony to complete and the WebAuthn options.
 *
 * @property ceremonyId Single-use id that ties the browser's response to this challenge.
 * @property publicKey WebAuthn Level 3 JSON creation or request options.
 */
@Serializable
data class PasskeyCeremony(val ceremonyId: String, val publicKey: JsonObject)

/**
 * Browser's response to a ceremony.
 *
 * @property ceremonyId The ceremony being completed.
 * @property credential WebAuthn Level 3 JSON registration or authentication response.
 */
@Serializable
data class PasskeyCeremonyResponse(val ceremonyId: String, val credential: JsonObject)

/**
 * Request for sign-in options.
 *
 * @property username Account to sign in to, or null to let the user pick a discoverable passkey.
 */
@Serializable
data class PasskeyLoginRequest(val username: String? = null)

/**
 * Server's verdict on a completed ceremony.
 *
 * @property ok True when the server verified the response.
 * @property username Account that registered or signed in.
 * @property credentialId Id of the passkey that was used or created.
 * @property message Failure reason, safe to show to the user.
 */
@Serializable
data class PasskeyVerification(
    val ok: Boolean,
    val username: String? = null,
    val credentialId: String? = null,
    val message: String? = null
)

/** JSON codec shared by the client and the JVM endpoints. */
object PasskeyWire {
    /** Shared configuration. */
    val json: Json = Json { ignoreUnknownKeys = true; explicitNulls = false }
}

/** The server endpoints a passkey flow talks to. */
interface PasskeyServerApi {
    /** Starts registering a passkey for the signed-in user. */
    suspend fun registrationOptions(): PasskeyCeremony

    /** Sends the browser's registration response for verification. */
    suspend fun verifyRegistration(response: PasskeyCeremonyResponse): PasskeyVerification

    /** Starts signing in, optionally for a known [username]. */
    suspend fun loginOptions(username: String? = null): PasskeyCeremony

    /** Sends the browser's authentication response for verification. */
    suspend fun verifyLogin(response: PasskeyCeremonyResponse): PasskeyVerification
}

/**
 * [PasskeyServerApi] over HTTP using Summon's [NetworkAdapter]: POST `{basePath}/register/options`,
 * `/register/verify`, `/login/options`, and `/login/verify`.
 *
 * @param network Transport (add interceptors for CSRF headers or session tokens).
 * @param basePath Endpoint prefix, e.g. `/api/passkeys`.
 */
class HttpPasskeyServerApi(private val network: NetworkAdapter, private val basePath: String) : PasskeyServerApi {
    override suspend fun registrationOptions(): PasskeyCeremony =
        PasskeyWire.json.decodeFromString(PasskeyCeremony.serializer(), post("/register/options", "{}"))

    override suspend fun verifyRegistration(response: PasskeyCeremonyResponse): PasskeyVerification =
        verification(post("/register/verify", PasskeyWire.json.encodeToString(PasskeyCeremonyResponse.serializer(), response)))

    override suspend fun loginOptions(username: String?): PasskeyCeremony =
        PasskeyWire.json.decodeFromString(
            PasskeyCeremony.serializer(),
            post("/login/options", PasskeyWire.json.encodeToString(PasskeyLoginRequest.serializer(), PasskeyLoginRequest(username)))
        )

    override suspend fun verifyLogin(response: PasskeyCeremonyResponse): PasskeyVerification =
        verification(post("/login/verify", PasskeyWire.json.encodeToString(PasskeyCeremonyResponse.serializer(), response)))

    private fun verification(body: String): PasskeyVerification =
        runCatching { PasskeyWire.json.decodeFromString(PasskeyVerification.serializer(), body) }
            .getOrElse { PasskeyVerification(ok = false, message = "Unexpected server response") }

    private suspend fun post(path: String, body: String): String {
        val response = network.execute(
            HttpRequest(
                url = basePath.trimEnd('/') + path,
                method = HttpMethod.POST,
                headers = mapOf("Content-Type" to "application/json", "Accept" to "application/json"),
                body = body
            )
        )
        // Verification failures carry a JSON verdict with a 4xx status; options must succeed.
        if (!response.isSuccess && !path.endsWith("/verify")) error("Passkey server returned ${response.status}")
        return response.body
    }
}
