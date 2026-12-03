package codes.yousef.summon.adaptive.engine

import codes.yousef.summon.adaptive.behavior.ActionEvent
import codes.yousef.summon.adaptive.behavior.AdaptiveContext
import codes.yousef.summon.adaptive.behavior.AdaptivePersistence
import codes.yousef.summon.adaptive.behavior.AdaptivePreferences
import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.behavior.BehaviorLog
import codes.yousef.summon.adaptive.behavior.InMemoryAdaptivePersistence
import codes.yousef.summon.adaptive.behavior.PersistedAdaptiveState
import codes.yousef.summon.adaptive.compiler.CompileRequest
import codes.yousef.summon.adaptive.hydration.AdaptiveHydrationState
import codes.yousef.summon.adaptive.model.MacroStep
import codes.yousef.summon.adaptive.model.ActionRegistry
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.model.MacroSpec
import codes.yousef.summon.adaptive.model.MacroValidator
import codes.yousef.summon.adaptive.model.MacroViolation
import codes.yousef.summon.core.time.EpochClock
import codes.yousef.summon.state.MutableState
import codes.yousef.summon.state.State
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

/**
 * Coordinates the adaptive UI for one user: ranks slot items, keeps layouts stable, logs clicks,
 * runs actions and macros, detects routines, and persists everything. Each concern is delegated
 * to its own component; this class only wires them together. All decisions are deterministic
 * Kotlin with no model inference.
 *
 * @param registry Actions the application exposes.
 * @param scope Tenant and user whose behavior is stored.
 * @param persistence Durable storage.
 * @param clock Time source.
 * @param coroutineScope Scope for background saves.
 * @param scorer Usage scoring.
 * @param guard Layout stability.
 * @param detector Routine detection.
 * @param maxMacroSteps Step cap enforced on every macro.
 * @param logCapacity Retained behavior events.
 * @param saveDebounceMillis Delay that coalesces bursts of changes into one save.
 */
