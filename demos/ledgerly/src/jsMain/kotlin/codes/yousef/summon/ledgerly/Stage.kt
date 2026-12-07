@file:OptIn(ExperimentalJsExport::class)

package codes.yousef.summon.ledgerly

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.display.SvgIcon
import codes.yousef.summon.components.foundation.TrustedSvg
import codes.yousef.summon.components.html.Iframe
import codes.yousef.summon.components.styles.AnimationEasing
import codes.yousef.summon.components.styles.AnimationIterationCount
import codes.yousef.summon.components.styles.AnimationName
import codes.yousef.summon.components.styles.StyleSelector
import codes.yousef.summon.components.styles.TypedStyleSheet
import codes.yousef.summon.components.styles.animation
import codes.yousef.summon.modifier.AlignItems
import codes.yousef.summon.modifier.AnimationDuration
import codes.yousef.summon.modifier.AnimationFillMode
import codes.yousef.summon.modifier.Cursor
import codes.yousef.summon.modifier.Display
import codes.yousef.summon.modifier.FlexDirection
import codes.yousef.summon.modifier.JustifyContent
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.Overflow
import codes.yousef.summon.modifier.PointerEvents
import codes.yousef.summon.modifier.Position
import codes.yousef.summon.modifier.TextAlign
import codes.yousef.summon.modifier.TextTransform
import codes.yousef.summon.modifier.WhiteSpace
import codes.yousef.summon.modifier.alignItems
import codes.yousef.summon.modifier.attribute
import codes.yousef.summon.modifier.backdropBlur
import codes.yousef.summon.modifier.background
import codes.yousef.summon.modifier.backgroundImage
import codes.yousef.summon.modifier.backgroundColor
import codes.yousef.summon.modifier.border
import codes.yousef.summon.modifier.borderRadius
import codes.yousef.summon.modifier.bottom
import codes.yousef.summon.modifier.boxShadow
import codes.yousef.summon.modifier.className
import codes.yousef.summon.modifier.color
import codes.yousef.summon.modifier.cursor
import codes.yousef.summon.modifier.display
import codes.yousef.summon.modifier.flex
import codes.yousef.summon.modifier.flexDirection
import codes.yousef.summon.modifier.fontFamily
import codes.yousef.summon.modifier.fontSize
import codes.yousef.summon.modifier.fontWeight
import codes.yousef.summon.modifier.gap
import codes.yousef.summon.modifier.gridTemplateColumns
import codes.yousef.summon.modifier.height
import codes.yousef.summon.modifier.justifyContent
import codes.yousef.summon.modifier.left
import codes.yousef.summon.modifier.letterSpacing
import codes.yousef.summon.modifier.lineHeight
import codes.yousef.summon.modifier.margin
import codes.yousef.summon.modifier.marginTop
import codes.yousef.summon.modifier.maxWidth
import codes.yousef.summon.modifier.minWidth
import codes.yousef.summon.modifier.opacity
import codes.yousef.summon.modifier.overflow
import codes.yousef.summon.modifier.padding
import codes.yousef.summon.modifier.pointerEvents
import codes.yousef.summon.modifier.position
import codes.yousef.summon.modifier.right
import codes.yousef.summon.modifier.style
import codes.yousef.summon.modifier.textAlign
import codes.yousef.summon.modifier.textTransform
import codes.yousef.summon.modifier.top
import codes.yousef.summon.modifier.transform
import codes.yousef.summon.modifier.transition
import codes.yousef.summon.modifier.whiteSpace
import codes.yousef.summon.modifier.width
import codes.yousef.summon.modifier.zIndex
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

private data class StageWindow(
    val id: String, val name: String, val src: String, val x: Int, val y: Int, val w: Int, val h: Int,
    val label: String?, val visible: Boolean, val url: String
)

@Serializable
private data class NetRow(val method: String, val path: String, val status: Int, val ms: Int, val size: Int)

