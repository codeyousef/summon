package codes.yousef.summon.passkeys

import codes.yousef.summon.security.Credentials
import codes.yousef.summon.security.Permission
import codes.yousef.summon.security.Principal
import codes.yousef.summon.security.Role

/**
 * A completed passkey sign-in ceremony, as [Credentials] for an `AuthenticationProvider`.
 *
 * @property ceremonyId The ceremony being completed.
 * @property responseJson WebAuthn Level 3 JSON authentication response.
 */
data class PasskeyCredentials(val ceremonyId: String, val responseJson: String) : Credentials

/**
 * The user a passkey authenticated.
 *
 * @property id Stable user handle (base64url).
 * @property username Account name.
 * @property credentialId Passkey that was used (base64url).
 */
data class PasskeyPrincipal(
    override val id: String,
    val username: String,
    val credentialId: String,
    /** Roles the host application grants this user. */
    override val roles: Set<Role> = emptySet(),
    /** Permissions the host application grants this user. */
    override val permissions: Set<Permission> = emptySet(),
    /** Additional attributes. */
    override val attributes: Map<String, Any> = emptyMap()
) : Principal
