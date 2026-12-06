package codes.yousef.summon.components.foundation

import codes.yousef.summon.test.ensureWasmNodeDom
import kotlinx.browser.document
import org.w3c.dom.MutationObserver
import org.w3c.dom.MutationObserverInit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class DocumentWasmTest {
    private val rootId = "document-wasm-root"

    @BeforeTest
    fun setUp() {
        ensureWasmNodeDom()
        document.body!!.appendChild(document.createElement("div").also { it.id = rootId })
    }

    @AfterTest
    fun tearDown() {
        document.getElementById(rootId)?.let { it.parentNode?.removeChild(it) }
        document.documentElement?.removeAttribute("data-theme")
    }

    @Test
    fun documentAttributesFollowTheComposition() =
        DocumentDomScenarios.documentAttributesFollowTheComposition(rootId) { document.documentElement?.getAttribute(it) }

    @Test
    fun routerNavigatesWithQueryParameters() =
        DocumentDomScenarios.routerNavigatesWithQueryParameters(rootId) { document.getElementById(rootId)?.textContent.orEmpty() }

    @Test
    fun unchangedAttributesAreNotRewritten() = DocumentDomScenarios.unchangedAttributesAreNotRewritten(rootId) { selector ->
        var writes = 0
        val observer = MutationObserver { records, _ -> writes += records.length }
        observer.observe(document.querySelector(selector)!!, MutationObserverInit(attributes = true, attributeFilter = ATTRIBUTE_FILTER))
        return@unchangedAttributesAreNotRewritten { observer.takeRecords().length.let { writes += it }; writes }
    }

    @Test
    fun globalStylesAreInjectedOnce() = DocumentDomScenarios.globalStylesAreInjectedOnce(rootId) {
        val nodes = document.querySelectorAll("style[data-summon-global-style]")
        (0 until nodes.length).map { nodes.item(it)?.textContent.orEmpty() }
    }
}

private val ATTRIBUTE_FILTER: JsArray<JsString> = listOf("src", "name", "title").map { it.toJsString() }.toJsArray()
