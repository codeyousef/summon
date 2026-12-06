package codes.yousef.summon.ledgerly

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.styles.AnimationEasing
import codes.yousef.summon.components.styles.AnimationIterationCount
import codes.yousef.summon.components.styles.AnimationName
import codes.yousef.summon.components.styles.FontDisplay
import codes.yousef.summon.components.styles.FontFormat
import codes.yousef.summon.components.styles.FontSource
import codes.yousef.summon.components.styles.StyleAttribute
import codes.yousef.summon.components.styles.StyleElement
import codes.yousef.summon.components.styles.StylePseudoClass
import codes.yousef.summon.components.styles.StylePseudoElement
import codes.yousef.summon.components.styles.StyleRulePriority
import codes.yousef.summon.components.styles.StyleSelector
import codes.yousef.summon.components.styles.TypedStyleSheet
import codes.yousef.summon.components.styles.TypedStyleSheetScope
import codes.yousef.summon.components.styles.animation
import codes.yousef.summon.modifier.AlignItems
import codes.yousef.summon.modifier.AnimationDuration
import codes.yousef.summon.modifier.AnimationFillMode
import codes.yousef.summon.modifier.BoxSizing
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
import codes.yousef.summon.modifier.backdropBlur
import codes.yousef.summon.modifier.background
import codes.yousef.summon.modifier.backgroundImage
import codes.yousef.summon.modifier.backgroundColor
import codes.yousef.summon.modifier.border
import codes.yousef.summon.modifier.borderColor
import codes.yousef.summon.modifier.borderRadius
import codes.yousef.summon.modifier.bottom
import codes.yousef.summon.modifier.boxShadow
import codes.yousef.summon.modifier.boxSizing
import codes.yousef.summon.modifier.color
import codes.yousef.summon.modifier.cssVars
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
import codes.yousef.summon.modifier.marginBottom
import codes.yousef.summon.modifier.marginLeft
import codes.yousef.summon.modifier.marginTop
import codes.yousef.summon.modifier.maxWidth
import codes.yousef.summon.modifier.minHeight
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

/** Design tokens, referenced as CSS custom properties so the theme can switch at runtime. */
object Tok {
    const val bg = "var(--bg)"
    const val surface = "var(--surface)"
    const val surface2 = "var(--surface-2)"
    const val border = "var(--border)"
    const val borderStrong = "var(--border-strong)"
    const val text = "var(--text)"
    const val text2 = "var(--text-2)"
    const val muted = "var(--muted)"
    const val faint = "var(--faint)"
    const val accent = "var(--accent)"
    const val accentSoft = "var(--accent-soft)"
    const val accentInk = "var(--accent-ink)"
    const val green = "var(--green)"
    const val greenSoft = "var(--green-soft)"
    const val amber = "var(--amber)"
    const val amberSoft = "var(--amber-soft)"
    const val red = "var(--red)"
    const val redSoft = "var(--red-soft)"
    const val blue = "var(--blue)"
    const val blueSoft = "var(--blue-soft)"
    const val slateSoft = "var(--slate-soft)"
    const val shadowSm = "var(--shadow-sm)"
    const val shadowMd = "var(--shadow-md)"
    const val shadowLg = "0 24px 48px -12px rgba(16, 24, 40, .22)"
    const val ring = "0 0 0 4px rgba(91, 85, 240, .16)"
    const val primary = "linear-gradient(180deg, #6b66f5 0%, #5249ea 100%)"
    const val brand = "linear-gradient(135deg, var(--accent) 0%, #8b5cf6 100%)"
    const val font = "\"Inter\", ui-sans-serif, system-ui, sans-serif"
    const val mono = "ui-monospace, \"JetBrains Mono\", \"DejaVu Sans Mono\", monospace"

    val light = mapOf(
        "--bg" to "#f4f5f9", "--surface" to "#ffffff", "--surface-2" to "#f8f9fc", "--border" to "#e6e8ef",
        "--border-strong" to "#d5d9e3", "--text" to "#0e1525", "--text-2" to "#3a4459", "--muted" to "#6b7489",
        "--faint" to "#9aa2b4", "--accent" to "#5b55f0", "--accent-soft" to "#eeedfe", "--accent-ink" to "#3f38c9",
        "--green" to "#0f9f6e", "--green-soft" to "#e3f6ee", "--amber" to "#c27806", "--amber-soft" to "#fdf1dc",
        "--red" to "#d9354b", "--red-soft" to "#fde8eb", "--blue" to "#2f6fe4", "--blue-soft" to "#e5eefd",
        "--slate-soft" to "#eef0f4", "--paper" to "#ffffff",
        "--shadow-sm" to "0 1px 2px rgba(16, 24, 40, .04), 0 1px 3px rgba(16, 24, 40, .06)",
        "--shadow-md" to "0 4px 10px -2px rgba(16, 24, 40, .06), 0 2px 4px -2px rgba(16, 24, 40, .04)",
    )
    val dark = light + mapOf(
        "--bg" to "#0b0f1a", "--surface" to "#121829", "--surface-2" to "#161d31", "--border" to "#232c43",
        "--border-strong" to "#2e3955", "--text" to "#eef1f8", "--text-2" to "#c3cadb", "--muted" to "#8d97ae",
        "--faint" to "#5f6a84", "--accent" to "#7c77ff", "--accent-soft" to "#23234a", "--accent-ink" to "#b6b3ff",
        "--green-soft" to "#0f2e25", "--amber-soft" to "#33270f", "--red-soft" to "#3a1720", "--blue-soft" to "#14264a",
        "--slate-soft" to "#1c2438", "--paper" to "#172036",
        "--shadow-sm" to "0 1px 2px rgba(0, 0, 0, .3)", "--shadow-md" to "0 6px 16px -4px rgba(0, 0, 0, .45)",
    )
}

/** Keyframe animation names shared by the stylesheet and components. */
object Anim {
    val spin = AnimationName.named("spin")
    val rowIn = AnimationName.named("row-in")
    val toolIn = AnimationName.named("tool-in")
    val pop = AnimationName.named("pop")
    val fade = AnimationName.named("fade")
    val fadeUp = AnimationName.named("fade-up")
    val slideUp = AnimationName.named("slide-up")
    val toastIn = AnimationName.named("toast-in")
    val shimmer = AnimationName.named("shimmer")
    val grow = AnimationName.named("grow")
    val fill = AnimationName.named("fill")
    val flash = AnimationName.named("flash")
    val ringFlash = AnimationName.named("ring-flash")
    val shake = AnimationName.named("shake")
    val leave = AnimationName.named("leave")
    val pulse = AnimationName.named("pulse")
}

