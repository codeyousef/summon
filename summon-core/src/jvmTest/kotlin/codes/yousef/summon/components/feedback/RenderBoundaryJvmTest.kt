package codes.yousef.summon.components.feedback

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.display.Text
import codes.yousef.summon.runtime.PlatformRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RenderBoundaryJvmTest {
    private fun render(content: @Composable () -> Unit): Document =
        Jsoup.parse(PlatformRenderer().renderComposableRootWithHydration(content))

    private fun Document.texts(): List<String> = select("span").map { it.text() }

    private fun Document.sidOf(text: String): String = select("span").first { it.text() == text }.attr("data-sid")

    @Composable
    private fun Failing(message: String = "invoice service down") {
        Text("partial")
        throw IllegalStateException(message)
    }

    @Test
    fun errorBoundaryDiscardsPartialOutputAndRendersFallback() {
        val captured = mutableListOf<Throwable>()
        val document = render {
            Text("before")
            ErrorBoundary(onError = { captured += it }, fallback = { error, _ -> Text("Failed: ${error.message}") }) {
                Failing()
            }
            Text("after")
        }
        assertEquals(listOf("before", "Failed: invoice service down", "after"), document.texts())
        assertEquals(1, captured.size)
        assertEquals(1, document.select("[data-summon-boundary]").size)
        assertEquals("display:contents", document.selectFirst("[data-summon-boundary]")!!.attr("style"))
    }

    @Test
    fun successfulBoundaryKeepsHydrationIdentifiersContinuous() {
        val success = render {
            ErrorBoundary(fallback = { _, _ -> Text("fallback") }) { Text("content") }
            Text("after")
        }
        val failure = render {
            ErrorBoundary(fallback = { _, _ -> Text("fallback") }) { Failing() }
            Text("after")
        }
        assertEquals(listOf("content", "after"), success.texts())
        val sids = success.select("[data-sid]").map { it.attr("data-sid") }
        assertEquals(sids.size, sids.toSet().size, "identifiers stay unique: $sids")
        assertEquals(failure.sidOf("after"), success.sidOf("after"), "siblings after the boundary keep their identifiers")
        assertEquals(failure.sidOf("fallback"), success.sidOf("content"), "boundary content occupies the same slot")
    }

    @Test
    fun innerBoundaryContainsFailureAndOuterContentSurvives() {
        val document = render {
            ErrorBoundary(fallback = { _, _ -> Text("outer fallback") }) {
                Text("outer content")
                ErrorBoundary(fallback = { _, _ -> Text("inner fallback") }) { Failing() }
            }
        }
        assertEquals(listOf("outer content", "inner fallback"), document.texts())
    }

    @Test
    fun failingFallbackPropagatesToTheOuterBoundary() {
        val document = render {
            ErrorBoundary(fallback = { error, _ -> Text("outer: ${error.message}") }) {
                ErrorBoundary(fallback = { _, _ -> throw IllegalStateException("fallback broke") }) { Failing() }
            }
        }
        assertEquals(listOf("outer: fallback broke"), document.texts())
    }

    @Test
    fun suspenseRendersFallbackForPendingResourcesDuringSsr() {
        val scope = CoroutineScope(Job())
        val pending = SuspenseResource.load(scope) { awaitCancellation() }
        val document = render {
            Suspense(fallback = { Text("Loading invoices…") }) {
                Text("header")
                Text(pending.read())
            }
        }
        assertEquals(listOf("Loading invoices…"), document.texts())
        scope.coroutineContext[Job]!!.cancel()
    }

    @Test
    fun suspenseRendersContentForResolvedResources() {
        val invoices = SuspenseResource.ready(listOf("Acme Corp — \$1,200", "Globex — \$560"))
        val document = render {
            Suspense(fallback = { Text("Loading…") }) {
                invoices.read().forEach { Text(it) }
            }
        }
        assertEquals(listOf("Acme Corp — \$1,200", "Globex — \$560"), document.texts())
    }

    @Test
    fun suspensionPassesThroughErrorBoundariesAndErrorsPassThroughSuspense() {
        val scope = CoroutineScope(Job())
        val pending = SuspenseResource.load(scope) { awaitCancellation() }
        val suspended = render {
            Suspense(fallback = { Text("loading") }) {
                ErrorBoundary(fallback = { _, _ -> Text("not an error") }) { Text(pending.read()) }
            }
        }
        assertEquals(listOf("loading"), suspended.texts())

        val failed = render {
            ErrorBoundary(fallback = { error, _ -> Text("error: ${error.message}") }) {
                Suspense(fallback = { Text("loading") }) { Failing("parse failed") }
            }
        }
        assertEquals(listOf("error: parse failed"), failed.texts())
        scope.coroutineContext[Job]!!.cancel()
    }

    @Test
    fun hoistedStateResetRetriesContent() {
        val state = ErrorBoundaryState(codes.yousef.summon.state.mutableStateOf(0))
        var fail = true
        val content: @Composable () -> Unit = {
            ErrorBoundary(state = state, fallback = { _, _ -> Text("fallback") }) {
                if (fail) Failing() else Text("recovered")
            }
        }
        assertEquals(listOf("fallback"), render(content).texts())
        fail = false
        assertEquals(listOf("fallback"), render(content).texts(), "the captured error sticks until reset")
        state.reset()
        assertEquals(listOf("recovered"), render(content).texts())
        assertFalse(state.error != null)
        assertTrue(true)
    }
}