private object StageState {
    val windows = mutableStateOf(listOf<StageWindow>())
    val caption = mutableStateOf<Pair<String, String>?>(null)
    val title = mutableStateOf<Triple<String, String, String>?>(Triple("", "", ""))
    val cursor = mutableStateOf(960.0 to 600.0)
    val ripples = mutableStateOf(listOf<Triple<Int, Double, Double>>())
    val keys = mutableStateOf(listOf<String>())
    val speed = mutableStateOf(false)
    val spot = mutableStateOf<Pair<List<Int>, String?>?>(null)
    val panel = mutableStateOf<List<Int>?>(null)
    val net = mutableStateOf(listOf<NetRow>())
    val json = mutableStateOf<String?>(null)
    var rippleId = 0
}

/** Recording-stage controls, called by the Playwright driver. */
@JsExport
object Stage {
    fun window(id: String, x: Int, y: Int, w: Int, h: Int, src: String, name: String, label: String, hidden: Boolean) {
        StageState.windows.value = StageState.windows.value + StageWindow(id, name, src, x, y, w, h, label.ifEmpty { null }, !hidden, src)
    }
    fun show(id: String) = update(id) { it.copy(visible = true) }
    fun url(id: String, path: String) = update(id) { it.copy(url = path) }
    fun caption(kicker: String, text: String) { StageState.caption.value = if (text.isEmpty()) null else kicker to text }
    fun title(kicker: String, title: String, sub: String) { StageState.title.value = Triple(kicker, title, sub) }
    fun hideTitle() { StageState.title.value = null }
    fun cursor(x: Double, y: Double) { StageState.cursor.value = x to y }
    fun click() {
        val (x, y) = StageState.cursor.value
        val id = StageState.rippleId++
        StageState.ripples.value = StageState.ripples.value + Triple(id, x, y)
        AppScope.launch { delay(650); StageState.ripples.value = StageState.ripples.value.filterNot { it.first == id } }
    }
    fun keys(list: String) { StageState.keys.value = if (list.isEmpty()) emptyList() else list.split(" ") }
    fun speed(on: Boolean) { StageState.speed.value = on }
    fun spot(x: Int, y: Int, w: Int, h: Int, label: String) { StageState.spot.value = listOf(x, y, w, h) to label.ifEmpty { null } }
    fun spotOff() { StageState.spot.value = null }
    fun panel(x: Int, y: Int, w: Int, h: Int) { StageState.panel.value = listOf(x, y, w, h) }
    fun net(rowsJson: String) { StageState.net.value = LedgerJson.decodeFromString(ListSerializer(NetRow.serializer()), rowsJson) }
    fun json(text: String) { StageState.json.value = text.ifEmpty { null } }

    private fun update(id: String, change: (StageWindow) -> StageWindow) {
        StageState.windows.value = StageState.windows.value.map { if (it.id == id) change(it) else it }
    }
}

private val cursorSvg = TrustedSvg.fromAuthorCode(
    "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 28 28' width='100%' height='100%'>" +
        "<path d='M5 3.2v19.6l5.3-5.1 3.4 7.6 3.3-1.5-3.3-7.5h7.4z' fill='#0e1525' stroke='#fff' stroke-width='1.6' stroke-linejoin='round'/></svg>"
)
private val lockSvg = TrustedSvg.fromAuthorCode(
    "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' width='100%' height='100%' fill='none' stroke='currentColor' stroke-width='2.5'>" +
        "<rect x='5' y='11' width='14' height='10' rx='2'/><path d='M8 11V7a4 4 0 0 1 8 0v4'/></svg>"
)

private fun px(v: Number) = "${v}px"

/**
 * The JS renderer matches unkeyed elements by their position in the whole tree, so opening a window
 * would rebuild every overlay after it and replay its entrance animation. Keys keep them in place.
 */
private fun keyed(key: String) = Modifier().attribute("key", key)

/** The 1920×1080 recording stage: framed windows, captions, title cards, cursor and overlays. */
@Composable
fun StageView() {
    StageStyles()
    // One composable per overlay; each keys its root element (see [keyed]) so opening a window
    // doesn't rebuild the title card and replay its fade-in mid-shot.
    Div("stage") {
        SceneLayer()
        SpotLayer()
        CaptionLayer()
        KeysLayer()
        SpeedLayer()
        JsonLayer()
        TitleLayer()
        RippleLayer()
        StageCursor()
    }
}