private fun c(name: String) = StyleSelector.className(name)
private fun el(element: StyleElement) = StyleSelector.element(element)
private fun data(name: String) = StyleAttribute.data(name)
private fun m() = Modifier()
private fun Modifier.flexRow(gap: String? = null): Modifier =
    display(Display.Flex).alignItems(AlignItems.Center).let { if (gap != null) it.gap(gap) else it }
private fun Modifier.grid(): Modifier = display(Display.Grid)
private fun Modifier.center(): Modifier = display(Display.Grid).style("place-items", "center")
private fun Modifier.anim(
    name: AnimationName,
    duration: AnimationDuration = AnimationDuration.Medium,
    easing: AnimationEasing = AnimationEasing.Ease,
    count: AnimationIterationCount = AnimationIterationCount.Once,
): Modifier = animation(name, duration, easing, iterationCount = count, fillMode = AnimationFillMode.Both)

/** The whole Ledgerly design system, written as typed Summon rules. */
@Composable
fun LedgerlyStyles() {
    TypedStyleSheet {
        base()
        keyframes()
        icons()
        shell()
        controls()
        dataDisplay()
        forms()
        feedback()
        adaptive()
        screens()
    }
}

private fun TypedStyleSheetScope.base() {
    fontFace("Inter", FontSource("/fonts/inter.woff2", FontFormat.Woff2), weight = 100..900, display = FontDisplay.Block)
    // Theme tokens live on <html>; DocumentAttributes("data-theme" to "dark") switches every window at once.
    rule(StyleSelector.Root, m().cssVars(Tok.light).style("color-scheme", "light"))
    rule(el(StyleElement.Html).attribute(data("theme"), "dark"), m().cssVars(Tok.dark).style("color-scheme", "dark"))
    rule(StyleSelector.Universal, m().boxSizing(BoxSizing.BorderBox))
    rule(el(StyleElement.Html).or(el(StyleElement.Body)), m().margin(0).height("100%"))
    rule(el(StyleElement.Body), m().fontFamily(Tok.font).fontSize(14).lineHeight(1.45).backgroundColor(Tok.bg).color(Tok.text)
        .style("-webkit-font-smoothing", "antialiased").transition("background-color .35s ease, color .35s ease"))
    rule(el(StyleElement.Button), m().style("font", "inherit").color("inherit"))
    rule(c("lroot"), m().color(Tok.text).backgroundColor(Tok.bg).minHeight("100vh").transition("background-color .35s ease, color .35s ease"))
    rule(c("num"), m().style("font-variant-numeric", "tabular-nums"))
    rule(c("mono"), m().fontFamily(Tok.mono).fontSize(12.5).color(Tok.text2))
}

private fun TypedStyleSheetScope.keyframes() {
    keyframes(Anim.spin) { to(m().transform("rotate(360deg)")) }
    keyframes(Anim.rowIn) { from(m().opacity(0f).transform("translateY(4px)")); to(m().opacity(1f).transform("none")) }
    keyframes(Anim.toolIn) { from(m().opacity(0f).transform("translateY(6px) scale(.96)")); to(m().opacity(1f).transform("none")) }
    keyframes(Anim.pop) { from(m().opacity(0f).transform("translateY(-4px) scale(.98)")); to(m().opacity(1f).transform("none")) }
    keyframes(Anim.fade) { from(m().opacity(0f)); to(m().opacity(1f)) }
    keyframes(Anim.fadeUp) { from(m().opacity(0f).transform("translateY(6px)")); to(m().opacity(1f).transform("none")) }
    keyframes(Anim.slideUp) { from(m().opacity(0f).transform("translate(-50%, 18px)")); to(m().opacity(1f).transform("translate(-50%, 0)")) }
    keyframes(Anim.toastIn) { from(m().opacity(0f).transform("translateY(12px) scale(.97)")); to(m().opacity(1f).transform("none")) }
    keyframes(Anim.shimmer) { from(m().style("background-position", "200% 0")); to(m().style("background-position", "-200% 0")) }
    keyframes(Anim.grow) { from(m().transform("scaleY(0)")); to(m().transform("scaleY(1)")) }
    keyframes(Anim.fill) { from(m().transform("scaleX(0)")); to(m().transform("scaleX(1)")) }
    keyframes(Anim.flash) { from(m().backgroundColor("rgba(124, 119, 255, .35)")); to(m().backgroundColor("transparent")) }
    keyframes(Anim.ringFlash) { from(m().boxShadow("0 0 0 4px rgba(91, 85, 240, .45)")); to(m().boxShadow("0 0 0 0 rgba(91, 85, 240, 0)")) }
    keyframes(Anim.shake) { frame(25, m().transform("translateX(-3px)")); frame(75, m().transform("translateX(3px)")); to(m().transform("none")) }
    keyframes(Anim.leave) { to(m().opacity(0f).transform("translateX(60px) scale(.9)")) }
    keyframes(Anim.pulse) { frame(50, m().opacity(0.35f)) }
}

private fun TypedStyleSheetScope.icons() {
    rule(c("ico"), m().display(Display.InlineFlex).style("flex", "none").lineHeight(0))
}

