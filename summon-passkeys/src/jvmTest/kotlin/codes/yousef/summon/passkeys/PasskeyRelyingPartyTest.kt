package codes.yousef.summon.passkeys

import codes.yousef.summon.core.time.ManualEpochClock
import codes.yousef.summon.security.AuthenticationResult
import com.yubico.webauthn.data.UserVerificationRequirement
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PasskeyRelyingPartyTest {
    private val origin = "https://invoices.example.com"
    private val config = PasskeyConfig(rpId = "invoices.example.com", rpName = "Invoice Manager", origins = setOf(origin))
    private val clock = ManualEpochClock(1_000_000)
    private val store = InMemoryPasskeyCredentialStore()
    private val rp = PasskeyRelyingParty(config, store, InMemoryCeremonyStore(clock), clock)
    private val dana = PasskeyUser(PasskeyUser.newUserHandle(), "dana@acme.example", "Dana Whitaker")

    private fun registered(user: PasskeyUser = dana, authenticator: SoftwareAuthenticator = SoftwareAuthenticator(origin, config.rpId)): SoftwareAuthenticator {
        val ceremony = rp.startRegistration(user)
        rp.finishRegistration(user, ceremony.ceremonyId, authenticator.register(ceremony.publicKey))
        return authenticator
    }

    @Test
    fun registersAndSignsInWithAndWithoutUsername() {
        val authenticator = SoftwareAuthenticator(origin, config.rpId)
        val ceremony = rp.startRegistration(dana)
        val options = ceremony.publicKey
        assertEquals("invoices.example.com", options.getValue("rp").jsonObject.getValue("id").jsonPrimitive.content)
        assertEquals("required", options.getValue("authenticatorSelection").jsonObject.getValue("residentKey").jsonPrimitive.content)
        val passkey = rp.finishRegistration(dana, ceremony.ceremonyId, authenticator.register(options))
        assertEquals(SoftwareAuthenticator.b64(authenticator.credentialId), passkey.credentialId)
        assertEquals(dana.username, passkey.username)

        val named = rp.startAuthentication(dana.username)
        assertEquals(1, named.publicKey.getValue("allowCredentials").jsonArray.size)
        val signedIn = rp.finishAuthentication(named.ceremonyId, authenticator.authenticate(named.publicKey))
        assertEquals(dana.username, signedIn.username)
        assertTrue(signedIn.userVerified)

        val discoverable = rp.startAuthentication()
        assertNull(discoverable.publicKey["allowCredentials"]?.jsonArray?.takeIf { it.isNotEmpty() })
        assertEquals(dana.userHandle, rp.finishAuthentication(discoverable.ceremonyId, authenticator.authenticate(discoverable.publicKey)).userHandle)
        assertEquals(2, store.findByCredentialId(passkey.credentialId)!!.signCount)
    }

    @Test
    fun responsesFromAnotherOriginAreRejected() {
        val ceremony = rp.startRegistration(dana)
        val phishing = SoftwareAuthenticator("https://invoices-example.evil", config.rpId)
        assertFailsWith<PasskeyVerificationException> { rp.finishRegistration(dana, ceremony.ceremonyId, phishing.register(ceremony.publicKey)) }

        val authenticator = registered()
        val login = rp.startAuthentication()
        assertFailsWith<PasskeyVerificationException> {
            rp.finishAuthentication(login.ceremonyId, authenticator.authenticate(login.publicKey, origin = "https://evil.example"))
        }
    }

    @Test
    fun challengesAreSingleUseAndExpire() {
        val authenticator = registered()
        val login = rp.startAuthentication()
        val response = authenticator.authenticate(login.publicKey)
        rp.finishAuthentication(login.ceremonyId, response)
        assertFailsWith<PasskeyVerificationException>("replay") { rp.finishAuthentication(login.ceremonyId, response) }

        val stale = rp.startAuthentication()
        clock.advanceBy(config.ceremonyTtlMillis)
        assertFailsWith<PasskeyVerificationException>("expired") { rp.finishAuthentication(stale.ceremonyId, authenticator.authenticate(stale.publicKey)) }
    }

    @Test
    fun tamperedSignaturesAndUnknownPasskeysAreRejected() {
        val authenticator = registered()
        val login = rp.startAuthentication()
        assertFailsWith<PasskeyVerificationException> { rp.finishAuthentication(login.ceremonyId, authenticator.authenticate(login.publicKey, tamper = true)) }
        val control = rp.startAuthentication()
        assertEquals(dana.username, rp.finishAuthentication(control.ceremonyId, authenticator.authenticate(control.publicKey)).username, "untampered responses still verify")

        val stranger = SoftwareAuthenticator(origin, config.rpId)
        stranger.register(rp.startRegistration(PasskeyUser(PasskeyUser.newUserHandle(), "mallory")).publicKey) // never finished
        val other = rp.startAuthentication()
        assertFailsWith<PasskeyVerificationException> { rp.finishAuthentication(other.ceremonyId, stranger.authenticate(other.publicKey)) }
    }

    @Test
    fun clonedAuthenticatorsAreDetectedBySignatureCounter() {
        val authenticator = registered()
        repeat(3) {
            val login = rp.startAuthentication()
            rp.finishAuthentication(login.ceremonyId, authenticator.authenticate(login.publicKey))
        }
        authenticator.signCount = 1 // a clone replaying an older counter
        val login = rp.startAuthentication()
        assertFailsWith<PasskeyVerificationException> { rp.finishAuthentication(login.ceremonyId, authenticator.authenticate(login.publicKey)) }
    }

    @Test
    fun userVerificationIsEnforcedWhenRequired() {
        val ceremony = rp.startRegistration(dana)
        val presenceOnly = SoftwareAuthenticator(origin, config.rpId, userVerified = false)
        assertFailsWith<PasskeyVerificationException> { rp.finishRegistration(dana, ceremony.ceremonyId, presenceOnly.register(ceremony.publicKey)) }

        val lenient = PasskeyRelyingParty(config.copy(userVerification = UserVerificationRequirement.PREFERRED), InMemoryPasskeyCredentialStore())
        val allowed = lenient.startRegistration(dana)
        assertNotNull(lenient.finishRegistration(dana, allowed.ceremonyId, SoftwareAuthenticator(origin, config.rpId, userVerified = false).register(allowed.publicKey)))
    }

    @Test
    fun registrationIsBoundToTheUserWhoStartedIt() {
        val ceremony = rp.startRegistration(dana)
        val mallory = PasskeyUser(PasskeyUser.newUserHandle(), "mallory")
        assertFailsWith<PasskeyVerificationException> {
            rp.finishRegistration(mallory, ceremony.ceremonyId, SoftwareAuthenticator(origin, config.rpId).register(ceremony.publicKey))
        }
        assertTrue(store.findByUsername("mallory").isEmpty())
    }

    @Test
    fun existingPasskeysAreExcludedFromNewRegistrations() {
        val first = registered()
        val again = rp.startRegistration(dana).publicKey
        val excluded = again.getValue("excludeCredentials").jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content }
        assertEquals(listOf(SoftwareAuthenticator.b64(first.credentialId)), excluded)
    }

    @Test
    fun authenticationProviderYieldsAPasskeyPrincipal() = runBlocking<Unit> {
        val authenticator = registered()
        val provider = PasskeyAuthenticationProvider(rp)
        val login = rp.startAuthentication()
        val result = provider.authenticate(PasskeyCredentials(login.ceremonyId, authenticator.authenticate(login.publicKey)))
        assertIs<AuthenticationResult.Success>(result)
        val principal = assertIs<PasskeyPrincipal>(result.authentication.principal)
        assertEquals(dana.userHandle, principal.id)
        assertEquals(dana.username, principal.username)
        assertTrue(result.authentication.isAuthenticated)

        assertIs<AuthenticationResult.Failure>(provider.authenticate(PasskeyCredentials(login.ceremonyId, "{}")))
    }

    @Test
    fun endpointsRunBothCeremoniesOverJson() {
        val endpoints = PasskeyEndpoints(rp)
        val authenticator = SoftwareAuthenticator(origin, config.rpId)
        fun ceremony(body: String) = PasskeyWire.json.decodeFromString(PasskeyCeremony.serializer(), body)
        fun respond(ceremony: PasskeyCeremony, credential: String) = PasskeyWire.json.encodeToString(
            PasskeyCeremonyResponse.serializer(),
            PasskeyCeremonyResponse(ceremony.ceremonyId, PasskeyWire.json.parseToJsonElement(credential).jsonObject)
        )

        val registration = ceremony(endpoints.registrationOptions(dana).body)
        val registered = endpoints.verifyRegistration(dana, respond(registration, authenticator.register(registration.publicKey)))
        assertEquals(200, registered.status)
        assertTrue(PasskeyWire.json.decodeFromString(PasskeyVerification.serializer(), registered.body).ok)

        val login = ceremony(endpoints.loginOptions("{}").body)
        val signedIn = endpoints.verifyLogin(respond(login, authenticator.authenticate(login.publicKey)))
        assertEquals(200, signedIn.status)
        assertEquals(dana.username, signedIn.signedIn?.username)

        val replay = endpoints.verifyLogin(respond(login, authenticator.authenticate(login.publicKey)))
        assertEquals(400, replay.status)
        assertEquals(null, replay.signedIn)
        assertEquals(400, endpoints.verifyLogin("not json").status)
    }
}

class PasskeyEndpointsEdgeCaseTest {
    private val rp = PasskeyRelyingParty(PasskeyConfig("invoices.example.com", "Invoices", setOf("https://invoices.example.com")))
    private val endpoints = PasskeyEndpoints(rp)

    @Test
    fun loginOptionsAcceptBlankBodiesAndRejectMalformedOnes() {
        assertEquals(200, endpoints.loginOptions("").status)
        assertEquals(200, endpoints.loginOptions("""{"username":"  "}""").status, "a blank username means any discoverable passkey")
        assertEquals(400, endpoints.loginOptions("[1,2]").status)
        assertEquals(400, endpoints.verifyRegistration(PasskeyUser(PasskeyUser.newUserHandle(), "dana"), "nope").status)
        assertEquals(400, endpoints.verifyLogin("""{"ceremonyId":"unknown","credential":{}}""").status)
    }

    @Test
    fun configurationIsValidated() {
        assertFailsWith<IllegalArgumentException> { PasskeyConfig(" ", "x", setOf("https://a")) }
        assertFailsWith<IllegalArgumentException> { PasskeyConfig("a", "x", emptySet()) }
    }
}
