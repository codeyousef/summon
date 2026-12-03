package codes.yousef.summon.adaptive.ui

import codes.yousef.summon.adaptive.behavior.AdaptiveContext
import codes.yousef.summon.adaptive.model.MacroSpec
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.input.Button
import codes.yousef.summon.components.input.ButtonVariant
import codes.yousef.summon.components.layout.Column
import codes.yousef.summon.components.layout.Row
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.attribute
import codes.yousef.summon.runtime.remember
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.launch

/**
 * One rendered entry of an adaptive slot.
 *
 * @property id Action id or macro item id.
 * @property label Display label.
 * @property isMacro True for a saved shortcut.
 * @property isPinned True if the user pinned it.
 * @property onClick Logs the click and runs the action or macro.
 * @property onTogglePin Pins or unpins it.
 */
data class AdaptiveItem(
    val id: String,
    val label: String,
    val isMacro: Boolean,
    val isPinned: Boolean,
    val onClick: () -> Unit,
    val onTogglePin: () -> Unit
)

/**
 * Headless adaptive container: ranks [candidates] plus the slot's saved macros for the current
 * user and [context], and hands the visible and overflow items to [content] for rendering.
 * Clicks are logged and executed automatically.
 *
 * @param slotId Stable slot id (also the key for pins and macros).
 * @param candidates Action ids offered in this slot.
 * @param context Ranking context.
 * @param maxVisible Number of items shown outside the overflow.
 * @param content Renders the arranged items.
 */
@Composable
fun AdaptiveSlot(
    slotId: String,
    candidates: List<String>,
    context: AdaptiveContext,
    maxVisible: Int,
    content: @Composable (visible: List<AdaptiveItem>, overflow: List<AdaptiveItem>) -> Unit
) {
    val environment = requireAdaptiveEnvironment()
    val engine = environment.engine
    val layout = engine.layout(slotId, candidates, context, maxVisible, environment.permissions)
    fun item(id: String) = AdaptiveItem(
        id = id,
        label = engine.label(id) ?: id,
        isMacro = MacroSpec.isMacroItem(id),
        isPinned = engine.isPinned(slotId, id),
        onClick = { environment.scope.launch { engine.execute(id, slotId, context, environment.permissions) } },
        onTogglePin = { if (engine.isPinned(slotId, id)) engine.unpin(slotId, id) else engine.pin(slotId, id) }
    )
    content(layout.visible.map(::item), layout.overflow.map(::item))
}

/**
 * Toolbar of adaptive actions: the most useful items for this user and context stay visible,
 * the rest live in an overflow menu, and every item can be pinned.
 *
 * @param slotId Stable slot id.
 * @param candidates Action ids offered in this slot.
 * @param context Ranking context.
 * @param maxVisible Number of visible items.
 * @param modifier Modifier for the toolbar row.
 * @param item Renders one visible item.
 * @param overflow Renders the overflow items.
 */
@Composable
fun AdaptiveActionBar(
    slotId: String,
    candidates: List<String>,
    context: AdaptiveContext = AdaptiveContext(),
    maxVisible: Int = 4,
    modifier: Modifier = Modifier(),
    item: @Composable (AdaptiveItem) -> Unit = { DefaultAdaptiveItem(it) },
    overflow: @Composable (List<AdaptiveItem>) -> Unit = { DefaultAdaptiveOverflow(it) }
) {
    AdaptiveSlot(slotId, candidates, context, maxVisible) { visible, hidden ->
        Row(modifier = modifier.attribute("role", "toolbar").attribute("data-adaptive-slot", slotId)) {
            visible.forEach { item(it) }
            if (hidden.isNotEmpty()) overflow(hidden)
        }
    }
}

/** Default rendering of an adaptive item: the action button and a pin toggle. */
@Composable
fun DefaultAdaptiveItem(item: AdaptiveItem) {
    Row(modifier = Modifier().attribute("data-adaptive-item", item.id)) {
        Button(onClick = item.onClick, label = item.label, variant = ButtonVariant.SECONDARY)
        Button(
            onClick = item.onTogglePin,
            label = if (item.isPinned) "Unpin" else "Pin",
            variant = ButtonVariant.TERTIARY,
            modifier = Modifier()
                .attribute("aria-label", "${if (item.isPinned) "Unpin" else "Pin"} ${item.label}")
                .attribute("aria-pressed", item.isPinned.toString())
        )
    }
}

/** Default overflow: a "More" toggle revealing the remaining items. Closed on first render. */
@Composable
fun DefaultAdaptiveOverflow(items: List<AdaptiveItem>) {
    val open = remember { mutableStateOf(false) }
    Column(modifier = Modifier().attribute("data-adaptive-overflow", "true")) {
        Button(
            onClick = { open.value = !open.value },
            label = "More (${items.size})",
            variant = ButtonVariant.TERTIARY,
            modifier = Modifier().attribute("aria-expanded", open.value.toString())
        )
        if (open.value) items.forEach { DefaultAdaptiveItem(it) }
    }
}