private fun TypedStyleSheetScope.shell() {
    rule(c("app"), m().grid().gridTemplateColumns("252px 1fr").height("100vh"))
    rule(c("sidebar"), m().backgroundColor(Tok.surface).style("border-right", "1px solid ${Tok.border}").display(Display.Flex)
        .flexDirection(FlexDirection.Column).padding("18px 14px").gap("6px"))
    rule(c("brand"), m().flexRow("10px").padding("4px 8px 14px"))
    rule(c("logo"), m().width(32).height(32).borderRadius(9).backgroundImage(Tok.brand).center().color("#fff").fontWeight(800)
        .fontSize(16).boxShadow("0 6px 14px -4px rgba(91, 85, 240, .55)"))
    rule(c("brand-name"), m().fontWeight(700).fontSize(17).letterSpacing("-.3px"))
    rule(c("workspace"), m().flexRow("10px").padding(10).border("1px", "solid", Tok.border).borderRadius(12).marginBottom(12)
        .backgroundColor(Tok.surface2))
    rule(c("ws-mark"), m().width(28).height(28).borderRadius(8).backgroundColor("#0f766e").color("#fff").fontWeight(700).center().fontSize(12))
    rule(c("ws-name"), m().fontWeight(600).fontSize(13))
    rule(c("ws-plan"), m().color(Tok.muted).fontSize(12))
    rule(c("ws-text").or(c("user-text")), m().display(Display.Flex).flexDirection(FlexDirection.Column).lineHeight(1.25))
    rule(c("ws-text"), m().flex("1"))
    rule(c("nav-label"), m().fontSize(11).textTransform(TextTransform.Uppercase).letterSpacing(".08em").color(Tok.faint).fontWeight(600).padding("12px 10px 6px"))
    rule(c("nav-item"), m().flexRow("11px").padding("9px 10px").borderRadius(10).color(Tok.text2).fontWeight(500).cursor(Cursor.Pointer)
        .transition("background .15s, color .15s"))
    rule(c("nav-item").pseudoClass(StylePseudoClass.Hover), m().backgroundColor(Tok.slateSoft))
    rule(c("nav-item").withClass("active"), m().backgroundColor(Tok.accentSoft).color(Tok.accentInk).fontWeight(600))
    rule(c("count"), m().marginLeft("auto").fontSize(11).fontWeight(600).backgroundColor(Tok.redSoft).color(Tok.red).padding("1px 7px").borderRadius(999))
    rule(c("sidebar-foot"), m().marginTop("auto").flexRow("10px").padding(10).style("border-top", "1px solid ${Tok.border}"))
    rule(c("user-name"), m().fontWeight(600).fontSize(13))
    rule(c("user-mail"), m().color(Tok.muted).fontSize(12))
    rule(c("main"), m().display(Display.Flex).flexDirection(FlexDirection.Column).minWidth(0).overflow(Overflow.Hidden))
    rule(c("topbar"), m().height(64).style("flex", "none").flexRow("14px").padding("0 28px").style("border-bottom", "1px solid ${Tok.border}")
        .backgroundColor(Tok.surface))
    rule(c("search"), m().flexRow("10px").width(360).height(38).padding("0 12px").border("1px", "solid", Tok.border).borderRadius(10)
        .color(Tok.faint).backgroundColor(Tok.surface2))
    rule(c("search-text"), m().flex("1").whiteSpace(WhiteSpace.NoWrap))
    rule(c("kbd"), m().fontSize(11).fontWeight(600).color(Tok.muted).border("1px", "solid", Tok.borderStrong).style("border-bottom-width", "2px")
        .borderRadius(6).padding("1px 6px").backgroundColor(Tok.surface))
    rule(c("spacer").or(c("grow")), m().flex("1"))
    rule(c("icon-btn"), m().width(38).height(38).center().borderRadius(10).border("1px", "solid", Tok.border).backgroundColor(Tok.surface)
        .color(Tok.text2).cursor(Cursor.Pointer).position(Position.Relative))
    rule(c("dot"), m().position(Position.Absolute).top("8px").right("9px").width(7).height(7).borderRadius("50%").backgroundColor(Tok.red)
        .boxShadow("0 0 0 2px ${Tok.surface}"))
    rule(c("content"), m().flex("1").overflow(Overflow.Auto).padding("28px 32px 40px"))
    rule(c("page-head"), m().display(Display.Flex).alignItems(AlignItems.FlexEnd).gap("16px").marginBottom(22))
    rule(c("crumb"), m().color(Tok.muted).fontSize(13).fontWeight(500).marginBottom(4))
    rule(el(StyleElement.Heading1), m().fontSize(26).fontWeight(700).letterSpacing("-.6px").margin(0))
    rule(c("sub"), m().color(Tok.muted).marginTop(4).fontSize(14))
    rule(c("avatar"), m().width(32).height(32).borderRadius("50%").center().color("#fff").fontWeight(650).fontSize(12).style("flex", "none"))
    rule(c("avatar").withClass("lg"), m().width(38).height(38).fontSize(13))
    listOf("#6366f1, #8b5cf6", "#0ea5e9, #2563eb", "#10b981, #059669", "#f59e0b, #ea580c",
        "#ec4899, #db2777", "#14b8a6, #0f766e", "#64748b, #334155", "#f43f5e, #be123c").forEachIndexed { i, pair ->
        rule(c("c$i"), m().backgroundImage("linear-gradient(135deg, $pair)"))
    }
}

private fun TypedStyleSheetScope.controls() {
    rule(c("btn"), m().display(Display.InlineFlex).alignItems(AlignItems.Center).justifyContent(JustifyContent.Center).gap("8px").height(38)
        .padding("0 14px").borderRadius(10).border("1px", "solid", Tok.borderStrong).backgroundColor(Tok.surface).color(Tok.text).fontWeight(600)
        .fontSize(13.5).cursor(Cursor.Pointer).boxShadow(Tok.shadowSm).whiteSpace(WhiteSpace.NoWrap).style("user-select", "none")
        .transition("transform .12s ease, box-shadow .15s ease, background .15s ease, border-color .15s"))
    rule(c("btn").pseudoClass(StylePseudoClass.Hover), m().borderColor(Tok.faint))
    rule(c("btn").pseudoClass(StylePseudoClass.Active), m().transform("translateY(1px)"))
    rule(c("btn").withClass("primary"), m().style("border", "0").color("#fff").backgroundImage(Tok.primary)
        .boxShadow("0 1px 0 rgba(255,255,255,.25) inset, 0 6px 14px -6px rgba(82, 73, 234, .7)"))
    rule(c("btn").withClass("subtle"), m().backgroundColor("transparent").borderColor("transparent").boxShadow("none").color(Tok.text2))
    rule(c("btn").withClass("subtle").pseudoClass(StylePseudoClass.Hover), m().backgroundColor(Tok.slateSoft))
    rule(c("btn").withClass("lg"), m().height(46).padding("0 20px").fontSize(15).borderRadius(12))
    rule(c("btn").withClass("block"), m().width("100%"))
    rule(c("btn").withClass("sm"), m().height(32).padding("0 11px").fontSize(12.5).borderRadius(8))
    rule(c("btn").withClass("busy"), m().opacity(0.85f).cursor(Cursor.Progress))
    rule(c("spinner"), m().width(15).height(15).borderRadius("50%").border("2px", "solid", "currentColor").style("border-right-color", "transparent")
        .style("flex", "none").anim(Anim.spin, AnimationDuration.Slow, AnimationEasing.Linear, AnimationIterationCount.Infinite))
    rule(c("tabs"), m().display(Display.InlineFlex).gap("4px").padding(4).borderRadius(11).backgroundColor(Tok.slateSoft))
    rule(c("tab"), m().height(32).padding("0 14px").borderRadius(8).display(Display.InlineFlex).alignItems(AlignItems.Center).fontWeight(600)
        .fontSize(13).color(Tok.muted).cursor(Cursor.Pointer))
    rule(c("tab").withClass("on"), m().backgroundColor(Tok.surface).color(Tok.text).boxShadow(Tok.shadowSm))
    rule(c("chips"), m().display(Display.Flex).gap("8px"))
    rule(c("chip"), m().height(34).padding("0 12px").borderRadius(9).border("1px", "solid", Tok.borderStrong).display(Display.InlineFlex)
        .alignItems(AlignItems.Center).fontWeight(600).fontSize(13).cursor(Cursor.Pointer).backgroundColor(Tok.surface).color(Tok.text2))
    rule(c("chip").withClass("on"), m().borderColor(Tok.accent).backgroundColor(Tok.accentSoft).color(Tok.accentInk).boxShadow(Tok.ring))
    rule(c("switch"), m().width(40).height(23).borderRadius(999).backgroundColor(Tok.borderStrong).position(Position.Relative)
        .cursor(Cursor.Pointer).transition("background .2s").style("flex", "none"))
    rule(c("switch").withClass("on"), m().backgroundColor(Tok.accent))
    rule(c("knob"), m().position(Position.Absolute).top("3px").left("3px").width(17).height(17).borderRadius("50%").backgroundColor("#fff")
        .boxShadow("0 1px 3px rgba(0,0,0,.25)").transition("transform .2s"))
    rule(c("switch").withClass("on").descendant(c("knob")), m().transform("translateX(17px)"))
}

