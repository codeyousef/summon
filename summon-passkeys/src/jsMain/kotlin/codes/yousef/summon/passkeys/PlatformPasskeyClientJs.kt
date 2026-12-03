package codes.yousef.summon.passkeys

import kotlinx.coroutines.await
import kotlin.js.Promise

actual fun platformPasskeyClient(): PasskeyClient = BrowserPasskeyClient

/** WebAuthn Level 3 JSON ceremonies; errors come back in an envelope decoded in common code. */
private object BrowserPasskeyClient : PasskeyClient {
    override suspend fun isSupported(): Boolean = js(
        "typeof PublicKeyCredential !== 'undefined' && typeof PublicKeyCredential.parseCreationOptionsFromJSON === 'function' && typeof PublicKeyCredential.parseRequestOptionsFromJSON === 'function' && !!(navigator.credentials)"
    ) as Boolean

    override suspend fun isConditionalMediationAvailable(): Boolean {
        if (!isSupported()) return false
        val check: dynamic = js("(PublicKeyCredential.isConditionalMediationAvailable ? PublicKeyCredential.isConditionalMediationAvailable() : Promise.resolve(false))")
        return (check.unsafeCast<Promise<Boolean>>()).await()
    }

    override suspend fun create(optionsJson: String): String {
        val run: dynamic = js(
            """(function (options) {
                return navigator.credentials.create({ publicKey: PublicKeyCredential.parseCreationOptionsFromJSON(JSON.parse(options)) })
                    .then(function (c) { return JSON.stringify({ ok: true, value: JSON.stringify(c.toJSON()) }); },
                          function (e) { return JSON.stringify({ ok: false, name: (e && e.name) || 'Error', message: String((e && e.message) || e) }); });
            })"""
        )
        return decodeBridgeEnvelope((run(optionsJson).unsafeCast<Promise<String>>()).await())
    }

    override suspend fun get(optionsJson: String, conditional: Boolean): String {
        val run: dynamic = js(
            """(function (options, conditional) {
                var request = { publicKey: PublicKeyCredential.parseRequestOptionsFromJSON(JSON.parse(options)) };
                if (conditional) request.mediation = 'conditional';
                return navigator.credentials.get(request)
                    .then(function (c) { return JSON.stringify({ ok: true, value: JSON.stringify(c.toJSON()) }); },
                          function (e) { return JSON.stringify({ ok: false, name: (e && e.name) || 'Error', message: String((e && e.message) || e) }); });
            })"""
        )
        return decodeBridgeEnvelope((run(optionsJson, conditional).unsafeCast<Promise<String>>()).await())
    }
}