@Composable
private fun SceneLayer() {
    Div("stage-scene", modifier = keyed("scene")) {
        StageState.windows.value.forEach { win -> StageWindowView(win) }
        StageState.panel.value?.let { NetworkPanel(it) }
    }
}

@Composable
private fun SpotLayer() {
    StageState.spot.value?.let { (r, label) ->
        Div("stage-spot", modifier = keyed("spot").left(px(r[0] - 8)).top(px(r[1] - 8)).width(px(r[2] + 16)).height(px(r[3] + 16)))
        label?.let { Div("stage-badge", modifier = keyed("badge").left(px(r[0] - 8)).top(px(r[1] + r[3] + 22))) { T(it) } }
    }
}

@Composable
private fun CaptionLayer() {
    StageState.caption.value?.let { (kicker, text) ->
        Div("stage-caption", modifier = keyed("caption")) { T(kicker, "stage-kicker"); T(text, "stage-caption-text") }
    }
}

@Composable
private fun KeysLayer() {
    if (StageState.keys.value.isNotEmpty()) Div("stage-keys", modifier = keyed("keys")) { StageState.keys.value.forEach { T(it, "stage-key") } }
}

@Composable
private fun SpeedLayer() {
    if (StageState.speed.value) Div("stage-speed", modifier = keyed("speed")) { T("2×") }
}

@Composable
private fun JsonLayer() {
    StageState.json.value?.let { JsonOverlay(it) }
}

@Composable
private fun TitleLayer() {
    StageState.title.value?.let { TitleCard(it) }
}

@Composable
private fun RippleLayer() {
    StageState.ripples.value.forEach { (id, x, y) -> Div("stage-ripple", modifier = keyed("ripple:$id").left(px(x)).top(px(y))) }
}

@Composable
private fun StageCursor() {
    val (x, y) = StageState.cursor.value
    Div("stage-cursor", modifier = keyed("cursor").left(px(x)).top(px(y))) { SvgIcon(cursorSvg, size = "30px") }
}

@Composable
private fun StageWindowView(win: StageWindow) {
    win.label?.let { label ->
        Div(if (win.visible) "stage-label" else "stage-label off", modifier = keyed("label:${win.id}").left(px(win.x + 4)).top(px(win.y - 34))) { T(label) }
    }
    Div(if (win.visible) "stage-win" else "stage-win off", modifier = keyed("win:${win.id}").left(px(win.x)).top(px(win.y)).width(px(win.w)).height(px(win.h))) {
        Div("stage-bar") {
            Div("stage-dots") { Tag("i", "stage-dot red"); Tag("i", "stage-dot amber"); Tag("i", "stage-dot green") }
            Div("stage-url") {
                SvgIcon(lockSvg, size = "12px")
                T("ledgerly.app"); T(win.url, "stage-path")
            }
            Div(modifier = Modifier().width(52))
        }
        Iframe(src = win.src, title = win.name, width = px(win.w), height = px(win.h - 44),
            modifier = keyed("frame:${win.id}").className("stage-frame"), name = win.name)
    }
}

@Composable
private fun TitleCard(t: Triple<String, String, String>) {
    val (kicker, title, sub) = t
    Div("stage-title", modifier = keyed("title")) {
        if (kicker.isNotEmpty()) Div("stage-title-kicker") { Tag("i", "stage-title-mark"); T(kicker) }
        Div("stage-title-text") {
            // "Plain *highlighted*|second line": '|' breaks lines, '*' marks the gradient part.
            title.split("|").forEach { line ->
                Div {
                    line.split("*").forEachIndexed { i, part -> if (part.isNotEmpty()) T(part, if (i % 2 == 1) "stage-hl" else "") }
                }
            }
        }
        if (sub.isNotEmpty()) Div("stage-title-sub") {
            sub.split("`").forEachIndexed { i, part -> if (part.isNotEmpty()) T(part, if (i % 2 == 1) "stage-code" else "") }
        }
        if (kicker == "Summon 0.9") Div("stage-repo") { T("github.com/codeyousef/summon") }
    }
}

