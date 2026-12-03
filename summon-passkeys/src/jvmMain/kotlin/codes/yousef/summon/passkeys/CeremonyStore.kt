package codes.yousef.summon.passkeys

import codes.yousef.summon.core.time.EpochClock
import java.util.concurrent.ConcurrentHashMap

/** Kind of ceremony a challenge belongs to. */
enum class CeremonyKind { REGISTRATION, AUTHENTICATION }

/**
 * A pending ceremony.
 *
 * @property kind Registration or authentication.
 * @property requestJson Serialized server-side request (holds the challenge).
 * @property userHandle For registration, the user who started it.
 * @property expiresAtMillis Expiry time.
 */
data class PendingCeremony(
    val kind: CeremonyKind,
    val requestJson: String,
    val userHandle: String?,
    val expiresAtMillis: Long
)

/**
 * Holds pending challenges. Each ceremony can be consumed exactly once and expires after its
 * time-to-live, which defeats replays. Implement it over shared storage (e.g. Redis) when the
 * server runs on several nodes.
 */
interface CeremonyStore {
    /** Stores [ceremony] under [id]. */
    fun put(id: String, ceremony: PendingCeremony)

    /** Removes and returns the ceremony [id] if it exists and has not expired. */
    fun consume(id: String): PendingCeremony?
}

/** Single-node [CeremonyStore]. */
class InMemoryCeremonyStore(private val clock: EpochClock = EpochClock.System) : CeremonyStore {
    private val ceremonies = ConcurrentHashMap<String, PendingCeremony>()

    override fun put(id: String, ceremony: PendingCeremony) {
        val now = clock.nowMillis()
        ceremonies.values.removeIf { it.expiresAtMillis <= now }
        ceremonies[id] = ceremony
    }

    override fun consume(id: String): PendingCeremony? =
        ceremonies.remove(id)?.takeIf { it.expiresAtMillis > clock.nowMillis() }
}
