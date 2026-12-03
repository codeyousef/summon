package codes.yousef.summon.passkeys

import codes.yousef.summon.core.time.EpochClock
import com.yubico.webauthn.AssertionRequest
import com.yubico.webauthn.CredentialRepository
import com.yubico.webauthn.FinishAssertionOptions
import com.yubico.webauthn.FinishRegistrationOptions
import com.yubico.webauthn.RegisteredCredential
import com.yubico.webauthn.RelyingParty
import com.yubico.webauthn.StartAssertionOptions
import com.yubico.webauthn.StartRegistrationOptions
import com.yubico.webauthn.data.AuthenticatorSelectionCriteria
import com.yubico.webauthn.data.PublicKeyCredential
import com.yubico.webauthn.data.PublicKeyCredentialCreationOptions
import com.yubico.webauthn.data.PublicKeyCredentialDescriptor
import com.yubico.webauthn.data.RelyingPartyIdentity
import com.yubico.webauthn.data.ResidentKeyRequirement
import com.yubico.webauthn.data.UserIdentity
import com.yubico.webauthn.data.UserVerificationRequirement
import com.yubico.webauthn.exception.AssertionFailedException
import com.yubico.webauthn.exception.RegistrationFailedException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.util.Optional
import com.yubico.webauthn.data.ByteArray as WebAuthnBytes

/**
 * Relying-party settings.
 *
 * @property rpId Registrable domain the passkeys are bound to, e.g. `invoices.example.com`.
 * @property rpName Name shown in passkey prompts.
 * @property origins Exact web origins allowed to use the passkeys, e.g. `https://invoices.example.com`.
 * @property userVerification Whether the authenticator must verify the user (PIN or biometrics).
 * @property ceremonyTtlMillis How long a challenge stays valid.
 */
data class PasskeyConfig(
    val rpId: String,
    val rpName: String,
    val origins: Set<String>,
    val userVerification: UserVerificationRequirement = UserVerificationRequirement.REQUIRED,
    val ceremonyTtlMillis: Long = 5 * 60_000
) {
    init {
        require(rpId.isNotBlank() && origins.isNotEmpty()) { "rpId and at least one origin are required" }
    }
}

/** Why the server rejected a passkey ceremony. */
class PasskeyVerificationException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * A verified sign-in.
 *
 * @property username Account that signed in.
 * @property userHandle Its user handle.
 * @property credentialId Passkey used.
 * @property userVerified Whether the authenticator verified the user.
 */
data class AuthenticatedPasskey(
    val username: String,
    val userHandle: String,
    val credentialId: String,
    val userVerified: Boolean
) {
    /** This sign-in as a Summon security principal. */
    fun toPrincipal(): PasskeyPrincipal = PasskeyPrincipal(id = userHandle, username = username, credentialId = credentialId)
}

/**
 * Server side of passkeys. WebAuthn verification (origin, RP ID, challenge, user presence and
 * verification, signature, and signature counter) is delegated to Yubico's
 * `webauthn-server-core`; this class owns the ceremony lifecycle and storage.
 *
 * @param config Relying-party settings.
 * @param credentials Passkey storage.
 * @param ceremonies Pending-challenge storage.
 * @param clock Time source for expiry.
 */