@Composable
private fun NetworkPanel(r: List<Int>) {
    val rows = StageState.net.value
    Div("stage-panel", modifier = keyed("panel").left(px(r[0])).top(px(r[1])).width(px(r[2])).height(px(r[3]))) {
        Div("stage-panel-head") {
            T("Elements", "stage-tab"); T("Console", "stage-tab"); T("Network", "stage-tab on")
        }
        Div("stage-filter") { listOf("All", "Fetch/XHR", "JS", "CSS", "Img").forEach { T(it, if (it == "Fetch/XHR") "stage-chip on" else "stage-chip") } }
        if (rows.isEmpty()) Div("stage-empty") { Div("stage-zero") { T("0") }; T("Fetch/XHR requests while you work") }
        rows.forEachIndexed { i, row ->
            Div(if (row.path.contains("adaptive")) "stage-row compile" else "stage-row", modifier = keyed("row:$i")) {
                T("${row.method} ${row.path}", "stage-row-path"); T(row.status.toString(), "stage-row-ok"); T("${row.ms} ms", "stage-row-ms")
            }
        }
        Div("stage-panel-foot") { T("${rows.size} / ${rows.size} requests"); T("${rows.sumOf { it.size }} B transferred") }
    }
}

private val prettyJson = Json { prettyPrint = true }

@Composable
private fun JsonOverlay(text: String) {
    val pretty = runCatching { prettyJson.encodeToString(JsonElement.serializer(), prettyJson.parseToJsonElement(text)) }.getOrDefault(text)
    Div("stage-json", modifier = keyed("json")) {
        Div("stage-json-head") { T("Validated MacroSpec"); T("✓ registered actions · permissions checked", "stage-json-ok") }
        Div("stage-json-body") {
            pretty.lines().forEach { line ->
                Div("stage-json-line") {
                    val indent = line.takeWhile { it == ' ' }
                    val rest = line.drop(indent.length)
                    T(indent.replace(" ", " "))
                    val key = Regex("^(\"[^\"]+\")(:\\s*)(.*)$").find(rest)
                    if (key != null) {
                        T(key.groupValues[1], "stage-json-key"); T(key.groupValues[2])
                        JsonValue(key.groupValues[3])
                    } else JsonValue(rest)
                }
            }
        }
    }
}

@Composable
private fun JsonValue(v: String) {
    val trimmed = v.trimEnd(',')
    val cls = when {
        trimmed.startsWith("\"") -> "stage-json-str"
        trimmed.firstOrNull()?.let { it.isDigit() || it == '-' } == true -> "stage-json-num"
        else -> ""
    }
    T(v, cls)
}

private val ripple = AnimationName.named("stage-ripple")
private val rise = AnimationName.named("stage-rise")
private val fadeIn = AnimationName.named("stage-fade")

private fun sc(name: String) = StyleSelector.className(name)
private fun m() = Modifier()

