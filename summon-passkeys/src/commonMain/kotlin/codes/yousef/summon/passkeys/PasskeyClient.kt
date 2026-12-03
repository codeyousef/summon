package codes.yousef.summon.passkeys

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Why a passkey ceremony did not complete in the browser. */
sealed class PasskeyError(message: String) : Exception(message) {
    /** The browser has no WebAuthn Level 3 support. */
    class NotSupported : PasskeyError("Passkeys are not supported in this browser")

    /** The user dismissed the prompt, it timed out, or no matching passkey exists. */
    class Cancelled : PasskeyError("The passkey request was cancelled")

    /** A passkey for this account already exists on this authenticator. */
    class AlreadyRegistered : PasskeyError("A passkey for this account already exists on this device")

    /** The page's origin is not allowed to use this relying party ID. */
    class Security : PasskeyError("This site is not allowed to use passkeys for the requested domain")

    /** Any other browser failure, with the DOMException [name]. */
    class Failed(
        /** The DOMException name, e.g. `ConstraintError`. */
        val name: String,
        detail: String
    ) : PasskeyError("Passkey request failed ($name): $detail")
}

/**
 * Browser side of WebAuthn. Options and responses are WebAuthn Level 3 JSON (the format of
 * `PublicKeyCredential.parseCreationOptionsFromJSON` and `PublicKeyCredential.toJSON()`), which is
 * also what the server library reads and writes.
 */
interface PasskeyClient {
    /** True if the browser supports passkeys with the JSON ceremony API. */
    suspend fun isSupported(): Boolean

    /** True if passkeys can be offered through autofill (conditional mediation). */
    suspend fun isConditionalMediationAvailable(): Boolean

    /** Creates a passkey from creation [optionsJson]; returns the registration response JSON. */
    suspend fun create(optionsJson: String): String

    /** Signs in with request [optionsJson]; returns the authentication response JSON. */
    suspend fun get(optionsJson: String, conditional: Boolean = false): String
}

/** The browser's WebAuthn client on JS and WASM; a client that reports no support on the JVM. */
expect fun platformPasskeyClient(): PasskeyClient

/**
 * Decodes the JSON envelope the browser bridges return, `{"ok":true,"value":"…"}` or
 * `{"ok":false,"name":"NotAllowedError","message":"…"}`, mapping DOMException names to [PasskeyError].
 */
internal fun decodeBridgeEnvelope(envelope: String): String {
    val json = runCatching { Json.parseToJsonElement(envelope) as JsonObject }.getOrNull()
        ?: throw PasskeyError.Failed("ProtocolError", "Malformed browser response")
    if (json["ok"]?.jsonPrimitive?.booleanOrNull == true) {
        return json["value"]?.jsonPrimitive?.content ?: throw PasskeyError.Failed("ProtocolError", "Missing value")
    }
    val name = json["name"]?.jsonPrimitive?.content ?: "Error"
    val message = json["message"]?.jsonPrimitive?.content.orEmpty()
    throw when (name) {
        "NotAllowedError", "AbortError" -> PasskeyError.Cancelled()
        "InvalidStateError" -> PasskeyError.AlreadyRegistered()
        "SecurityError" -> PasskeyError.Security()
        "NotSupportedError" -> PasskeyError.NotSupported()
        else -> PasskeyError.Failed(name, message)
    }
}
