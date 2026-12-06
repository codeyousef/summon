package codes.yousef.summon.components.feedback

import codes.yousef.summon.test.ensureWasmNodeDom
import kotlinx.browser.document
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class RenderBoundaryWasmTest {
    private val rootId = "render-boundary-wasm-root"

    @BeforeTest
    fun setUp() {
        ensureWasmNodeDom()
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
    fun contentAndFallbackStateNeverShareSlots() =
        RenderBoundaryDomScenarios.contentAndFallbackStateNeverShareSlots(rootId, ::rootText)

    @Test
    fun suspenseShowsContentOnceResourceIsReady() =
        RenderBoundaryDomScenarios.suspenseShowsContentOnceResourceIsReady(rootId, ::rootText)

    @Test
    fun refreshResuspendsWithoutOtherRecomposition() =
        RenderBoundaryDomScenarios.refreshResuspendsWithoutOtherRecomposition(rootId, ::rootText)
}
