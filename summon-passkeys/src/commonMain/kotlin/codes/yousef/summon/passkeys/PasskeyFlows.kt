package codes.yousef.summon.passkeys

import kotlinx.coroutines.CancellationException

/** Result of a register or sign-in flow. */
sealed interface PasskeyOutcome {
    /** A passkey was created and verified. */
    data class Registered(
        /** Account that owns the passkey. */
        val username: String,
        /** The new passkey's id. */
        val credentialId: String
    ) : PasskeyOutcome

    /** The server verified the passkey and signed the user in. */
    data class SignedIn(
        /** Account that signed in. */
        val username: String,
        /** The passkey that was used. */
        val credentialId: String
    ) : PasskeyOutcome

    /** The user cancelled, or no passkey was available. */
    data object Cancelled : PasskeyOutcome

    /** The browser cannot use passkeys. */
    data object Unsupported : PasskeyOutcome

    /** The flow failed; [message] is safe to show. */
    data class Failed(
        /** Reason, safe to show to the user. */
        val message: String
    ) : PasskeyOutcome
}

/**
 * Runs passkey ceremonies end to end: fetch options from the server, run the browser ceremony,
 * and send the response back for verification.
 *
 * @param api Server endpoints.
 * @param client Browser WebAuthn client.
 */
class PasskeyFlows(
    private val api: PasskeyServerApi,
    private val client: PasskeyClient = platformPasskeyClient()
) {
    /** Registers a passkey for the signed-in user. */
    suspend fun register(): PasskeyOutcome = run {
        val ceremony = api.registrationOptions()
        val credential = client.create(ceremony.publicKey.toString())
        val verdict = api.verifyRegistration(response(ceremony, credential))
        if (verdict.ok) PasskeyOutcome.Registered(verdict.username.orEmpty(), verdict.credentialId.orEmpty())
        else PasskeyOutcome.Failed(verdict.message ?: "The server rejected the passkey")
    }

    /**
     * Signs in with a passkey. Without a [username] the browser offers every passkey for this
     * site; with [conditional] it waits for the user to pick one from autofill.
     */
    suspend fun signIn(username: String? = null, conditional: Boolean = false): PasskeyOutcome = run {
        val ceremony = api.loginOptions(username)
        val credential = client.get(ceremony.publicKey.toString(), conditional)
        val verdict = api.verifyLogin(response(ceremony, credential))
        if (verdict.ok) PasskeyOutcome.SignedIn(verdict.username.orEmpty(), verdict.credentialId.orEmpty())
        else PasskeyOutcome.Failed(verdict.message ?: "The server rejected the passkey")
    }

    private fun response(ceremony: PasskeyCeremony, credential: String) = PasskeyCeremonyResponse(
        ceremony.ceremonyId,
        PasskeyWire.json.parseToJsonElement(credential) as kotlinx.serialization.json.JsonObject
    )

    private suspend fun run(block: suspend () -> PasskeyOutcome): PasskeyOutcome {
        if (!client.isSupported()) return PasskeyOutcome.Unsupported
        return try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (_: PasskeyError.Cancelled) {
            PasskeyOutcome.Cancelled
        } catch (_: PasskeyError.NotSupported) {
            PasskeyOutcome.Unsupported
        } catch (error: PasskeyError) {
            PasskeyOutcome.Failed(error.message ?: "Passkey request failed")
        } catch (_: Throwable) {
            PasskeyOutcome.Failed("Could not reach the sign-in service")
        }
    }
}
