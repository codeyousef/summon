package codes.yousef.summon.ledgerly

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.display.SvgIcon
import codes.yousef.summon.components.display.Text
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.attribute
import codes.yousef.summon.modifier.className
import codes.yousef.summon.modifier.event
import codes.yousef.summon.runtime.LocalPlatformRenderer

/** Renders [tag] with a Ledgerly class (see [LedgerlyStyles]). */
@Composable
fun Tag(
    tag: String,
    cls: String = "",
    modifier: Modifier = Modifier(),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit = {}
) {
    var m = modifier
    if (cls.isNotEmpty()) m = m.className(cls)
    if (onClick != null) m = m.event("click", onClick)
    LocalPlatformRenderer.current.renderHtmlTag(tag, m) { content() }
}

@Composable
fun Div(cls: String = "", modifier: Modifier = Modifier(), onClick: (() -> Unit)? = null, content: @Composable () -> Unit = {}) =
    Tag("div", cls, modifier, onClick, content)

@Composable
fun Btn(cls: String = "btn", modifier: Modifier = Modifier(), onClick: () -> Unit, content: @Composable () -> Unit) =
    Tag("button", cls, modifier.attribute("type", "button"), onClick, content)

/** Text in a span with an optional class. */
@Composable
fun T(text: String, cls: String = "", modifier: Modifier = Modifier()) =
    Text(text, modifier = if (cls.isEmpty()) modifier else modifier.className(cls))

/** A Lucide-style stroke icon rendered with Summon's [SvgIcon]. */
@Composable
fun Icon(name: String, size: String = "") {
    val px = when (size) { "sm" -> "15px"; "lg" -> "22px"; "xl" -> "30px"; else -> "18px" }
    SvgIcon(Icons.svg(name), modifier = Modifier().className("ico"), size = px)
}

@Composable
fun Spinner() = Tag("i", "spinner")

/** Status pill with its leading dot. */
@Composable
fun Pill(text: String, tone: String, dot: Boolean = true, modifier: Modifier = Modifier(), onClick: (() -> Unit)? = null, content: @Composable () -> Unit = {}) {
    Tag("span", "pill $tone${if (onClick != null) " clickable" else ""}", modifier, onClick) {
        if (dot) Tag("i", "pill-dot")
        content()
        if (text.isNotEmpty()) T(text)
    }
}

@Composable
fun Avatar(name: String, cls: String = "") =
    Div("avatar c${colorIndex(name)} $cls".trim()) { T(initials(name)) }

fun initials(name: String): String =
    name.split(' ', '&').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

fun colorIndex(name: String): Int = name.fold(0) { acc, c -> (acc * 31 + c.code) and 0xffff } % 8

fun attr(name: String, value: String): Modifier = Modifier().attribute(name, value)

/** "$12,480" or "$12,480.50". */
fun money(amount: Double, cents: Boolean = false): String {
    val negative = amount < 0
    val totalCents = kotlin.math.round(kotlin.math.abs(amount) * 100).toLong()
    val whole = (totalCents / 100).toString().reversed().chunked(3).joinToString(",").reversed()
    val fraction = (totalCents % 100).toString().padStart(2, '0')
    return (if (negative) "-$" else "$") + whole + if (cents) ".$fraction" else ""
}

fun compactMoney(amount: Double): String = when {
    amount >= 1_000_000 -> "$" + (kotlin.math.round(amount / 100_000) / 10.0).toString() + "M"
    amount >= 10_000 -> "$" + kotlin.math.round(amount / 1000).toLong().toString() + "k"
    amount >= 1_000 -> "$" + (kotlin.math.round(amount / 100) / 10.0).toString() + "k"
    else -> money(amount)
}

fun formatMs(ms: Double): String {
    val tenths = kotlin.math.round(ms * 10).toLong()
    return "${tenths / 10}.${tenths % 10} ms"
}