class AdaptiveEngine(
    val registry: ActionRegistry,
    val scope: AdaptiveScope,
    private val persistence: AdaptivePersistence = InMemoryAdaptivePersistence(),
    private val clock: EpochClock = EpochClock.System,
    private val coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val scorer: ContextualScorer = ContextualScorer(),
    private val guard: StabilityGuard = StabilityGuard(),
    private val detector: RoutineDetector = RoutineDetector(),
    maxMacroSteps: Int = 10,
    logCapacity: Int = BehaviorLog.DEFAULT_CAPACITY,
    private val saveDebounceMillis: Long = 250
) {
    /** Validator applied to every macro this engine saves or runs. */
    val validator: MacroValidator = MacroValidator(registry, maxMacroSteps)

    private val runner = MacroRunner(registry, validator)
    private val log = BehaviorLog(logCapacity)
    private var preferences = AdaptivePreferences()
    private var navigationEpoch = 0L
    private val revisionState: MutableState<Long> = mutableStateOf(0L)
    private var pendingSave: Job? = null
    private val removedMacroIds = mutableSetOf<String>()

    /** Changes whenever layouts may change; composables read it to recompose. */
    val revision: State<Long> get() = revisionState

    /** Loads persisted state, keeping anything already hydrated from the server. */
    suspend fun restore() {
        val stored = persistence.load(scope) ?: return
        log.replaceWith((stored.events + log.events()).distinct().sortedBy { it.timestampMillis })
        val local = stored.preferences
        preferences = preferences.copy(
            pinned = local.pinned + preferences.pinned,
            hidden = local.hidden + preferences.hidden,
            macros = (preferences.macros + local.macros).distinctBy { it.id }.filter { it.id !in removedMacroIds },
            dismissedRoutines = local.dismissedRoutines + preferences.dismissedRoutines,
            firstSeenMillis = local.firstSeenMillis + preferences.firstSeenMillis
        )
        changed(save = false)
    }

    /**
     * Arranges [slotId]: merges the slot's saved macros with [candidates], drops anything the
     * user may not run, ranks by usage in [context], and applies hysteresis.
     */
    fun layout(
        slotId: String,
        candidates: List<String>,
        context: AdaptiveContext,
        maxVisible: Int,
        permissions: AdaptivePermissions
    ): SlotLayout {
        revisionState.value
        val now = clock.nowMillis()
        val items = permittedItems(slotId, candidates, permissions)
        recordFirstSeen(items, now)
        val scores = scorer.score(items, log.events(), context, now, preferences.firstSeenMillis)
        return guard.arrange(
            slotId = slotId,
            scores = scores,
            maxVisible = maxVisible,
            pinned = preferences.pinned[slotId].orEmpty(),
            hidden = preferences.hidden[slotId].orEmpty(),
            nowMillis = now,
            navigationEpoch = navigationEpoch
        )
    }

    /** Display label of an action or macro item, or null if unknown. */
    fun label(itemId: String): String? =
        registry[itemId]?.descriptor?.label ?: preferences.macros.firstOrNull { it.itemId == itemId }?.label

    /**
     * Logs a click on [itemId] in [slotId] and runs it (an action with [params], or a macro).
     */
    suspend fun execute(
        itemId: String,
        slotId: String,
        context: AdaptiveContext,
        permissions: AdaptivePermissions,
        params: Map<String, JsonPrimitive> = emptyMap()
    ): RunResult {
        log.append(ActionEvent(itemId, slotId, context.contextHash, context.routeHash, clock.nowMillis(), params))
        changed()
        val macro = preferences.macros.firstOrNull { it.itemId == itemId }
        return if (macro != null) runner.run(macro, permissions) else runner.runAction(itemId, params, slotId, permissions)
    }

    /** True if [itemId] is pinned in [slotId]. */
    fun isPinned(slotId: String, itemId: String): Boolean = itemId in preferences.pinned[slotId].orEmpty()

    /** Pins [itemId] to the end of [slotId]'s pinned items. */
    fun pin(slotId: String, itemId: String) = updatePins(slotId) { if (itemId in it) it else it + itemId }

    /** Unpins [itemId] from [slotId]. */
    fun unpin(slotId: String, itemId: String) = updatePins(slotId) { it - itemId }

    /** Replaces [slotId]'s pinned items with [order]. */
    fun reorderPins(slotId: String, order: List<String>) = updatePins(slotId) { order.distinct() }

    /** Forces [itemId] into [slotId]'s overflow. */
    fun hide(slotId: String, itemId: String) = updateHidden(slotId) { it + itemId }

    /** Lets [itemId] compete for a visible position again. */
    fun unhide(slotId: String, itemId: String) = updateHidden(slotId) { it - itemId }

    /** Saved macros, optionally only those of [slotId]. */
    fun macros(slotId: String? = null): List<MacroSpec> =
        preferences.macros.filter { slotId == null || it.slotId == slotId }

    /**
     * Validates and saves [macro] (replacing one with the same id).
     *
     * @return The violations that prevented saving; empty when saved.
     */
    fun saveMacro(macro: MacroSpec, permissions: AdaptivePermissions): List<MacroViolation> {
        val violations = validator.violations(macro, permissions)
        if (violations.isNotEmpty()) return violations
        removedMacroIds -= macro.id
        preferences = preferences.copy(macros = preferences.macros.filter { it.id != macro.id } + macro)
        changed()
        return emptyList()
    }

    /** Deletes the macro [macroId] and any pin of it. */
    fun removeMacro(macroId: String) {
        val itemId = MacroSpec.MACRO_ITEM_PREFIX + macroId
        removedMacroIds += macroId
        preferences = preferences.copy(
            macros = preferences.macros.filter { it.id != macroId },
            pinned = preferences.pinned.mapValues { (_, items) -> items - itemId }
        )
        changed()
    }

    /** Repeated sequences not yet saved or dismissed. */
    fun routineCandidates(): List<RoutineCandidate> {
        revisionState.value
        val excluded = preferences.dismissedRoutines + preferences.macros.map { macro -> macro.steps.map { it.actionId } }
        return detector.detect(log.events(), excluded) { !MacroSpec.isMacroItem(it) && it in registry }
    }

    /** A compile request for [candidate], using the parameters each step was last run with. */
    fun routineRequest(candidate: RoutineCandidate): CompileRequest.FromRoutine {
        val latest = log.events().asReversed()
        val steps = candidate.steps.map { actionId ->
            MacroStep(actionId, latest.firstOrNull { it.itemId == actionId }?.params.orEmpty())
        }
        return CompileRequest.FromRoutine(steps, candidate.slotId)
    }

    /** Stops suggesting [steps] as a routine. */
    fun dismissRoutine(steps: List<String>) {
        preferences = preferences.copy(dismissedRoutines = preferences.dismissedRoutines + listOf(steps))
        changed()
    }

    /** Signals a navigation, which ends layout cooldowns. */
    fun navigate() {
        navigationEpoch += 1
        changed(save = false)
    }

    /** Current state, as it would be persisted. */
    fun snapshot(): PersistedAdaptiveState = PersistedAdaptiveState(events = log.events(), preferences = preferences)

    /**
     * Server side: computes the layouts for [slots] and packages them with the user's choices so
     * the client renders the identical layout on first paint.
     */
    fun hydrationState(slots: List<SlotRequest>, permissions: AdaptivePermissions): AdaptiveHydrationState =
        AdaptiveHydrationState(
            layouts = slots.associate { it.slotId to layout(it.slotId, it.candidates, it.context, it.maxVisible, permissions) },
            preferences = preferences.copy(firstSeenMillis = emptyMap())
        )

    /**
     * Client side: adopts server-rendered layouts and choices before any local update, so the
     * first client layout matches the server HTML. Layouts stay frozen until the cooldown passes
     * or the user navigates.
     */
    fun hydrate(state: AdaptiveHydrationState) {
        preferences = preferences.copy(
            pinned = state.preferences.pinned,
            hidden = state.preferences.hidden,
            macros = state.preferences.macros,
            dismissedRoutines = preferences.dismissedRoutines + state.preferences.dismissedRoutines
        )
        val now = clock.nowMillis()
        state.layouts.forEach { (slotId, layout) -> guard.seed(slotId, layout, now, navigationEpoch) }
        changed(save = false)
    }

    private fun permittedItems(slotId: String, candidates: List<String>, permissions: AdaptivePermissions): List<String> {
        val actions = candidates.distinct().filter { id -> registry[id]?.descriptor?.let(permissions::allows) == true }
        val macros = macros(slotId).filter { validator.isValid(it, permissions) }.map { it.itemId }
        return actions + macros
    }

    private fun recordFirstSeen(items: List<String>, now: Long) {
        val unseen = items.filter { it !in preferences.firstSeenMillis }
        if (unseen.isEmpty()) return
        preferences = preferences.copy(firstSeenMillis = preferences.firstSeenMillis + unseen.associateWith { now })
        scheduleSave()
    }

    private fun updatePins(slotId: String, transform: (List<String>) -> List<String>) {
        preferences = preferences.copy(pinned = preferences.pinned + (slotId to transform(preferences.pinned[slotId].orEmpty())))
        changed()
    }

    private fun updateHidden(slotId: String, transform: (Set<String>) -> Set<String>) {
        preferences = preferences.copy(hidden = preferences.hidden + (slotId to transform(preferences.hidden[slotId].orEmpty())))
        changed()
    }

    private fun changed(save: Boolean = true) {
        revisionState.value += 1
        if (save) scheduleSave()
    }

    private fun scheduleSave() {
        pendingSave?.cancel()
        pendingSave = coroutineScope.launch {
            delay(saveDebounceMillis)
            persistence.save(scope, snapshot())
        }
    }
}

/**
 * Describes one slot to render on the server.
 *
 * @property slotId Slot id.
 * @property candidates Action ids offered in the slot.
 * @property context Ranking context.
 * @property maxVisible Visible capacity.
 */
data class SlotRequest(
    val slotId: String,
    val candidates: List<String>,
    val context: AdaptiveContext,
    val maxVisible: Int
)
