package codes.yousef.summon.passkeys

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * A test authenticator producing genuine WebAuthn registration and authentication responses:
 * a P-256 key, `none` attestation, CBOR attestation objects, and ES256 assertions.
 */
class SoftwareAuthenticator(
    private val origin: String,
    private val rpId: String,
    private val userVerified: Boolean = true
) {
    private val keyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    val credentialId: ByteArray = ByteArray(16).also(SecureRandom()::nextBytes)
    private var userHandle: ByteArray? = null
    var signCount = 0L

    /** Responds to creation options from a [PasskeyCeremony]. */
    fun register(publicKey: JsonObject, origin: String = this.origin): String {
        userHandle = b64d(publicKey.getValue("user").jsonObject.getValue("id").jsonPrimitive.content)
        val clientData = clientData("webauthn.create", publicKey.challenge(), origin)
        val authData = authenticatorData(attested = true)
        val attestation = Cbor.map("fmt" to Cbor.text("none"), "attStmt" to Cbor.map(), "authData" to Cbor.bytes(authData))
        return buildJsonObject {
            put("id", b64(credentialId))
            put("rawId", b64(credentialId))
            put("type", "public-key")
            put("response", buildJsonObject {
                put("clientDataJSON", b64(clientData))
                put("attestationObject", b64(attestation))
                put("transports", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("internal")) })
            })
            put("clientExtensionResults", buildJsonObject { })
        }.toString()
    }

    /** Responds to request options, signing with the registered key. */
    fun authenticate(publicKey: JsonObject, tamper: Boolean = false, origin: String = this.origin): String {
        signCount += 1
        val clientData = clientData("webauthn.get", publicKey.challenge(), origin)
        val authData = authenticatorData(attested = false)
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(keyPair.private)
            update(authData + sha256(clientData))
            sign()
        }
        if (tamper) signature[signature.size - 1] = (signature.last().toInt() xor 0x01).toByte()
        return buildJsonObject {
            put("id", b64(credentialId))
            put("rawId", b64(credentialId))
            put("type", "public-key")
            put("response", buildJsonObject {
                put("clientDataJSON", b64(clientData))
                put("authenticatorData", b64(authData))
                put("signature", b64(signature))
                userHandle?.let { put("userHandle", b64(it)) }
            })
            put("clientExtensionResults", buildJsonObject { })
        }.toString()
    }

    private fun authenticatorData(attested: Boolean): ByteArray = ByteArrayOutputStream().apply {
        write(sha256(rpId.toByteArray()))
        var flags = 0x01 // user present
        if (userVerified) flags = flags or 0x04
        if (attested) flags = flags or 0x40
        write(flags)
        write(byteArrayOf((signCount shr 24).toByte(), (signCount shr 16).toByte(), (signCount shr 8).toByte(), signCount.toByte()))
        if (attested) {
            write(ByteArray(16)) // AAGUID
            write(byteArrayOf((credentialId.size shr 8).toByte(), credentialId.size.toByte()))
            write(credentialId)
            write(coseKey())
        }
    }.toByteArray()

    private fun coseKey(): ByteArray {
        val point = (keyPair.public as ECPublicKey).w
        return Cbor.intMap(
            1 to Cbor.int(2), 3 to Cbor.int(-7), -1 to Cbor.int(1),
            -2 to Cbor.bytes(fixed32(point.affineX.toByteArray())), -3 to Cbor.bytes(fixed32(point.affineY.toByteArray()))
        )
    }

    private fun clientData(type: String, challenge: String, origin: String) =
        """{"type":"$type","challenge":"$challenge","origin":"$origin","crossOrigin":false}""".toByteArray()

    private fun JsonObject.challenge() = getValue("challenge").jsonPrimitive.content

    private fun fixed32(bytes: ByteArray): ByteArray = when {
        bytes.size == 32 -> bytes
        bytes.size > 32 -> bytes.copyOfRange(bytes.size - 32, bytes.size)
        else -> ByteArray(32 - bytes.size) + bytes
    }

    companion object {
        fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
        fun b64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        fun b64d(text: String): ByteArray = Base64.getUrlDecoder().decode(text)
    }
}

/** Just enough CBOR (RFC 8949) for attestation objects and COSE keys. */
private object Cbor {
    fun head(major: Int, value: Long): ByteArray = when {
        value < 24 -> byteArrayOf(((major shl 5) or value.toInt()).toByte())
        value < 256 -> byteArrayOf(((major shl 5) or 24).toByte(), value.toByte())
        else -> byteArrayOf(((major shl 5) or 25).toByte(), (value shr 8).toByte(), value.toByte())
    }
    fun int(value: Int): ByteArray = if (value >= 0) head(0, value.toLong()) else head(1, (-1 - value).toLong())
    fun bytes(value: ByteArray): ByteArray = head(2, value.size.toLong()) + value
    fun text(value: String): ByteArray = value.toByteArray().let { head(3, it.size.toLong()) + it }
    fun map(vararg entries: Pair<String, ByteArray>): ByteArray =
        entries.fold(head(5, entries.size.toLong())) { acc, (key, value) -> acc + text(key) + value }
    fun intMap(vararg entries: Pair<Int, ByteArray>): ByteArray =
        entries.fold(head(5, entries.size.toLong())) { acc, (key, value) -> acc + int(key) + value }
}