@Composable
private fun StageStyles() {
    TypedStyleSheet {
        keyframes(ripple) { from(m().transform("scale(.3)").opacity(1f)); to(m().transform("scale(1.5)").opacity(0f)) }
        keyframes(rise) { from(m().opacity(0f).transform("translate(-50%, 20px)")); to(m().opacity(1f).transform("translate(-50%, 0)")) }
        keyframes(fadeIn) { from(m().opacity(0f)); to(m().opacity(1f)) }
        val anim = { name: AnimationName, d: AnimationDuration -> m().animation(name, d, AnimationEasing.EaseOut, fillMode = AnimationFillMode.Both) }

        rule(sc("stage"), m().position(Position.Fixed).left("0").top("0").width(1920).height(1080).overflow(Overflow.Hidden).fontFamily(Tok.font)
            .backgroundImage("radial-gradient(1100px 700px at 8% -10%, rgba(99, 91, 255, .55), transparent 60%), " +
                "radial-gradient(900px 700px at 105% 110%, rgba(192, 38, 211, .45), transparent 60%), " +
                "radial-gradient(700px 500px at 70% 0%, rgba(56, 189, 248, .18), transparent 60%)").backgroundColor("#0b0a1d"))
        rule(sc("stage-scene"), m().position(Position.Absolute).style("inset", "0"))
        rule(sc("stage-win"), m().position(Position.Absolute).borderRadius(14).overflow(Overflow.Hidden).backgroundColor("#fff")
            .boxShadow("0 50px 100px -30px rgba(0, 0, 0, .65), 0 0 0 1px rgba(255,255,255,.08)")
            .transition("opacity .55s ease, transform .55s cubic-bezier(.2, .9, .3, 1.1)"))
        rule(sc("stage-win").withClass("off"), m().opacity(0f).transform("translateY(26px) scale(.97)").pointerEvents(PointerEvents.None))
        rule(sc("stage-bar"), m().height(44).display(Display.Flex).alignItems(AlignItems.Center).gap("14px").padding("0 16px")
            .backgroundColor("#f1f2f6").style("border-bottom", "1px solid #e3e5ec"))
        rule(sc("stage-dots"), m().display(Display.Flex).gap("8px"))
        rule(sc("stage-dot"), m().width(12).height(12).borderRadius("50%").display(Display.Block))
        rule(sc("stage-dot").withClass("red"), m().backgroundColor("#ff5f57"))
        rule(sc("stage-dot").withClass("amber"), m().backgroundColor("#febc2e"))
        rule(sc("stage-dot").withClass("green"), m().backgroundColor("#28c840"))
        rule(sc("stage-url"), m().flex("1").maxWidth(640).margin("0 auto").height(28).borderRadius(8).backgroundColor("#fff")
            .border("1px", "solid", "#e3e5ec").display(Display.Flex).alignItems(AlignItems.Center).justifyContent(JustifyContent.Center)
            .gap("8px").fontSize(13).color("#3a4459").fontWeight(500))
        rule(sc("stage-path"), m().color("#9aa2b4").style("margin-left", "-8px"))
        rule(sc("stage-frame"), m().style("border", "0").display(Display.Block).backgroundColor("#fff"))
        rule(sc("stage-label"), m().position(Position.Absolute).color("rgba(255,255,255,.88)").fontWeight(650).fontSize(15)
            .transition("opacity .5s"))
        rule(sc("stage-label").withClass("off"), m().opacity(0f))
        rule(sc("stage-caption"), m().position(Position.Absolute).left("50%").bottom("34px").display(Display.Flex).alignItems(AlignItems.Center)
            .gap("14px").padding("14px 24px 14px 16px").borderRadius(16).backgroundColor("rgba(12, 10, 31, .82)").backdropBlur("14px")
            .boxShadow("0 20px 50px -10px rgba(0,0,0,.6), inset 0 0 0 1px rgba(255,255,255,.1)").color("#fff").whiteSpace(WhiteSpace.NoWrap)
            .zIndex(50).animation(rise, AnimationDuration.Medium, AnimationEasing.EaseOut, fillMode = AnimationFillMode.Both))
        rule(sc("stage-kicker"), m().fontSize(12).fontWeight(700).letterSpacing(".12em").textTransform(TextTransform.Uppercase)
            .padding("6px 10px").borderRadius(8).backgroundImage("linear-gradient(135deg, #6b66f5, #a855f7)"))
        rule(sc("stage-caption-text"), m().fontSize(24).fontWeight(700).letterSpacing("-.3px"))
        rule(sc("stage-title"), m().position(Position.Absolute).style("inset", "0").display(Display.Flex).flexDirection(FlexDirection.Column)
            .alignItems(AlignItems.Center).justifyContent(JustifyContent.Center).textAlign(TextAlign.Center).color("#fff").zIndex(70)
            .backgroundImage("radial-gradient(1100px 700px at 20% 0%, rgba(99, 91, 255, .6), transparent 60%), " +
                "radial-gradient(900px 700px at 100% 100%, rgba(192, 38, 211, .5), transparent 60%)").backgroundColor("#0b0a1d")
            .merge(anim(fadeIn, AnimationDuration.Medium)))
        rule(sc("stage-title-kicker"), m().fontSize(16).fontWeight(700).letterSpacing(".2em").textTransform(TextTransform.Uppercase)
            .color("#c4b5fd").style("margin-bottom", "22px").display(Display.Flex).alignItems(AlignItems.Center).gap("12px"))
        rule(sc("stage-title-mark"), m().width(34).height(34).borderRadius(10).backgroundImage("linear-gradient(135deg, #6b66f5, #a855f7)")
            .boxShadow("0 10px 30px -8px rgba(124, 119, 255, .8)").display(Display.Block))
        rule(sc("stage-title-text"), m().fontSize(76).fontWeight(800).letterSpacing("-2.5px").lineHeight(1.04).maxWidth(1500))
        rule(sc("stage-hl"), m().backgroundImage("linear-gradient(90deg, #a5b4fc, #f0abfc)").style("-webkit-background-clip", "text")
            .style("background-clip", "text").color("transparent"))
        rule(sc("stage-title-sub"), m().marginTop(24).fontSize(26).color("rgba(255,255,255,.72)").fontWeight(500).maxWidth(1150).lineHeight(1.45))
        rule(sc("stage-code"), m().fontFamily(Tok.mono).fontSize(22).backgroundColor("rgba(255,255,255,.1)").padding("3px 10px")
            .borderRadius(8).color("#e9d5ff"))
        rule(sc("stage-repo"), m().marginTop(44).padding("14px 24px").backgroundColor("rgba(255,255,255,.08)")
            .border("1px", "solid", "rgba(255,255,255,.16)").borderRadius(14).fontSize(24).fontWeight(650))
        rule(sc("stage-cursor"), m().position(Position.Absolute).width(30).height(30).zIndex(100).pointerEvents(PointerEvents.None)
            .transform("translate(-3px, -2px)").style("filter", "drop-shadow(0 3px 6px rgba(0,0,0,.35))"))
        rule(sc("stage-ripple"), m().position(Position.Absolute).zIndex(99).width(46).height(46).margin("-23px 0 0 -23px").borderRadius("50%")
            .border("3px", "solid", "rgba(124, 119, 255, .95)").backgroundColor("rgba(124, 119, 255, .22)").pointerEvents(PointerEvents.None)
            .animation(ripple, AnimationDuration.Medium, AnimationEasing.EaseOut, fillMode = AnimationFillMode.Forwards))
        rule(sc("stage-keys"), m().position(Position.Absolute).zIndex(60).top("26px").right("40px").display(Display.Flex).gap("8px")
            .merge(anim(fadeIn, AnimationDuration.Fast)))
        rule(sc("stage-key"), m().minWidth(54).height(54).padding("0 16px").borderRadius(12).backgroundColor("rgba(255,255,255,.95)")
            .color("#0e1525").fontWeight(750).fontSize(24).display(Display.Grid).style("place-items", "center")
            .boxShadow("0 6px 0 #c7cbe0, 0 16px 30px -8px rgba(0,0,0,.5)"))
        rule(sc("stage-speed"), m().position(Position.Absolute).zIndex(60).top("26px").left("40px").padding("8px 14px").borderRadius(10)
            .backgroundColor("rgba(255,255,255,.14)").color("#fff").fontWeight(800).fontSize(18).backdropBlur("8px"))
        rule(sc("stage-spot"), m().position(Position.Absolute).zIndex(45).borderRadius(14).pointerEvents(PointerEvents.None)
            .boxShadow("0 0 0 4px rgba(124, 119, 255, .95), 0 0 0 9999px rgba(8, 6, 24, .38)").merge(anim(fadeIn, AnimationDuration.Fast)))
        rule(sc("stage-badge"), m().position(Position.Absolute).zIndex(46).padding("8px 14px").borderRadius(10).backgroundColor("#fff")
            .color("#0e1525").fontWeight(700).fontSize(16).boxShadow("0 16px 40px -10px rgba(0,0,0,.5)").merge(anim(fadeIn, AnimationDuration.Fast)))
        rule(sc("stage-panel"), m().position(Position.Absolute).borderRadius(14).overflow(Overflow.Hidden).backgroundColor("#0f1424")
            .color("#cfd6e6").fontFamily(Tok.mono).fontSize(13).boxShadow("0 40px 80px -30px rgba(0,0,0,.7), 0 0 0 1px rgba(255,255,255,.08)"))
        rule(sc("stage-panel-head"), m().display(Display.Flex).alignItems(AlignItems.Center).gap("16px").padding("0 16px").height(44)
            .backgroundColor("#161c30").style("border-bottom", "1px solid rgba(255,255,255,.07)").fontFamily(Tok.font).fontWeight(600).fontSize(13.5))
        rule(sc("stage-tab"), m().color("#7c879f"))
        rule(sc("stage-tab").withClass("on"), m().color("#fff").style("border-bottom", "2px solid #7c77ff").padding("12px 0 11px"))
        rule(sc("stage-filter"), m().display(Display.Flex).gap("8px").padding("10px 16px").style("border-bottom", "1px solid rgba(255,255,255,.06)")
            .fontFamily(Tok.font).fontSize(12))
        rule(sc("stage-chip"), m().padding("3px 9px").borderRadius(6).color("#7c879f").fontWeight(600))
        rule(sc("stage-chip").withClass("on"), m().backgroundColor("rgba(124, 119, 255, .2)").color("#c7c4ff"))
        rule(sc("stage-row"), m().display(Display.Grid).gridTemplateColumns("1fr 56px 70px").gap("8px").padding("10px 16px")
            .style("border-bottom", "1px solid rgba(255,255,255,.05)").merge(anim(fadeIn, AnimationDuration.Fast)))
        rule(sc("stage-row").withClass("compile"), m().backgroundColor("rgba(252, 211, 77, .12)"))
        rule(sc("stage-row-path"), m().color("#e2e8f0").overflow(Overflow.Hidden).whiteSpace(WhiteSpace.NoWrap).style("text-overflow", "ellipsis"))
        rule(sc("stage-row").withClass("compile").descendant(sc("stage-row-path")), m().color("#fcd34d"))
        rule(sc("stage-row-ok"), m().color("#6ee7b7"))
        rule(sc("stage-row-ms"), m().color("#94a3b8").textAlign(TextAlign.Right))
        rule(sc("stage-empty"), m().padding("40px 16px").textAlign(TextAlign.Center).color("#5f6a84").fontFamily(Tok.font))
        rule(sc("stage-zero"), m().fontSize(44).color("#6ee7b7").fontWeight(800).letterSpacing("-1px").style("margin-bottom", "6px"))
        rule(sc("stage-panel-foot"), m().position(Position.Absolute).bottom("0").left("0").right("0").padding("10px 16px")
            .style("border-top", "1px solid rgba(255,255,255,.07)").backgroundColor("#161c30").fontFamily(Tok.font).fontSize(12.5)
            .color("#94a3b8").display(Display.Flex).justifyContent(JustifyContent.SpaceBetween))
        rule(sc("stage-json"), m().position(Position.Absolute).zIndex(80).right("60px").top("150px").width(560).borderRadius(16)
            .backgroundColor("rgba(12, 14, 30, .95)").boxShadow("0 40px 80px -20px rgba(0,0,0,.7), inset 0 0 0 1px rgba(255,255,255,.12)")
            .color("#e2e8f0").style("padding-bottom", "18px").fontFamily(Tok.mono).fontSize(15).lineHeight(1.55).merge(anim(fadeIn, AnimationDuration.Fast)))
        rule(sc("stage-json-head"), m().fontFamily(Tok.font).display(Display.Flex).alignItems(AlignItems.Center).gap("10px").padding("14px 18px")
            .style("border-bottom", "1px solid rgba(255,255,255,.08)").fontWeight(700).style("margin-bottom", "12px"))
        rule(sc("stage-json-ok"), m().style("margin-left", "auto").fontSize(12).color("#6ee7b7").backgroundColor("rgba(16, 185, 129, .14)")
            .padding("4px 10px").borderRadius(999))
        rule(sc("stage-json-body"), m().padding("0 20px"))
        rule(sc("stage-json-line"), m().whiteSpace(WhiteSpace.Pre))
        rule(sc("stage-json-key"), m().color("#a5b4fc"))
        rule(sc("stage-json-str"), m().color("#fcd34d"))
        rule(sc("stage-json-num"), m().color("#f9a8d4"))
    }
}

private fun Modifier.merge(other: Modifier): Modifier = this.then(other)
