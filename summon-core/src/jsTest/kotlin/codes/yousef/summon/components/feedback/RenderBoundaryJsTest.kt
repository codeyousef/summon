package codes.yousef.summon.components.feedback

import codes.yousef.summon.js.testutil.ensureJsDom
import kotlinx.browser.document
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
    fun suspenseShowsContentOnceResourceIsReady() =
        RenderBoundaryDomScenarios.suspenseShowsContentOnceResourceIsReady(rootId, ::rootText)
}
