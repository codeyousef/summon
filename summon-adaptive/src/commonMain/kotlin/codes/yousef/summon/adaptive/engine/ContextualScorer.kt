package codes.yousef.summon.adaptive.engine

import codes.yousef.summon.adaptive.behavior.ActionEvent
import codes.yousef.summon.adaptive.behavior.AdaptiveContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Tuning for [ContextualScorer].
 *
 * @property halfLifeMillis Age at which a click counts half as much.
 * @property contextMatchWeight Extra weight for clicks made in exactly the current context.
 * @property routeMatchWeight Extra weight for clicks made on the current route.
 * @property timeOfDayWeight Extra weight for clicks made near the current hour of day.
 * @property timeOfDayWindowHours Hours either side of now that count as "near".
 * @property explorationBonus Score given to a brand-new item, decaying to zero.
 * @property explorationWindowMillis How long new items receive a bonus.
 */
data class ScoringConfig(
    val halfLifeMillis: Long = 7 * DAY_MILLIS,
    val contextMatchWeight: Double = 1.0,
    val routeMatchWeight: Double = 0.5,
    val timeOfDayWeight: Double = 0.25,
    val timeOfDayWindowHours: Int = 2,
    val explorationBonus: Double = 0.5,
    val explorationWindowMillis: Long = 3 * DAY_MILLIS
) {
    init {
        require(halfLifeMillis > 0) { "halfLifeMillis must be positive" }
        require(timeOfDayWindowHours in 0..12) { "timeOfDayWindowHours must be 0..12" }
        require(explorationBonus >= 0 && explorationWindowMillis >= 0) { "Exploration settings cannot be negative" }
    }
}

internal const val DAY_MILLIS: Long = 24 * 60 * 60 * 1000L

/**
 * Deterministic usage score: exponentially decayed click frequency, boosted for clicks made in
 * the current context (route, attributes, time of day), plus a small bounded bonus for items that
 * shipped recently. Pure function of its inputs; no model inference.
 */
class ContextualScorer(
    private val config: ScoringConfig = ScoringConfig(),
    private val timeZone: TimeZone = TimeZone.currentSystemDefault()
) {
    private val decayRate = ln(2.0) / config.halfLifeMillis

    /**
     * Scores every item in [itemIds] given [events] (any order), the current [context], and the
     * time each item was first offered.
     */
    fun score(
        itemIds: Collection<String>,
        events: List<ActionEvent>,
        context: AdaptiveContext,
        nowMillis: Long,
        firstSeenMillis: Map<String, Long>
    ): Map<String, Double> {
        val wanted = itemIds.toSet()
        val contextHash = context.contextHash
        val routeHash = context.routeHash
        val currentHour = hourOf(nowMillis)
        val totals = HashMap<String, Double>()
        events.forEach { event ->
            if (event.itemId !in wanted) return@forEach
            val age = (nowMillis - event.timestampMillis).coerceAtLeast(0)
            var weight = 1.0
            if (event.contextHash == contextHash) weight += config.contextMatchWeight
            else if (event.routeHash == routeHash) weight += config.routeMatchWeight
            if (hourDistance(hourOf(event.timestampMillis), currentHour) <= config.timeOfDayWindowHours) {
                weight += config.timeOfDayWeight
            }
            totals[event.itemId] = (totals[event.itemId] ?: 0.0) + weight * exp(-decayRate * age)
        }
        return wanted.associateWith { id -> (totals[id] ?: 0.0) + explorationBonus(firstSeenMillis[id], nowMillis) }
    }

    private fun explorationBonus(firstSeen: Long?, now: Long): Double {
        if (firstSeen == null || config.explorationWindowMillis == 0L) return 0.0
        val age = (now - firstSeen).coerceAtLeast(0)
        if (age >= config.explorationWindowMillis) return 0.0
        return config.explorationBonus * (1.0 - age.toDouble() / config.explorationWindowMillis)
    }

    @OptIn(ExperimentalTime::class)
    private fun hourOf(epochMillis: Long): Int = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(timeZone).hour

    private fun hourDistance(a: Int, b: Int): Int = min(abs(a - b), 24 - abs(a - b))
}
