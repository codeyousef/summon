package codes.yousef.summon.passkeys

import codes.yousef.summon.effects.HttpRequest
import codes.yousef.summon.effects.HttpResponse
import codes.yousef.summon.network.NetworkAdapter
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class PasskeyFlowsTest {
    private class FakeClient(
        var supported: Boolean = true,
        var createResult: () -> String = { """{"id":"cred-1","response":{}}""" },
        var getResult: () -> String = { """{"id":"cred-1","response":{}}""" }
    ) : PasskeyClient {
        val seenOptions = mutableListOf<Pair<String, Boolean>>()
        override suspend fun isSupported() = supported
        override suspend fun isConditionalMediationAvailable() = supported
        override suspend fun create(optionsJson: String): String { seenOptions += optionsJson to false; return createResult() }
        override suspend fun get(optionsJson: String, conditional: Boolean): String { seenOptions += optionsJson to conditional; return getResult() }
    }

    private class FakeApi(var verdict: PasskeyVerification = PasskeyVerification(ok = true, username = "dana", credentialId = "cred-1")) : PasskeyServerApi {
        val verified = mutableListOf<PasskeyCeremonyResponse>()
        var loginUsername: String? = "unset"
        private val ceremony = PasskeyCeremony("c-1", JsonObject(mapOf("challenge" to JsonPrimitive("abc"))))
        override suspend fun registrationOptions() = ceremony
        override suspend fun verifyRegistration(response: PasskeyCeremonyResponse) = verdict.also { verified += response }
        override suspend fun loginOptions(username: String?) = ceremony.also { loginUsername = username }
        override suspend fun verifyLogin(response: PasskeyCeremonyResponse) = verdict.also { verified += response }
    }

    @Test
    fun successfulCeremoniesReachTheServerWithTheCeremonyId() = runTest {
        val client = FakeClient()
        val api = FakeApi()
        val flows = PasskeyFlows(api, client)
        assertEquals(PasskeyOutcome.Registered("dana", "cred-1"), flows.register())
        assertEquals(PasskeyOutcome.SignedIn("dana", "cred-1"), flows.signIn(conditional = true))
        assertEquals(listOf("c-1", "c-1"), api.verified.map { it.ceremonyId })
        assertEquals("""{"challenge":"abc"}""", client.seenOptions.first().first)
        assertEquals(true, client.seenOptions.last().second)
        assertEquals(null, api.loginUsername)
    }

    @Test
    fun browserFailuresMapToOutcomes() = runTest {
        val api = FakeApi()
        assertEquals(PasskeyOutcome.Unsupported, PasskeyFlows(api, FakeClient(supported = false)).signIn())
        assertEquals(PasskeyOutcome.Cancelled, PasskeyFlows(api, FakeClient(getResult = { throw PasskeyError.Cancelled() })).signIn())
        val duplicate = PasskeyFlows(api, FakeClient(createResult = { throw PasskeyError.AlreadyRegistered() })).register()
        assertIs<PasskeyOutcome.Failed>(duplicate)
        assertEquals("A passkey for this account already exists on this device", duplicate.message)
        assertIs<PasskeyOutcome.Failed>(PasskeyFlows(api, FakeClient(getResult = { error("network down") })).signIn())
    }

    @Test
    fun serverRejectionsSurfaceTheirMessage() = runTest {
        val api = FakeApi(PasskeyVerification(ok = false, message = "This passkey request expired; please try again"))
        assertEquals(PasskeyOutcome.Failed("This passkey request expired; please try again"), PasskeyFlows(api, FakeClient()).signIn("dana"))
        assertEquals("dana", api.loginUsername)
    }

    @Test
    fun bridgeEnvelopesMapDomExceptionNames() {
        assertEquals("{}", decodeBridgeEnvelope("""{"ok":true,"value":"{}"}"""))
        assertFailsWith<PasskeyError.Cancelled> { decodeBridgeEnvelope("""{"ok":false,"name":"NotAllowedError","message":"timed out"}""") }
        assertFailsWith<PasskeyError.Cancelled> { decodeBridgeEnvelope("""{"ok":false,"name":"AbortError"}""") }
        assertFailsWith<PasskeyError.AlreadyRegistered> { decodeBridgeEnvelope("""{"ok":false,"name":"InvalidStateError"}""") }
        assertFailsWith<PasskeyError.Security> { decodeBridgeEnvelope("""{"ok":false,"name":"SecurityError"}""") }
        assertFailsWith<PasskeyError.NotSupported> { decodeBridgeEnvelope("""{"ok":false,"name":"NotSupportedError"}""") }
        assertEquals("ConstraintError", assertFailsWith<PasskeyError.Failed> { decodeBridgeEnvelope("""{"ok":false,"name":"ConstraintError","message":"x"}""") }.name)
        assertFailsWith<PasskeyError.Failed> { decodeBridgeEnvelope("garbage") }
    }

    @Test
    fun httpApiUsesTheDocumentedRoutesAndWireFormat() = runTest {
        val requests = mutableListOf<HttpRequest>()
        val network = NetworkAdapter { request ->
            requests += request
            val body = when {
                request.url.endsWith("/options") -> """{"ceremonyId":"c-9","publicKey":{"challenge":"xyz"}}"""
                request.url.endsWith("/login/verify") -> """{"ok":false,"message":"The passkey could not be verified"}"""
                else -> """{"ok":true,"username":"dana","credentialId":"cred-1"}"""
            }
            HttpResponse(if (request.url.endsWith("/login/verify")) 400 else 200, "", mapOf("Content-Type" to "application/json"), body)
        }
        val api = HttpPasskeyServerApi(network, "/api/passkeys/")
        assertEquals("c-9", api.registrationOptions().ceremonyId)
        assertEquals("cred-1", api.verifyRegistration(PasskeyCeremonyResponse("c-9", JsonObject(emptyMap()))).credentialId)
        api.loginOptions("dana")
        val rejected = api.verifyLogin(PasskeyCeremonyResponse("c-9", JsonObject(emptyMap())))
        assertEquals(false, rejected.ok)
        assertEquals(
            listOf("/api/passkeys/register/options", "/api/passkeys/register/verify", "/api/passkeys/login/options", "/api/passkeys/login/verify"),
            requests.map { it.url }
        )
        assertEquals("""{"username":"dana"}""", requests[2].body)
    }

    @Test
    fun platformSupportDetectionDrivesTheOutcome() = runTest {
        if (platformPasskeyClient().isSupported()) {
            // A real browser (e.g. headless Chrome): the Level 3 JSON API is detected. Ceremonies need
            // an authenticator, so they are exercised by the Playwright suite instead.
            return@runTest
        }
        // The JVM and Node have no WebAuthn: flows report Unsupported without calling the server.
        assertEquals(PasskeyOutcome.Unsupported, PasskeyFlows(FakeApi()).signIn())
        assertEquals(false, platformPasskeyClient().isConditionalMediationAvailable())
    }
}