private fun TypedStyleSheetScope.dataDisplay() {
    rule(c("card"), m().backgroundColor(Tok.surface).border("1px", "solid", Tok.border).borderRadius(14).boxShadow(Tok.shadowSm)
        .transition("background-color .35s, border-color .35s"))
    rule(c("card-head"), m().flexRow("10px").padding("16px 18px 0"))
    rule(c("card-title"), m().fontWeight(650).fontSize(14.5))
    rule(c("card-sub"), m().color(Tok.muted).fontSize(12.5))
    rule(c("card-body"), m().padding("16px 18px 18px"))
    rule(c("grid"), m().grid().gap("16px"))
    rule(c("kpis"), m().gridTemplateColumns("repeat(4, 1fr)").marginBottom(18))
    rule(c("kpi"), m().padding("16px 18px"))
    rule(c("kpi-label"), m().color(Tok.muted).fontSize(12.5).fontWeight(550).flexRow("7px"))
    rule(c("kpi-value"), m().fontSize(26).fontWeight(700).letterSpacing("-.7px").marginTop(6).style("font-variant-numeric", "tabular-nums"))
    rule(c("kpi-foot"), m().flexRow("8px").marginTop(6).fontSize(12.5).color(Tok.muted))
    rule(c("delta"), m().fontWeight(650).fontSize(12).padding("1px 7px").borderRadius(999))
    rule(c("delta").withClass("up"), m().color(Tok.green).backgroundColor(Tok.greenSoft))
    rule(c("delta").withClass("down"), m().color(Tok.red).backgroundColor(Tok.redSoft))
    rule(c("kpi-ico"), m().width(26).height(26).borderRadius(8).center())
    for ((tone, fg, bg) in listOf(Triple("violet", Tok.accent, Tok.accentSoft), Triple("red", Tok.red, Tok.redSoft),
        Triple("green", Tok.green, Tok.greenSoft), Triple("blue", Tok.blue, Tok.blueSoft))) {
        rule(c("kpi-ico").withClass(tone), m().color(fg).backgroundColor(bg))
    }
    rule(c("pill"), m().display(Display.InlineFlex).alignItems(AlignItems.Center).gap("6px").height(24).padding("0 9px").borderRadius(999)
        .fontSize(12).fontWeight(600).whiteSpace(WhiteSpace.NoWrap))
    rule(c("pill-dot"), m().width(6).height(6).borderRadius("50%").backgroundColor("currentColor"))
    for ((tone, fg, bg) in listOf(Triple("overdue", Tok.red, Tok.redSoft), Triple("paid", Tok.green, Tok.greenSoft),
        Triple("sent", Tok.blue, Tok.blueSoft), Triple("draft", Tok.muted, Tok.slateSoft), Triple("due", Tok.amber, Tok.amberSoft),
        Triple("accent", Tok.accentInk, Tok.accentSoft))) {
        rule(c("pill").withClass(tone), m().color(fg).backgroundColor(bg))
    }
    rule(c("pill").withClass("clickable"), m().cursor(Cursor.Pointer))
    rule(c("table-card"), m().overflow(Overflow.Hidden))
    rule(c("tbl"), m().width("100%").style("border-collapse", "collapse"))
    rule(c("tbl").descendant(el(StyleElement.TableHeader)), m().textAlign(TextAlign.Left).fontSize(11.5).textTransform(TextTransform.Uppercase)
        .letterSpacing(".06em").color(Tok.muted).fontWeight(600).padding("11px 18px").backgroundColor(Tok.surface2)
        .style("border-bottom", "1px solid ${Tok.border}"))
    rule(c("tbl").descendant(el(StyleElement.TableCell)), m().padding("12px 18px").style("border-bottom", "1px solid ${Tok.border}")
        .style("vertical-align", "middle"))
    rule(c("tbl").descendant(el(StyleElement.TableBody)).child(el(StyleElement.TableRow)), m().anim(Anim.rowIn, AnimationDuration.Fast))
    rule(c("tbl").descendant(el(StyleElement.TableBody)).child(el(StyleElement.TableRow)).pseudoClass(StylePseudoClass.Hover),
        m().backgroundColor(Tok.surface2))
    rule(c("right"), m().textAlign(TextAlign.Right))
    rule(c("amount"), m().fontWeight(650).style("font-variant-numeric", "tabular-nums"))
    rule(c("who"), m().flexRow("11px"))
    rule(c("who-text"), m().display(Display.Flex).flexDirection(FlexDirection.Column).lineHeight(1.3))
    rule(c("who-name"), m().fontWeight(600))
    rule(c("who-sub"), m().color(Tok.muted).fontSize(12.5))
    rule(c("list-row"), m().flexRow("12px").padding("10px 0").style("border-bottom", "1px solid ${Tok.border}"))
    rule(c("list-row").pseudoClass(StylePseudoClass.LastChild), m().style("border-bottom", "0"))
    rule(c("bars"), m().display(Display.Flex).alignItems(AlignItems.FlexEnd).gap("14px").height(190).padding("6px 4px 0"))
    rule(c("bar-col"), m().flex("1").display(Display.Flex).flexDirection(FlexDirection.Column).alignItems(AlignItems.Center).gap("8px")
        .height("100%").justifyContent(JustifyContent.FlexEnd))
    rule(c("bar"), m().width("100%").maxWidth(46).borderRadius("8px 8px 4px 4px").backgroundImage("linear-gradient(180deg, #8b85ff 0%, #5b55f0 100%)")
        .style("transform-origin", "bottom").anim(Anim.grow, AnimationDuration.Medium, AnimationEasing.EaseOut))
    rule(c("bar").withClass("alt"), m().backgroundImage("linear-gradient(180deg, #c4c1ff, #a5a1ff)"))
    rule(c("bar").withClass("warn"), m().backgroundImage("linear-gradient(180deg, #fbbf24, #f59e0b)"))
    rule(c("bar-lbl"), m().fontSize(12).color(Tok.muted).fontWeight(550))
    rule(c("bar-val"), m().fontSize(11.5).fontWeight(650).color(Tok.text2).style("font-variant-numeric", "tabular-nums"))
    rule(c("aging-row"), m().grid().gridTemplateColumns("110px 1fr 90px").alignItems(AlignItems.Center).gap("12px").padding("9px 0"))
    rule(c("track"), m().height(10).borderRadius(999).backgroundColor(Tok.slateSoft).overflow(Overflow.Hidden))
    rule(c("track-fill"), m().display(Display.Block).height("100%").borderRadius(999).style("transform-origin", "left")
        .anim(Anim.fill, AnimationDuration.Slow, AnimationEasing.EaseOut))
    rule(c("skel"), m().borderRadius(8).backgroundImage("linear-gradient(90deg, ${Tok.slateSoft} 0%, ${Tok.surface} 50%, ${Tok.slateSoft} 100%)")
        .style("background-size", "200% 100%").anim(Anim.shimmer, AnimationDuration.Slow, AnimationEasing.Linear, AnimationIterationCount.Infinite))
    rule(c("widgets"), m().gridTemplateColumns("1.35fr 1fr"))
    rule(c("widget"), m().minHeight(300).display(Display.Flex).flexDirection(FlexDirection.Column).anim(Anim.fadeUp))
    rule(c("fade-up"), m().anim(Anim.fadeUp))
}

