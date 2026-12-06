package codes.yousef.summon.components.foundation

import codes.yousef.summon.components.display.Text
import codes.yousef.summon.mountComposableRoot
import codes.yousef.summon.routing.RouteParams
import codes.yousef.summon.routing.RouterComponent
import codes.yousef.summon.routing.createRouter
import codes.yousef.summon.runtime.ImmediateScheduler
import codes.yousef.summon.state.mutableStateOf
import codes.yousef.summon.modifier.style
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Browser scenarios for 0.9.1.0 document and routing features, shared by the JS and WASM renderers. */
internal object DocumentDomScenarios {
    fun documentAttributesFollowTheComposition(rootId: String, rootAttribute: (String) -> String?) {
        val theme = mutableStateOf("light")
        val shown = mutableStateOf(true)
        val mounted = mountComposableRoot(rootId, ImmediateScheduler()) {
            if (shown.value) DocumentAttributes("data-theme" to theme.value)
        }
        try {
            assertEquals("light", rootAttribute("data-theme"))
            theme.value = "dark"
            assertEquals("dark", rootAttribute("data-theme"))
            shown.value = false
            assertNull(rootAttribute("data-theme"), "attributes are removed when the composable leaves")
        } finally {
            mounted.dispose()
        }
    }

    fun routerNavigatesWithQueryParameters(rootId: String, rootText: () -> String) {
        val router = createRouter {
            acceptQueryParameters()
            route("/") { Text("home") }
            route("/handoff") { params -> Text("device ${params.query["device"]} / ${RouteParams.current.query["device"]}") }
        }
        val mounted = mountComposableRoot(rootId, ImmediateScheduler()) { RouterComponent(router, "/") }
        try {
            router.navigate("/handoff?device=laptop", true)
            assertEquals("device laptop / laptop", rootText())
            assertEquals("/handoff", router.currentPath)
        } finally {
            router.navigate("/", false)
            mounted.dispose()
        }
    }

    /** [attributeWrites] starts observing the element matching a selector and returns a write counter. */
    fun unchangedAttributesAreNotRewritten(rootId: String, attributeWrites: (selector: String) -> () -> Int) {
        val tick = mutableStateOf(0)
        val mounted = mountComposableRoot(rootId, ImmediateScheduler()) {
            Text("tick ${tick.value}")
            codes.yousef.summon.components.html.Iframe(src = "about:blank", title = "Preview", name = "preview")
        }
        try {
            val writes = attributeWrites("iframe[name='preview']")
            tick.value = 1
            tick.value = 2
            assertEquals(0, writes(), "recomposition must not rewrite an iframe's unchanged src (it would reload the frame)")
        } finally {
            mounted.dispose()
        }
    }

    /** [styleTexts] returns the text of every global stylesheet Summon injected into the document. */
    fun globalStylesAreInjectedOnce(rootId: String, styleTexts: () -> List<String>) {
        val tick = mutableStateOf(0)
        val marker = "summon-global-style-test-${tick.hashCode()}"
        val mounted = mountComposableRoot(rootId, ImmediateScheduler()) {
            codes.yousef.summon.components.styles.TypedStyleSheet {
                rule(codes.yousef.summon.components.styles.StyleSelector.className(marker),
                    codes.yousef.summon.modifier.Modifier().style("color", "red"))
            }
            Text("tick ${tick.value}")
        }
        try {
            tick.value = 1
            tick.value = 2
            assertEquals(1, styleTexts().count { it.contains(marker) }, "the stylesheet is injected exactly once, even across recompositions")
        } finally {
            mounted.dispose()
        }
    }
}
