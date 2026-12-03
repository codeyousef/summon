@file:OptIn(ExperimentalWasmJsInterop::class)

package codes.yousef.summon.passkeys

import kotlinx.coroutines.await
import kotlin.js.Promise

actual fun platformPasskeyClient(): PasskeyClient = BrowserPasskeyClient

/** WebAuthn Level 3 JSON ceremonies; errors come back in an envelope decoded in common code. */
private object BrowserPasskeyClient : PasskeyClient {
    override suspend fun isSupported(): Boolean = passkeysSupported()

    override suspend fun isConditionalMediationAvailable(): Boolean =
        isSupported() && conditionalMediationAvailable().await<JsBoolean>().toBoolean()

    override suspend fun create(optionsJson: String): String =
        decodeBridgeEnvelope(createPasskey(optionsJson).await<JsString>().toString())

    override suspend fun get(optionsJson: String, conditional: Boolean): String =
        decodeBridgeEnvelope(getPasskey(optionsJson, conditional).await<JsString>().toString())
}

private fun passkeysSupported(): Boolean = js(
    "typeof PublicKeyCredential !== 'undefined' && typeof PublicKeyCredential.parseCreationOptionsFromJSON === 'function' && typeof PublicKeyCredential.parseRequestOptionsFromJSON === 'function' && !!(navigator.credentials)"
)

private fun conditionalMediationAvailable(): Promise<JsBoolean> = js(
    "(PublicKeyCredential.isConditionalMediationAvailable ? PublicKeyCredential.isConditionalMediationAvailable() : Promise.resolve(false))"
)

private fun createPasskey(options: String): Promise<JsString> = js(
    """navigator.credentials.create({ publicKey: PublicKeyCredential.parseCreationOptionsFromJSON(JSON.parse(options)) })
        .then((c) => JSON.stringify({ ok: true, value: JSON.stringify(c.toJSON()) }),
              (e) => JSON.stringify({ ok: false, name: (e && e.name) || 'Error', message: String((e && e.message) || e) }))"""
)

private fun getPasskey(options: String, conditional: Boolean): Promise<JsString> = js(
    """navigator.credentials.get(Object.assign(
            { publicKey: PublicKeyCredential.parseRequestOptionsFromJSON(JSON.parse(options)) },
            conditional ? { mediation: 'conditional' } : {}))
        .then((c) => JSON.stringify({ ok: true, value: JSON.stringify(c.toJSON()) }),
              (e) => JSON.stringify({ ok: false, name: (e && e.name) || 'Error', message: String((e && e.message) || e) }))"""
)
