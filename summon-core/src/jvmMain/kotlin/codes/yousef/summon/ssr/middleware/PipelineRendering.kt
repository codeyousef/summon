package codes.yousef.summon.ssr.middleware

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.PlatformRenderer
import codes.yousef.summon.runtime.RenderingContextElement
import codes.yousef.summon.security.PublicHydrationState
import kotlinx.coroutines.withContext

/**
 * Runs [request] through this pipeline and, unless a middleware short-circuits, renders [content]
 * as a hydrated private shell. The middleware's request context is available to composables via
 * [requestAttribute], [publicState] is embedded for hydration, and the shell's
 * `Content-Security-Policy` header is added to the response.
 *
 * Every server integration (Ktor, Spring, Quarkus, Aether) delegates here and only converts
 * its own request and response types.
 */
suspend fun SsrPipeline.renderHydratedPage(
    request: SsrRequest,
    publicState: PublicHydrationState? = null,
    lang: String = "en",
    dir: String = "ltr",
    content: @Composable () -> Unit
): SsrResponse = handle(request) { call ->
    val renderer = PlatformRenderer()
    val document = withContext(RenderingContextElement(renderer)) {
        renderer.renderPrivateShell(publicState, lang, dir) {
            ProvideRequestContext(call.context, content)
        }
    }
    call.headers["Content-Security-Policy"] = document.contentSecurityPolicy
    document.html
}