private fun TypedStyleSheetScope.forms() {
    rule(c("form-grid"), m().grid().gridTemplateColumns("1fr 1fr").gap("8px 16px"))
    rule(c("field"), m().display(Display.Flex).flexDirection(FlexDirection.Column).gap("7px"))
    rule(c("field").withClass("full"), m().style("grid-column", "1 / -1"))
    rule(c("field-label"), m().fontWeight(600).fontSize(13).color(Tok.text2).flexRow("8px"))
    rule(c("opt"), m().color(Tok.faint).fontWeight(500))
    // Summon's TextField ships inline defaults; these rules restyle it for Ledgerly.
    val input = c("input-wrap").descendant(el(StyleElement.Input))
    rule(input, m().width("100%").height(42).padding("0 13px").borderRadius(10).border("1px", "solid", Tok.borderStrong)
        .backgroundColor(Tok.surface).fontSize(14).color(Tok.text).style("outline", "none").fontFamily(Tok.font)
        .transition("border-color .15s, box-shadow .15s").margin(0), StyleRulePriority.Important)
    rule(input.pseudoClass(StylePseudoClass.Focus), m().borderColor(Tok.accent).boxShadow(Tok.ring), StyleRulePriority.Important)
    rule(input.pseudoElement(StylePseudoElement.Placeholder), m().color(Tok.faint))
    rule(c("field").withClass("error").descendant(el(StyleElement.Input)), m().borderColor(Tok.red).boxShadow("0 0 0 4px rgba(217, 53, 75, .12)"), StyleRulePriority.Important)
    rule(c("field").withClass("ok").descendant(el(StyleElement.Input)), m().borderColor("#7fcfb0"), StyleRulePriority.Important)
    rule(c("field-msg"), m().fontSize(12.5).fontWeight(550).flexRow("6px").minHeight(18).color(Tok.muted))
    rule(c("field").withClass("error").descendant(c("field-msg")), m().color(Tok.red).anim(Anim.shake, AnimationDuration.Fast))
    rule(c("field").withClass("ok").descendant(c("field-msg")), m().color(Tok.green))
    rule(c("field-msg").descendant(c("spinner")), m().width(12).height(12))
    rule(c("input-wrap"), m().position(Position.Relative))
    rule(c("prefix"), m().position(Position.Absolute).left("13px").top("50%").transform("translateY(-50%)").color(Tok.muted).fontWeight(600)
        .pointerEvents(PointerEvents.None).zIndex(1))
    rule(c("has-prefix").descendant(el(StyleElement.Input)), m().style("padding-left", "28px"), StyleRulePriority.Important)
    rule(c("form-foot"), m().flexRow("10px").padding("16px 18px").style("border-top", "1px solid ${Tok.border}").backgroundColor(Tok.surface2)
        .borderRadius("0 0 14px 14px"))
    rule(c("dirty"), m().flexRow("7px").fontSize(12.5).fontWeight(600).color(Tok.amber))
    rule(c("dirty-dot"), m().width(8).height(8).borderRadius("50%").backgroundColor(Tok.amber).boxShadow("0 0 0 3px ${Tok.amberSoft}"))
    rule(c("saved"), m().flexRow("7px").fontSize(12.5).fontWeight(600).color(Tok.muted))
    rule(c("form-error"), m().color(Tok.red))
}

private fun TypedStyleSheetScope.feedback() {
    rule(c("toasts"), m().position(Position.Fixed).right("24px").bottom("24px").display(Display.Flex).flexDirection(FlexDirection.Column)
        .gap("10px").zIndex(60))
    rule(c("toast"), m().flexRow("12px").minWidth(300).maxWidth(420).padding("12px 16px").borderRadius(12).backgroundColor(Tok.surface)
        .border("1px", "solid", Tok.border).boxShadow(Tok.shadowLg).fontWeight(550).anim(Anim.toastIn, AnimationDuration.Medium, AnimationEasing.EaseOut))
    rule(c("t-ico"), m().width(28).height(28).borderRadius(8).center().backgroundColor(Tok.greenSoft).color(Tok.green).style("flex", "none"))
    rule(c("toast").withClass("info").descendant(c("t-ico")), m().backgroundColor(Tok.accentSoft).color(Tok.accent))
    rule(c("toast-text"), m().display(Display.Flex).flexDirection(FlexDirection.Column).lineHeight(1.3))
    rule(c("toast-sub"), m().color(Tok.muted).fontSize(12.5).fontWeight(500))
    rule(c("notice"), m().display(Display.Flex).gap("12px").alignItems(AlignItems.FlexStart).padding("12px 14px").borderRadius(12)
        .fontWeight(550).marginTop(16).anim(Anim.fadeUp))
    rule(c("notice").withClass("ok"), m().backgroundColor(Tok.greenSoft).color(Tok.green))
    rule(c("notice").withClass("err"), m().backgroundColor(Tok.redSoft).color(Tok.red))
    rule(c("notice").withClass("info"), m().backgroundColor(Tok.accentSoft).color(Tok.accentInk))
    rule(c("error-card"), m().flex("1").display(Display.Flex).flexDirection(FlexDirection.Column).alignItems(AlignItems.Center)
        .justifyContent(JustifyContent.Center).textAlign(TextAlign.Center).gap("10px").padding(24).anim(Anim.fadeUp))
    rule(c("error-ico"), m().width(48).height(48).borderRadius(14).center().backgroundColor(Tok.redSoft).color(Tok.red).marginBottom(4))
    rule(c("error-title"), m().fontWeight(700).fontSize(15.5))
    rule(c("error-sub"), m().color(Tok.muted).maxWidth(320))
}

