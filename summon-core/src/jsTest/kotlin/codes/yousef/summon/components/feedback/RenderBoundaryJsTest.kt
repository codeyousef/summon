package codes.yousef.summon.components.feedback

import codes.yousef.summon.js.testutil.ensureJsDom
import codes.yousef.summon.components.display.Text
import codes.yousef.summon.components.layout.Box
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.attribute
import codes.yousef.summon.mountComposableRoot
import codes.yousef.summon.runtime.ImmediateScheduler
import kotlinx.browser.document
import kotlin.test.assertFalse
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class RenderBoundaryJsTest {
    private val rootId = "render-boundary-js-root"

    @BeforeTest
    fun setUp() {
        ensureJsDom()
        val root = document.createElement("div")
        root.id = rootId
        document.body!!.appendChild(root)
    }

    @AfterTest
    fun tearDown() {
        document.getElementById(rootId)?.let { it.parentNode?.removeChild(it) }
    }

    private fun rootText(): String = document.getElementById(rootId)?.textContent.orEmpty()

    @Test
    fun failedContentIsRemovedAndFallbackRendered() =
        RenderBoundaryDomScenarios.failedContentIsRemovedAndFallbackRendered(rootId, ::rootText)

    @Test
    fun resetRecomposesIntoRecoveredContent() =
        RenderBoundaryDomScenarios.resetRecomposesIntoRecoveredContent(rootId, ::rootText)

    @Test
    fun portaledContentOfAFailedBoundaryIsRemoved() {
        val mounted = mountComposableRoot(rootId, ImmediateScheduler()) {
            ErrorBoundary(fallback = { _, _ -> Text("fallback") }) {
                Box(modifier = Modifier().attribute("data-portal-target", "body")) { Text("portaled overlay") }
                throw IllegalStateException("broken")
            }
        }
        try {
            assertFalse(document.body!!.textContent.orEmpty().contains("portaled overlay"))
        } finally {
            mounted.dispose()
        }
    }

    @Test
    fun contentAndFallbackStateNeverShareSlots() =
        RenderBoundaryDomScenarios.contentAndFallbackStateNeverShareSlots(rootId, ::rootText)

    @Test
    fun suspenseShowsContentOnceResourceIsReady() =
        RenderBoundaryDomScenarios.suspenseShowsContentOnceResourceIsReady(rootId, ::rootText)

    @Test
    fun refreshResuspendsWithoutOtherRecomposition() =
        RenderBoundaryDomScenarios.refreshResuspendsWithoutOtherRecomposition(rootId, ::rootText)
}