class PasskeyRelyingParty(
    private val config: PasskeyConfig,
    private val credentials: PasskeyCredentialStore = InMemoryPasskeyCredentialStore(),
    private val ceremonies: CeremonyStore = InMemoryCeremonyStore(),
    private val clock: EpochClock = EpochClock.System
) {
    private val relyingParty: RelyingParty = RelyingParty.builder()
        .identity(RelyingPartyIdentity.builder().id(config.rpId).name(config.rpName).build())
        .credentialRepository(StoreBackedRepository(credentials))
        .origins(config.origins)
        .build()

    /** Starts registering a passkey for [user]; returns the ceremony to send to the browser. */
    fun startRegistration(user: PasskeyUser): PasskeyCeremony {
        val request = relyingParty.startRegistration(
            StartRegistrationOptions.builder()
                .user(
                    UserIdentity.builder()
                        .name(user.username)
                        .displayName(user.displayName)
                        .id(WebAuthnBytes.fromBase64Url(user.userHandle))
                        .build()
                )
                .authenticatorSelection(
                    AuthenticatorSelectionCriteria.builder()
                        .residentKey(ResidentKeyRequirement.REQUIRED)
                        .userVerification(config.userVerification)
                        .build()
                )
                .build()
        )
        return remember(CeremonyKind.REGISTRATION, request.toJson(), user.userHandle, request.toCredentialsCreateJson())
    }

    /**
     * Verifies the browser's registration [responseJson] for [ceremonyId], started by [user], and
     * stores the new passkey.
     *
     * @throws PasskeyVerificationException when verification fails.
     */
    fun finishRegistration(user: PasskeyUser, ceremonyId: String, responseJson: String): StoredPasskey {
        val pending = consume(ceremonyId, CeremonyKind.REGISTRATION)
        if (pending.userHandle != user.userHandle) throw PasskeyVerificationException("This registration was started by another user")
        val request = PublicKeyCredentialCreationOptions.fromJson(pending.requestJson)
        val result = try {
            relyingParty.finishRegistration(
                FinishRegistrationOptions.builder()
                    .request(request)
                    .response(PublicKeyCredential.parseRegistrationResponseJson(responseJson))
                    .build()
            )
        } catch (error: RegistrationFailedException) {
            throw PasskeyVerificationException("The passkey could not be verified", error)
        } catch (error: java.io.IOException) {
            throw PasskeyVerificationException("Malformed passkey response", error)
        }
        val passkey = StoredPasskey(
            credentialId = result.keyId.id.base64Url,
            userHandle = user.userHandle,
            username = user.username,
            publicKeyCose = result.publicKeyCose.base64Url,
            signCount = result.signatureCount,
            createdAtMillis = clock.nowMillis()
        )
        credentials.save(passkey)
        return passkey
    }

    /** Starts a sign-in; without [username] any discoverable passkey for this site may be used. */
    fun startAuthentication(username: String? = null): PasskeyCeremony {
        val request = relyingParty.startAssertion(
            StartAssertionOptions.builder()
                .username(Optional.ofNullable(username))
                .userVerification(config.userVerification)
                .build()
        )
        return remember(CeremonyKind.AUTHENTICATION, request.toJson(), null, request.toCredentialsGetJson())
    }

    /**
     * Verifies the browser's authentication [responseJson] for [ceremonyId].
     *
     * @throws PasskeyVerificationException when verification fails.
     */
    fun finishAuthentication(ceremonyId: String, responseJson: String): AuthenticatedPasskey {
        val pending = consume(ceremonyId, CeremonyKind.AUTHENTICATION)
        val result = try {
            relyingParty.finishAssertion(
                FinishAssertionOptions.builder()
                    .request(AssertionRequest.fromJson(pending.requestJson))
                    .response(PublicKeyCredential.parseAssertionResponseJson(responseJson))
                    .build()
            )
        } catch (error: AssertionFailedException) {
            throw PasskeyVerificationException("The passkey could not be verified", error)
        } catch (error: java.io.IOException) {
            throw PasskeyVerificationException("Malformed passkey response", error)
        }
        if (!result.isSuccess) throw PasskeyVerificationException("The passkey could not be verified")
        val credentialId = result.credential.credentialId.base64Url
        credentials.updateSignCount(credentialId, result.signatureCount)
        return AuthenticatedPasskey(
            username = result.username,
            userHandle = result.credential.userHandle.base64Url,
            credentialId = credentialId,
            userVerified = result.isUserVerified
        )
    }

    private fun remember(kind: CeremonyKind, requestJson: String, userHandle: String?, browserJson: String): PasskeyCeremony {
        val id = randomBase64Url(24)
        ceremonies.put(id, PendingCeremony(kind, requestJson, userHandle, clock.nowMillis() + config.ceremonyTtlMillis))
        val publicKey = PasskeyWire.json.parseToJsonElement(browserJson).jsonObject.getValue("publicKey") as JsonObject
        return PasskeyCeremony(id, publicKey)
    }

    private fun consume(id: String, kind: CeremonyKind): PendingCeremony {
        val pending = ceremonies.consume(id) ?: throw PasskeyVerificationException("This passkey request expired; please try again")
        if (pending.kind != kind) throw PasskeyVerificationException("Unexpected passkey ceremony")
        return pending
    }
}

/** Adapts [PasskeyCredentialStore] to Yubico's lookup interface. */
private class StoreBackedRepository(private val store: PasskeyCredentialStore) : CredentialRepository {
    override fun getCredentialIdsForUsername(username: String): Set<PublicKeyCredentialDescriptor> =
        store.findByUsername(username).map {
            PublicKeyCredentialDescriptor.builder().id(WebAuthnBytes.fromBase64Url(it.credentialId)).build()
        }.toSet()

    override fun getUserHandleForUsername(username: String): Optional<WebAuthnBytes> =
        Optional.ofNullable(store.userHandleFor(username)?.let(WebAuthnBytes::fromBase64Url))

    override fun getUsernameForUserHandle(userHandle: WebAuthnBytes): Optional<String> =
        Optional.ofNullable(store.usernameFor(userHandle.base64Url))

    override fun lookup(credentialId: WebAuthnBytes, userHandle: WebAuthnBytes): Optional<RegisteredCredential> =
        Optional.ofNullable(store.findByCredentialId(credentialId.base64Url)?.takeIf { it.userHandle == userHandle.base64Url }?.toRegistered())

    override fun lookupAll(credentialId: WebAuthnBytes): Set<RegisteredCredential> =
        setOfNotNull(store.findByCredentialId(credentialId.base64Url)?.toRegistered())

    private fun StoredPasskey.toRegistered(): RegisteredCredential = RegisteredCredential.builder()
        .credentialId(WebAuthnBytes.fromBase64Url(credentialId))
        .userHandle(WebAuthnBytes.fromBase64Url(userHandle))
        .publicKeyCose(WebAuthnBytes.fromBase64Url(publicKeyCose))
        .signatureCount(signCount)
        .build()
}
