package codes.yousef.summon.components.feedback

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.display.Text
import codes.yousef.summon.mountComposableRoot
import codes.yousef.summon.runtime.ImmediateScheduler
import codes.yousef.summon.runtime.remember
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.assertEquals

/**
 * Browser-DOM boundary scenarios shared by the JS and WASM renderers. Each platform supplies
 * root creation and text extraction, since their DOM bindings differ.
 */
internal object RenderBoundaryDomScenarios {
    @Composable
    private fun Failing() {
        Text("partial")
        throw IllegalStateException("invoice service down")
    }

    fun failedContentIsRemovedAndFallbackRendered(rootId: String, rootText: () -> String) {
        val mounted = mountComposableRoot(rootId, ImmediateScheduler()) {
            Text("before")
            ErrorBoundary(fallback = { error, _ -> Text("fallback: ${error.message}") }) { Failing() }
            Text("after")
        }
        try {
            assertEquals("beforefallback: invoice service downafter", rootText())
        } finally {
            mounted.dispose()
        }
    }

    fun resetRecomposesIntoRecoveredContent(rootId: String, rootText: () -> String) {
        val fail = mutableStateOf(true)
        lateinit var reset: () -> Unit
        val mounted = mountComposableRoot(rootId, ImmediateScheduler()) {
            ErrorBoundary(fallback = { _, retry -> reset = retry; Text("fallback") }) {
                if (fail.value) Failing() else Text("recovered")
            }
        }
        try {
            assertEquals("fallback", rootText())
            fail.value = false
            reset()
            assertEquals("recovered", rootText())
        } finally {
            mounted.dispose()
        }
    }

    fun contentAndFallbackStateNeverShareSlots(rootId: String, rootText: () -> String) {
        val tick = mutableStateOf(0)
        val mounted = mountComposableRoot(rootId, ImmediateScheduler()) {
            ErrorBoundary(fallback = { _, _ ->
                val expanded = remember { mutableStateOf(false) }
                Text("fallback ${tick.value} ${expanded.value}")
            }) {
                val count = remember { mutableStateOf(41) }
                Text("count ${count.value}")
                throw IllegalStateException("failed after remembering state")
            }
        }
        try {
            assertEquals("fallback 0 false", rootText())
            tick.value = 1
            assertEquals("fallback 1 false", rootText(), "recomposing the fallback must not read the content's slots")
        } finally {
            mounted.dispose()
        }
    }

    fun suspenseShowsContentOnceResourceIsReady(rootId: String, rootText: () -> String) {
        val mounted = mountComposableRoot(rootId, ImmediateScheduler()) {
            Suspense(fallback = { Text("loading") }) {
                Text(SuspenseResource.ready("Acme Corp").read())
            }
        }
        try {
            assertEquals("Acme Corp", rootText())
        } finally {
            mounted.dispose()
        }
    }

    fun refreshResuspendsWithoutOtherRecomposition(rootId: String, rootText: () -> String) {
        val loads = ArrayDeque(listOf(CompletableDeferred<String>(), CompletableDeferred<String>()))
        val pending = loads.toList()
        val resource = SuspenseResource.load(CoroutineScope(Dispatchers.Unconfined)) { loads.removeFirst().await() }
        val mounted = mountComposableRoot(rootId, ImmediateScheduler()) {
            Suspense(fallback = { Text("loading") }) { Text(resource.read()) }
        }
        try {
            assertEquals("loading", rootText())
            pending[0].complete("v1")
            assertEquals("v1", rootText())
            resource.refresh()
            assertEquals("loading", rootText(), "refresh() alone must re-suspend the boundary")
            pending[1].complete("v2")
            assertEquals("v2", rootText())
        } finally {
            mounted.dispose()
        }
    }
}
