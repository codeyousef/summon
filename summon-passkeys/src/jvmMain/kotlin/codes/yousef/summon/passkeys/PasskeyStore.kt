package codes.yousef.summon.passkeys

import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * An account that can own passkeys.
 *
 * @property userHandle Stable, opaque WebAuthn user handle (base64url, no personal data).
 * @property username Account name shown in the passkey picker.
 * @property displayName Human-friendly name shown in the passkey picker.
 */
data class PasskeyUser(val userHandle: String, val username: String, val displayName: String = username) {
    /** Factories for [PasskeyUser]. */
    companion object {
        /** Generates a random 32-byte user handle for a new account. */
        fun newUserHandle(): String = randomBase64Url(32)
    }
}

/**
 * A registered passkey.
 *
 * @property credentialId Credential id (base64url).
 * @property userHandle Owner's user handle (base64url).
 * @property username Owner's account name.
 * @property publicKeyCose COSE-encoded public key (base64url).
 * @property signCount Last seen signature counter.
 * @property createdAtMillis Registration time.
 */
data class StoredPasskey(
    val credentialId: String,
    val userHandle: String,
    val username: String,
    val publicKeyCose: String,
    val signCount: Long,
    val createdAtMillis: Long
)

/** Persistence for registered passkeys; implement it over your database. */
interface PasskeyCredentialStore {
    /** Saves a newly registered [passkey]. */
    fun save(passkey: StoredPasskey)

    /** The passkey with [credentialId], or null. */
    fun findByCredentialId(credentialId: String): StoredPasskey?

    /** All passkeys of [username]. */
    fun findByUsername(username: String): List<StoredPasskey>

    /** All passkeys of the user with [userHandle]. */
    fun findByUserHandle(userHandle: String): List<StoredPasskey>

    /** Records the latest signature counter of [credentialId]. */
    fun updateSignCount(credentialId: String, signCount: Long)

    /** The user handle registered for [username], if the user has passkeys. */
    fun userHandleFor(username: String): String? = findByUsername(username).firstOrNull()?.userHandle

    /** The username of the user with [userHandle], if known. */
    fun usernameFor(userHandle: String): String? = findByUserHandle(userHandle).firstOrNull()?.username
}

/** Thread-safe in-memory store: the default for development and tests. */
class InMemoryPasskeyCredentialStore : PasskeyCredentialStore {
    private val passkeys = ConcurrentHashMap<String, StoredPasskey>()

    override fun save(passkey: StoredPasskey) {
        passkeys[passkey.credentialId] = passkey
    }

    override fun findByCredentialId(credentialId: String): StoredPasskey? = passkeys[credentialId]

    override fun findByUsername(username: String): List<StoredPasskey> = passkeys.values.filter { it.username == username }

    override fun findByUserHandle(userHandle: String): List<StoredPasskey> = passkeys.values.filter { it.userHandle == userHandle }

    override fun updateSignCount(credentialId: String, signCount: Long) {
        passkeys.computeIfPresent(credentialId) { _, passkey -> passkey.copy(signCount = signCount) }
    }
}

private val random = SecureRandom()

internal fun randomBase64Url(bytes: Int): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(bytes).also(random::nextBytes))