private fun TypedStyleSheetScope.adaptive() {
    rule(c("toolbar"), m().flexRow("8px").padding("12px 14px").style("border-bottom", "1px solid ${Tok.border}").style("flex-wrap", "wrap"))
    rule(c("tool"), m().display(Display.InlineFlex).alignItems(AlignItems.Center).border("1px", "solid", Tok.borderStrong).backgroundColor(Tok.surface)
        .borderRadius(10).boxShadow(Tok.shadowSm).overflow(Overflow.Hidden).anim(Anim.toolIn, AnimationDuration.Medium, AnimationEasing.EaseOut))
    rule(c("tool").withClass("pinned"), m().borderColor("#b3b0f7").backgroundColor(Tok.accentSoft))
    rule(c("tool").withClass("macro"), m().borderColor("transparent").backgroundImage(Tok.primary).color("#fff"))
    rule(c("tool-main"), m().display(Display.InlineFlex).alignItems(AlignItems.Center).gap("8px").height(36).padding("0 12px").fontWeight(600)
        .fontSize(13).cursor(Cursor.Pointer).style("border", "0").backgroundColor("transparent").color("inherit"))
    rule(c("tool-pin"), m().width(30).height(36).center().style("border", "0").style("border-left", "1px solid ${Tok.border}")
        .backgroundColor("transparent").color(Tok.faint).cursor(Cursor.Pointer))
    rule(c("tool").withClass("pinned").descendant(c("tool-pin")), m().color(Tok.accent))
    rule(c("tool").withClass("macro").descendant(c("tool-pin")), m().color("rgba(255,255,255,.85)").style("border-left-color", "rgba(255,255,255,.2)"))
    rule(c("overflow"), m().position(Position.Relative))
    rule(c("overflow-menu"), m().position(Position.Absolute).top("44px").left("0").minWidth(230).backgroundColor(Tok.surface)
        .border("1px", "solid", Tok.border).borderRadius(12).boxShadow(Tok.shadowLg).padding(6).zIndex(30).anim(Anim.pop, AnimationDuration.Fast))
    rule(c("menu-item"), m().flexRow("10px").padding("9px 10px").borderRadius(8).fontWeight(500).cursor(Cursor.Pointer).color(Tok.text2))
    rule(c("menu-item").pseudoClass(StylePseudoClass.Hover), m().backgroundColor(Tok.slateSoft).color(Tok.text))
    rule(c("view-chips"), m().flexRow("8px").color(Tok.muted).fontSize(12.5))
    rule(c("add-action"), m().display(Display.InlineFlex).alignItems(AlignItems.Center).gap("7px").height(36).padding("0 12px").borderRadius(10)
        .border("1px", "dashed", Tok.borderStrong).color(Tok.accentInk).fontWeight(600).fontSize(13).backgroundColor("transparent").cursor(Cursor.Pointer))
    rule(c("add-action").pseudoClass(StylePseudoClass.Hover), m().backgroundColor(Tok.accentSoft).borderColor(Tok.accent))
    rule(c("hud"), m().display(Display.InlineFlex).alignItems(AlignItems.Center).gap("10px").height(34).padding("0 12px").borderRadius(999)
        .backgroundColor("#0e1525").color("#e6e9f2").fontSize(12.5).fontWeight(600).boxShadow("0 6px 16px -6px rgba(14, 21, 37, .6)")
        .style("font-variant-numeric", "tabular-nums"))
    rule(c("hud-seg"), m().display(Display.InlineFlex).alignItems(AlignItems.Center).gap("6px"))
    rule(c("hud-sep"), m().width(1).height(14).backgroundColor("rgba(255,255,255,.18)"))
    rule(c("hud-live"), m().width(7).height(7).borderRadius("50%").backgroundColor("#34d399").boxShadow("0 0 0 3px rgba(52, 211, 153, .25)"))
    rule(c("hud-value"), m().color("#fff").fontWeight(750))
    rule(c("hud-zero"), m().color("#6ee7b7").fontWeight(750))

    // summon-adaptive's RoutineSuggestion and AdaptiveCommandBar, restyled through their data attributes.
    val routine = StyleSelector.Universal.attribute(data("adaptive-routine"))
    rule(routine, m().position(Position.Fixed).left("50%").bottom("28px").zIndex(40).display(Display.Flex).alignItems(AlignItems.Center)
        .gap("12px").padding("10px 10px 10px 18px").borderRadius(14).backgroundColor("#0e1525").color("#fff")
        .boxShadow("0 18px 40px -12px rgba(14, 21, 37, .55)").fontWeight(600).fontSize(14)
        .anim(Anim.slideUp, AnimationDuration.Medium, AnimationEasing.EaseOut), StyleRulePriority.Important)
    val routineButton = routine.descendant(el(StyleElement.Button))
    rule(routineButton, m().height(34).padding("0 14px").borderRadius(9).fontWeight(650).fontSize(13).style("border", "0")
        .cursor(Cursor.Pointer).backgroundColor("transparent").color("rgba(255,255,255,.7)").boxShadow("none"), StyleRulePriority.Important)
    rule(routine.child(StyleSelector.Universal.pseudoClass(StylePseudoClass.NthChild.index(2))), m().backgroundColor("#fff").color("#0e1525"), StyleRulePriority.Important)

    val palette = StyleSelector.Universal.attribute(data("adaptive-command-bar"))
    rule(palette, m().position(Position.Fixed).style("inset", "0").zIndex(50).display(Display.Flex).flexDirection(FlexDirection.Column)
        .alignItems(AlignItems.Center).style("padding-top", "18vh").backgroundColor("rgba(14, 21, 37, .38)").backdropBlur("3px")
        .gap("0").anim(Anim.fade, AnimationDuration.Fast), StyleRulePriority.Important)
    rule(palette.child(StyleSelector.Universal), m().width(640), StyleRulePriority.Important)
    rule(palette.child(el(StyleElement.Div)).pseudoClass(StylePseudoClass.FirstChild), m().display(Display.Flex).alignItems(AlignItems.Center)
        .gap("8px").backgroundColor(Tok.surface).borderRadius(16).padding("10px 10px 10px 18px").boxShadow(Tok.shadowLg)
        .border("1px", "solid", Tok.border).anim(Anim.pop, AnimationDuration.Fast), StyleRulePriority.Important)
    rule(palette.descendant(el(StyleElement.Input)), m().flex("1").height(46).fontSize(17).color(Tok.text).style("border", "0")
        .style("outline", "none").boxShadow("none").backgroundColor("transparent").fontFamily(Tok.font).padding(0), StyleRulePriority.Important)
    rule(palette.descendant(el(StyleElement.Button)), m().height(36).padding("0 14px").borderRadius(9).fontWeight(650).fontSize(13)
        .style("border", "0").cursor(Cursor.Pointer).backgroundColor("transparent").color(Tok.muted).boxShadow("none"), StyleRulePriority.Important)
    rule(palette.descendant(el(StyleElement.Input)).adjacentSibling(el(StyleElement.Button)), m().backgroundImage(Tok.primary).color("#fff"), StyleRulePriority.Important)
    rule(palette.descendant(StyleSelector.Universal.attribute(StyleAttribute.Role, "alert")), m().marginTop(10).backgroundColor(Tok.amberSoft)
        .color(Tok.amber).borderRadius(12).padding("12px 18px").fontWeight(600).fontSize(14).anim(Anim.fadeUp, AnimationDuration.Fast), StyleRulePriority.Important)
    rule(c("cmd-host").child(el(StyleElement.Button)), m().display(Display.None), StyleRulePriority.Important)
}