class PasskeyWireDefaultsTest {
    private val json = kotlinx.serialization.json.Json { encodeDefaults = false }

    @Test
    fun wireModelsRoundTripWithAndWithoutOptionalFields() {
        listOf(PasskeyLoginRequest(), PasskeyLoginRequest("dana")).forEach {
            assertEquals(it, json.decodeFromString(PasskeyLoginRequest.serializer(), json.encodeToString(PasskeyLoginRequest.serializer(), it)))
        }
        listOf(PasskeyVerification(ok = false), PasskeyVerification(true, "dana", "cred", "msg")).forEach {
            assertEquals(it, json.decodeFromString(PasskeyVerification.serializer(), json.encodeToString(PasskeyVerification.serializer(), it)))
        }
        val ceremony = PasskeyCeremony("c", JsonObject(emptyMap()))
        assertEquals(ceremony, json.decodeFromString(PasskeyCeremony.serializer(), json.encodeToString(PasskeyCeremony.serializer(), ceremony)))
        assertFailsWith<PasskeyError.Failed> { decodeBridgeEnvelope("""{"ok":true}""") }
        assertEquals("Error", assertFailsWith<PasskeyError.Failed> { decodeBridgeEnvelope("""{"ok":false}""") }.name)
    }
}

class PasskeyFlowsDefaultsTest {
    private class OkClient : PasskeyClient {
        override suspend fun isSupported() = true
        override suspend fun isConditionalMediationAvailable() = false
        override suspend fun create(optionsJson: String) = "{}"
        override suspend fun get(optionsJson: String, conditional: Boolean) = "{}"
    }

    private class Api(private val verdict: PasskeyVerification) : PasskeyServerApi {
        private val ceremony = PasskeyCeremony("c", JsonObject(emptyMap()))
        override suspend fun registrationOptions() = ceremony
        override suspend fun verifyRegistration(response: PasskeyCeremonyResponse) = verdict
        override suspend fun loginOptions(username: String?) = ceremony
        override suspend fun verifyLogin(response: PasskeyCeremonyResponse) = verdict
    }

    @Test
    fun rejectionsWithoutMessagesAndVerdictsWithoutNamesUseDefaults() = runTest {
        val rejected = PasskeyFlows(Api(PasskeyVerification(ok = false)), OkClient())
        assertEquals(PasskeyOutcome.Failed("The server rejected the passkey"), rejected.register())
        assertEquals(PasskeyOutcome.Failed("The server rejected the passkey"), rejected.signIn())
        val anonymous = PasskeyFlows(Api(PasskeyVerification(ok = true)), OkClient())
        assertEquals(PasskeyOutcome.Registered("", ""), anonymous.register())
        assertEquals(PasskeyOutcome.SignedIn("", ""), anonymous.signIn())
        val failing = PasskeyFlows(Api(PasskeyVerification(ok = true)), object : PasskeyClient by OkClient() {
            override suspend fun get(optionsJson: String, conditional: Boolean): String = throw PasskeyError.Security()
        })
        assertEquals(PasskeyOutcome.Failed("This site is not allowed to use passkeys for the requested domain"), failing.signIn())
    }
}
