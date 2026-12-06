package codes.yousef.summon

import codes.yousef.summon.components.display.Text
import codes.yousef.summon.components.foundation.ClientBundle
import codes.yousef.summon.components.foundation.DocumentAttributes
import codes.yousef.summon.components.html.Iframe
import codes.yousef.summon.components.styles.FontDisplay
import codes.yousef.summon.components.styles.FontFaceStyle
import codes.yousef.summon.components.styles.FontFormat
import codes.yousef.summon.components.styles.FontSource
import codes.yousef.summon.components.styles.TypedStyleSheet
import codes.yousef.summon.routing.RouteParams
import codes.yousef.summon.routing.RouterComponent
import codes.yousef.summon.routing.createRouter
import codes.yousef.summon.runtime.PlatformRenderer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class Summon0910FeaturesJvmTest {
    @Test
    fun routesSeeQueryParametersThroughArgumentsAndRouteParamsCurrent() {
        val router = createRouter {
            acceptQueryParameters()
            route("/handoff") { params -> Text("arg=${params.query["device"]} current=${RouteParams.current.query["device"]}") }
        }
        val html = PlatformRenderer().renderComposableRoot { RouterComponent(router, "/handoff?device=laptop") }
        assertContains(html, "arg=laptop current=laptop")
    }

    @Test
    fun queryStringsStayRejectedUnlessTheRouterOptsIn() {
        val router = createRouter { route("/search") { Text("search") } }
        val error = assertFailsWith<IllegalArgumentException> { router.navigate("/search?q=private-draft", false) }
        assertFalse(error.message.orEmpty().contains("private-draft"))
    }

    @Test
    fun pathParametersReachRouteParamsCurrent() {
        val router = createRouter { route("/invoices/:id") { Text("invoice ${RouteParams.current["id"]}") } }
        assertContains(PlatformRenderer().renderComposableRoot { RouterComponent(router, "/invoices/INV-1042") }, "invoice INV-1042")
    }

    @Test
    fun typedStyleSheetDeclaresFontFaces() {
        val html = PlatformRenderer().renderComposableRoot {
            TypedStyleSheet {
                fontFace("Inter", FontSource("/fonts/inter.woff2"), FontSource("/fonts/inter.woff", FontFormat.Woff), weight = 100..900, display = FontDisplay.Block)
            }
        }
        assertContains(html, "@font-face { font-family: \"Inter\"; src: url(\"/fonts/inter.woff2\") format(\"woff2\"), url(\"/fonts/inter.woff\") format(\"woff\"); font-style: normal; font-weight: 100 900; font-display: block; }")
    }

    @Test
    fun fontFaceInputsAreValidated() {
        assertFailsWith<IllegalArgumentException> { FontSource("javascript:alert(1)") }
        assertFailsWith<IllegalArgumentException> { FontSource("//cdn.example/x.woff2") }
        assertFailsWith<IllegalArgumentException> { FontSource("/x\").woff2") }
        assertFails { PlatformRenderer().renderComposableRoot { TypedStyleSheet { fontFace("Inter;}", FontSource("/i.woff2")) } } }
        assertFails { PlatformRenderer().renderComposableRoot { TypedStyleSheet { fontFace("Inter", FontSource("/i.woff2"), weight = 0..2000) } } }
    }

    @Test
    fun documentAttributesAndClientBundleShapeTheHydratedDocument() {
        val html = PlatformRenderer().renderComposableRootWithHydration {
            DocumentAttributes("data-theme" to "dark", "class" to "app\"x")
            ClientBundle("/ledgerly.js")
            Text("Invoices")
        }
        assertContains(html, "<html lang=\"en\" dir=\"ltr\" data-theme=\"dark\" class=\"app&quot;x\">")
        assertContains(html, "<script src=\"/ledgerly.js\" defer></script>")
        assertFalse(html.contains("summon-bootloader.js"), "a client bundle replaces the bootloader")
        assertFalse(html.contains("/summon-hydration.js"), "and the hydration preload")
    }

    @Test
    fun hydratedDocumentKeepsTheBootloaderByDefault() {
        val html = PlatformRenderer().renderComposableRootWithHydration { Text("Invoices") }
        assertContains(html, "<html lang=\"en\" dir=\"ltr\">")
        assertContains(html, "summon-bootloader.js")
    }

    @Test
    fun plainRootsAndPrivateShellsCarryDocumentAttributes() {
        val root = PlatformRenderer().renderComposableRoot { DocumentAttributes("data-theme" to "dark"); ClientBundle("/app.js"); Text("x") }
        assertContains(root, "<html data-theme=\"dark\">")
        assertContains(root, "<script src=\"/app.js\" defer></script></body>")
        val shell = PlatformRenderer().renderPrivateShell { DocumentAttributes("data-theme" to "light"); Text("x") }
        assertContains(shell.html, "data-theme=\"light\"")
    }

    @Test
    fun documentRootRejectsEventHandlersAndForeignBundles() {
        assertFails { PlatformRenderer().renderComposableRoot { DocumentAttributes("onload" to "steal()") } }
        assertFails { PlatformRenderer().renderComposableRoot { DocumentAttributes("data theme" to "x") } }
        assertFails { PlatformRenderer().renderComposableRoot { ClientBundle("https://cdn.example/app.js") } }
    }

    @Test
    fun iframeAcceptsABrowsingContextName() {
        assertContains(PlatformRenderer().renderComposableRoot { Iframe(src = "/preview", title = "Preview", name = "ledgerly-preview") }, "name=\"ledgerly-preview\"")
    }

    @Test
    fun fontFaceRendersStylesAndUnicodeRangesAndRejectsBadRanges() {
        val html = PlatformRenderer().renderComposableRoot {
            TypedStyleSheet {
                fontFace("Inter Italic", FontSource("https://fonts.example/inter-italic.ttf", FontFormat.TrueType),
                    style = FontFaceStyle.Italic, display = FontDisplay.Optional, unicodeRange = "U+0000-00FF, U+0131")
                fontFace("Mono", FontSource("/m.otf", FontFormat.OpenType), style = FontFaceStyle.Oblique, display = FontDisplay.Fallback)
                fontFace("Legacy", FontSource("/l.woff", FontFormat.Woff), display = FontDisplay.Auto)
            }
        }
        assertContains(html, "format(\"truetype\"); font-style: italic; font-display: optional; unicode-range: U+0000-00FF, U+0131; }")
        assertContains(html, "format(\"opentype\"); font-style: oblique; font-display: fallback; }")
        assertContains(html, "format(\"woff\"); font-style: normal; font-display: auto; }")
        assertFails { PlatformRenderer().renderComposableRoot { TypedStyleSheet { fontFace("Inter", FontSource("/i.woff2"), unicodeRange = "all; } body {") } } }
        assertFails { PlatformRenderer().renderComposableRoot { TypedStyleSheet { fontFace("Inter") } } }
    }

    @Test
    fun documentAttributeValuesMayNotContainControlCharacters() {
        assertFails { PlatformRenderer().renderComposableRoot { DocumentAttributes(mapOf("data-x" to "a\u0001b")) } }
        assertFails { PlatformRenderer().renderComposableRoot { ClientBundle("/app.js\"><script>") } }
        assertFails { PlatformRenderer().renderComposableRoot { ClientBundle("//cdn.example/app.js") } }
        val html = PlatformRenderer().renderComposableRoot { DocumentAttributes(mapOf("data-tab" to "a\tb")); Text("x") }
        assertContains(html, "data-tab=")
    }

    @Test
    fun bodyFragmentsOmitDocumentLevelRequests() {
        val fragment = PlatformRenderer().renderBodyFragment { DocumentAttributes("data-theme" to "dark"); ClientBundle("/app.js"); Text("Invoices") }
        assertContains(fragment, "Invoices")
        assertFalse(fragment.contains("data-theme"))
        assertFalse(fragment.contains("/app.js"))
    }
}