private fun TypedStyleSheetScope.screens() {
    // Login
    rule(c("login"), m().grid().gridTemplateColumns("1.05fr 1fr").height("100vh"))
    rule(c("login-art"), m().position(Position.Relative).overflow(Overflow.Hidden).color("#fff").padding("48px 56px").display(Display.Flex)
        .flexDirection(FlexDirection.Column).backgroundImage("radial-gradient(1200px 600px at 10% 0%, #6d5efc 0%, transparent 60%), " +
            "radial-gradient(900px 600px at 100% 100%, #c026d3 0%, transparent 55%)").backgroundColor("#1b1550"))
    rule(c("login-art").descendant(c("logo")), m().backgroundColor("rgba(255,255,255,.16)").boxShadow("inset 0 0 0 1px rgba(255,255,255,.25)"))
    rule(c("art-quote"), m().marginTop("auto").maxWidth(480))
    rule(c("art-q"), m().fontSize(30).fontWeight(650).letterSpacing("-.8px").lineHeight(1.2))
    rule(c("art-by"), m().marginTop(18).flexRow("12px").color("rgba(255,255,255,.8)"))
    rule(c("art-card"), m().position(Position.Absolute).right("48px").top("140px").width(380).backgroundColor("rgba(255,255,255,.1)")
        .border("1px", "solid", "rgba(255,255,255,.18)").borderRadius(18).padding(18).backdropBlur("12px").transform("rotate(-4deg)")
        .boxShadow("0 30px 60px -20px rgba(0,0,0,.4)"))
    rule(c("art-row"), m().display(Display.Flex).justifyContent(JustifyContent.SpaceBetween).padding("10px 0").fontWeight(550)
        .style("border-bottom", "1px solid rgba(255,255,255,.12)"))
    rule(c("art-row").pseudoClass(StylePseudoClass.LastChild), m().style("border-bottom", "0"))
    rule(c("login-panel"), m().display(Display.Flex).alignItems(AlignItems.Center).justifyContent(JustifyContent.Center).backgroundColor(Tok.surface))
    rule(c("login-box"), m().width(400))
    rule(c("passkey-hero"), m().width(64).height(64).borderRadius(18).center().backgroundColor(Tok.accentSoft).color(Tok.accent).marginBottom(22))
    rule(c("divider"), m().flexRow("12px").color(Tok.faint).fontSize(12).fontWeight(600).margin("18px 0").textTransform(TextTransform.Uppercase).letterSpacing(".08em"))
    rule(c("divider-line"), m().flex("1").height(1).backgroundColor(Tok.border))
    rule(c("fine"), m().color(Tok.muted).fontSize(12.5).marginTop(22).flexRow("8px"))
    // Paper invoice
    rule(c("paper"), m().backgroundColor("var(--paper)").borderRadius(12).border("1px", "solid", Tok.border).boxShadow(Tok.shadowMd).padding("26px 26px 22px"))
    rule(c("paper-head"), m().display(Display.Flex).justifyContent(JustifyContent.SpaceBetween).alignItems(AlignItems.FlexStart).marginBottom(22))
    rule(c("paper-brand"), m().flexRow("10px").fontWeight(700))
    rule(c("paper-no"), m().textAlign(TextAlign.Right))
    rule(c("lbl"), m().color(Tok.muted).fontSize(11.5).textTransform(TextTransform.Uppercase).letterSpacing(".08em").fontWeight(600).marginBottom(3))
    rule(c("val"), m().fontWeight(600))
    rule(c("paper-no").descendant(c("val")), m().fontWeight(700).fontSize(16))
    rule(c("paper-meta"), m().grid().gridTemplateColumns("1fr 1fr").gap("14px").padding("14px 0").style("border-top", "1px dashed ${Tok.borderStrong}")
        .style("border-bottom", "1px dashed ${Tok.borderStrong}").marginBottom(14))
    rule(c("line"), m().display(Display.Flex).justifyContent(JustifyContent.SpaceBetween).padding("8px 0").color(Tok.text2))
    rule(c("line").withClass("total"), m().style("border-top", "1px solid ${Tok.border}").marginTop(6).style("padding-top", "14px").fontWeight(750)
        .fontSize(20).color(Tok.text).letterSpacing("-.4px"))
    // Handoff
    rule(c("device"), m().display(Display.Flex).flexDirection(FlexDirection.Column).height("100vh").backgroundColor(Tok.bg))
    rule(c("device-bar"), m().flexRow("12px").padding("14px 20px").style("border-bottom", "1px solid ${Tok.border}").backgroundColor(Tok.surface))
    rule(c("device-body"), m().flex("1").overflow(Overflow.Auto).padding(20).display(Display.Flex).flexDirection(FlexDirection.Column).gap("16px"))
    rule(c("status-dot"), m().width(9).height(9).borderRadius("50%").backgroundColor(Tok.green).boxShadow("0 0 0 3px ${Tok.greenSoft}"))
    rule(c("status-dot").withClass("off"), m().backgroundColor(Tok.amber).boxShadow("0 0 0 3px ${Tok.amberSoft}"))
    rule(c("rev"), m().fontFamily(Tok.mono).fontSize(12).color(Tok.muted).backgroundColor(Tok.slateSoft).padding("3px 8px").borderRadius(6))
    rule(c("report"), m().borderRadius(12).border("1px", "solid", Tok.border).backgroundColor(Tok.surface).padding("14px 16px").anim(Anim.fadeUp))
    rule(c("report-title"), m().fontWeight(700).flexRow("8px").marginBottom(8))
    rule(c("report-line"), m().flexRow("8px").padding("4px 0").color(Tok.text2).fontSize(13))
    rule(c("report-key"), m().fontFamily(Tok.mono).fontSize(12.5).backgroundColor(Tok.slateSoft).padding("1px 7px").borderRadius(6).color(Tok.text))
    rule(c("flash"), m().borderRadius(10).anim(Anim.ringFlash, AnimationDuration.Slow, AnimationEasing.EaseOut))
    // Network inspector
    rule(c("inspector"), m().backgroundColor("#0e1525").color("#cfd6e6").borderRadius(14).boxShadow(Tok.shadowMd).overflow(Overflow.Hidden).fontSize(12.5))
    rule(c("insp-head"), m().flexRow("10px").padding("12px 16px").style("border-bottom", "1px solid rgba(255,255,255,.08)").color("#fff").fontWeight(650))
    rule(c("insp-count"), m().color("#a5b4fc").style("font-variant-numeric", "tabular-nums"))
    rule(c("insp-row"), m().grid().gridTemplateColumns("48px 1fr 54px 64px").gap("10px").padding("9px 16px")
        .style("border-bottom", "1px solid rgba(255,255,255,.05)").alignItems(AlignItems.Center).fontFamily(Tok.mono)
        .anim(Anim.flash, AnimationDuration.Slow, AnimationEasing.EaseOut))
    rule(c("insp-method"), m().color("#93c5fd").fontWeight(700))
    rule(c("insp-method").withClass("post"), m().color("#fcd34d"))
    rule(c("insp-ok"), m().color("#6ee7b7"))
    rule(c("insp-bad"), m().color("#fda4af"))
    rule(c("insp-ms"), m().color("#94a3b8").textAlign(TextAlign.Right))
    rule(c("insp-hdr"), m().style("grid-column", "2 / -1").color("#94a3b8").fontSize(11.5).marginTop("-4px"))
    rule(c("insp-empty"), m().padding("18px 16px").color("#7c879f"))
    rule(c("cache-note"), m().flexRow("8px").padding("10px 16px").color("#6ee7b7").backgroundColor("rgba(16, 185, 129, .08)").fontWeight(600)
        .anim(Anim.fade, AnimationDuration.Fast))
    // Cross-window
    rule(c("drag-card"), m().flexRow("12px").padding("12px 14px").borderRadius(12).border("1px", "solid", Tok.border).backgroundColor(Tok.surface)
        .boxShadow(Tok.shadowSm).cursor(Cursor.Grab).style("user-select", "none")
        .transition("transform .2s, box-shadow .2s, opacity .3s, border-color .2s, background-color .35s"))
    rule(c("drag-card").withClass("selected"), m().borderColor(Tok.accent).boxShadow(Tok.ring))
    rule(c("drag-card").withClass("dragging"), m().opacity(0.45f).transform("scale(.98)"))
    rule(c("drag-card").withClass("leaving"), m().animation(Anim.leave, AnimationDuration.Medium, AnimationEasing.Ease, fillMode = AnimationFillMode.Forwards))
    rule(c("grip"), m().color(Tok.faint))
    rule(c("card-text"), m().flex("1").display(Display.Flex).flexDirection(FlexDirection.Column).lineHeight(1.3))
    rule(c("drag-ghost"), m().position(Position.Fixed).zIndex(80).pointerEvents(PointerEvents.None).width(300).transform("translate(-30px, -24px) rotate(2deg)")
        .boxShadow(Tok.shadowLg).borderColor(Tok.accent).opacity(0.96f), StyleRulePriority.Important)
    rule(c("dropzone"), m().border("2px", "dashed", Tok.borderStrong).borderRadius(14).padding(16).display(Display.Flex)
        .flexDirection(FlexDirection.Column).gap("10px").transition("border-color .2s, background .2s").minHeight(120))
    rule(c("dropzone").withClass("armed"), m().borderColor(Tok.accent))
    rule(c("dropzone").withClass("hot"), m().borderColor(Tok.accent).backgroundColor(Tok.accentSoft).boxShadow(Tok.ring))
    rule(c("dz-empty"), m().color(Tok.muted).flexRow("10px").justifyContent(JustifyContent.Center).flex("1").fontWeight(550))
    rule(c("queue-item"), m().flexRow("10px").padding("9px 12px").borderRadius(10).backgroundColor(Tok.surface).border("1px", "solid", Tok.border)
        .anim(Anim.toolIn, AnimationDuration.Medium, AnimationEasing.EaseOut))
    rule(c("queue-name"), m().flex("1").fontWeight(600))
    rule(c("preview-shell"), m().height("100vh").display(Display.Flex).flexDirection(FlexDirection.Column).backgroundColor(Tok.bg))
    rule(c("preview-bar"), m().flexRow("10px").padding("14px 20px").style("border-bottom", "1px solid ${Tok.border}").backgroundColor(Tok.surface)
        .transition("background-color .35s, border-color .35s"))
    rule(c("preview-body"), m().flex("1").overflow(Overflow.Auto).padding(20).display(Display.Flex).flexDirection(FlexDirection.Column).gap("16px"))
    rule(c("live-badge"), m().display(Display.InlineFlex).alignItems(AlignItems.Center).gap("6px").fontSize(12).fontWeight(650).color(Tok.green)
        .backgroundColor(Tok.greenSoft).padding("3px 9px").borderRadius(999))
    rule(c("live-dot"), m().width(6).height(6).borderRadius("50%").backgroundColor("currentColor")
        .anim(Anim.pulse, AnimationDuration.VerySlow, AnimationEasing.Ease, AnimationIterationCount.Infinite))
}
