package codes.yousef.summon.passkeys

import codes.yousef.summon.security.Authentication
import codes.yousef.summon.security.AuthenticationProvider
import codes.yousef.summon.security.AuthenticationResult
import codes.yousef.summon.security.Credentials
import codes.yousef.summon.security.SimpleAuthentication

/**
 * A framework-neutral JSON response.
 *
 * @property status HTTP status code.
 * @property body JSON body.
 * @property signedIn The verified sign-in, so the host can start its session.
 */
data class PasskeyHttpResponse(val status: Int, val body: String, val signedIn: AuthenticatedPasskey? = null)

/**
 * JSON endpoint logic for the four passkey routes, independent of Ktor, Spring, or Quarkus.
 * The host resolves the signed-in user for registration and starts its own session after a
 * successful sign-in (see [PasskeyHttpResponse.signedIn]).
 */
class PasskeyEndpoints(private val relyingParty: PasskeyRelyingParty) {
    /** `POST …/register/options` for the signed-in [user]. */
    fun registrationOptions(user: PasskeyUser): PasskeyHttpResponse = ceremony(relyingParty.startRegistration(user))

    /** `POST …/register/verify` for the signed-in [user]. */
    fun verifyRegistration(user: PasskeyUser, body: String): PasskeyHttpResponse = verify(body) { response ->
        val passkey = relyingParty.finishRegistration(user, response.ceremonyId, response.credential.toString())
        PasskeyVerification(ok = true, username = passkey.username, credentialId = passkey.credentialId) to null
    }

    /** `POST …/login/options`. */
    fun loginOptions(body: String): PasskeyHttpResponse {
        val request = runCatching { PasskeyWire.json.decodeFromString(PasskeyLoginRequest.serializer(), body.ifBlank { "{}" }) }
            .getOrNull() ?: return verdict(400, PasskeyVerification(ok = false, message = "Malformed request"))
        return ceremony(relyingParty.startAuthentication(request.username?.takeIf { it.isNotBlank() }))
    }

    /** `POST …/login/verify`; on success [PasskeyHttpResponse.signedIn] is set. */
    fun verifyLogin(body: String): PasskeyHttpResponse = verify(body) { response ->
        val signedIn = relyingParty.finishAuthentication(response.ceremonyId, response.credential.toString())
        PasskeyVerification(ok = true, username = signedIn.username, credentialId = signedIn.credentialId) to signedIn
    }

    private fun ceremony(ceremony: PasskeyCeremony) =
        PasskeyHttpResponse(200, PasskeyWire.json.encodeToString(PasskeyCeremony.serializer(), ceremony))

    private fun verify(body: String, action: (PasskeyCeremonyResponse) -> Pair<PasskeyVerification, AuthenticatedPasskey?>): PasskeyHttpResponse {
        val response = runCatching { PasskeyWire.json.decodeFromString(PasskeyCeremonyResponse.serializer(), body) }.getOrNull()
            ?: return verdict(400, PasskeyVerification(ok = false, message = "Malformed request"))
        return try {
            val (verification, signedIn) = action(response)
            verdict(200, verification, signedIn)
        } catch (error: PasskeyVerificationException) {
            verdict(400, PasskeyVerification(ok = false, message = error.message))
        }
    }

    private fun verdict(status: Int, verification: PasskeyVerification, signedIn: AuthenticatedPasskey? = null) =
        PasskeyHttpResponse(status, PasskeyWire.json.encodeToString(PasskeyVerification.serializer(), verification), signedIn)
}

/**
 * Summon [AuthenticationProvider] for [PasskeyCredentials]: verifies the sign-in ceremony and
 * yields an authenticated [PasskeyPrincipal].
 */
class PasskeyAuthenticationProvider(private val relyingParty: PasskeyRelyingParty) : AuthenticationProvider {
    /** Verifies [credentials] (must be [PasskeyCredentials]) and returns the authenticated principal. */
    override suspend fun authenticate(credentials: Credentials): AuthenticationResult {
        if (credentials !is PasskeyCredentials) {
            return AuthenticationResult.Failure(IllegalArgumentException("Unsupported credentials"))
        }
        return try {
            val signedIn = relyingParty.finishAuthentication(credentials.ceremonyId, credentials.responseJson)
            AuthenticationResult.Success(SimpleAuthentication(credentials, signedIn.toPrincipal(), isAuthenticated = true))
        } catch (error: PasskeyVerificationException) {
            AuthenticationResult.Failure(error)
        }
    }

    /** Passkey sessions are refreshed by the host session, not by re-verifying. */
    override suspend fun refresh(authentication: Authentication): AuthenticationResult = AuthenticationResult.Success(authentication)

    /** Nothing to revoke server-side for a completed ceremony. */
    override suspend fun invalidate(authentication: Authentication) = Unit
}
