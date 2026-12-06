package codes.yousef.summon.integration.ktor

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.CallbackRegistry
import codes.yousef.summon.runtime.PlatformRenderer
import codes.yousef.summon.runtime.RenderingContextElement
import codes.yousef.summon.runtime.clearPlatformRenderer
import codes.yousef.summon.runtime.setPlatformRenderer
import codes.yousef.summon.security.PublicHydrationState
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.html.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.withContext
import kotlinx.html.*
import kotlinx.html.stream.createHTML
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPOutputStream

/**
 * Integration class for rendering Summon components in a Ktor application.
 * This class provides methods to easily render Summon components to HTTP responses.
 *
 * IMPORTANT: To use this class, you must add the following dependencies to your project:
 * - io.ktor:ktor-server-core
 * - io.ktor:ktor-server-netty (or another engine)
 * - io.ktor:ktor-server-HTML-builder
 */
class KtorRenderer {

    /**
     * Renders a Summon composable function to an HTML string.
     *
     * @param content The composable content to render
     * @return HTML string output of the rendered content
     */
    fun renderToString(content: @Composable () -> Unit): String {
        val renderer = PlatformRenderer()
        setPlatformRenderer(renderer)
        return try {
            val componentHtml = renderer.renderComposableRoot(content)
            createHTML().html {
                head {
                    meta(charset = "UTF-8")
                    meta(name = "viewport", content = "width=device-width, initial-scale=1.0")
                }
                body {
                    unsafe { +componentHtml }
                }
            }
        } finally {
            clearPlatformRenderer()
        }
    }

    /**
     * Renders a Summon composable function to an HTTP response.
     *
     * @param call The Ktor ApplicationCall to respond to
     * @param content The composable content to render
     */
    suspend fun renderHtml(call: ApplicationCall, content: @Composable () -> Unit) {
        val renderer = PlatformRenderer()
        withContext(RenderingContextElement(renderer)) {
            call.respondHtml {
                head {
                    meta(charset = "UTF-8")
                    meta(name = "viewport", content = "width=device-width, initial-scale=1.0")
                    title("Summon App")
                }
                body {
                    content()
                }
            }
        }
    }

    /**
     * Renders a Summon composable function as a streaming response.
     * This is useful for large pages or server-sent events.
     *
     * @param call The Ktor ApplicationCall to respond to
     * @param content The composable content to render
     */
    suspend fun renderStream(call: ApplicationCall, content: @Composable () -> Unit) {
        val renderer = PlatformRenderer()
        withContext(RenderingContextElement(renderer)) {
            call.respondTextWriter(contentType = ContentType.Text.Html) {
                append("<!DOCTYPE html><html><head>")
                append("<meta charset=\"UTF-8\">")
                append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">")
                append("<title>Summon Streaming App</title></head><body>")

                val html = createHTML().apply {
                    content()
                }.toString()
                append(html)

                append("</body></html>")
                flush()
            }
        }
    }

    /** Provides ktor renderer factory and constant members. */
    companion object {
        /**
         * Extension function to create a route that renders a Summon composable.
         * This function integrates with Ktor's routing.
         *
         * @param path The route path
         * @param method The HTTP method (default GET)
         * @param title The HTML page title
         * @param status The HTTP status code (default OK)
         * @param content The composable content to render
         */
        fun Route.summon(
            path: String,
            method: HttpMethod = HttpMethod.Get,
            title: String = "Summon App",
            status: HttpStatusCode = HttpStatusCode.OK,
            content: @Composable () -> Unit
        ) {
            route(path, method) {
                handle {
                    val renderer = PlatformRenderer()
                    withContext(RenderingContextElement(renderer)) {
                        call.respondHtml(status) {
                            head {
                                meta(charset = "UTF-8")
                                meta(name = "viewport", content = "width=device-width, initial-scale=1.0")
                                title(title)
                            }
                            body {
                                content()
                            }
                        }
                    }
                }
            }
        }

        /**
         * Extension function to respond with a Summon component.
         * This function integrates with Ktor's ApplicationCall.
         *
         * @param title The HTML page title
         * @param status The HTTP status code (default OK)
         * @param content The composable content to render
         */
        suspend fun ApplicationCall.respondSummon(
            title: String = "Summon App",
            status: HttpStatusCode = HttpStatusCode.OK,
            content: @Composable () -> Unit
        ) {
            val renderer = PlatformRenderer()
            // Summon composables need the renderer's composition context, so the body is rendered by
            // the renderer itself and then placed into the document.
            val rendered = withContext(RenderingContextElement(renderer)) { renderer.renderBody(content) }
            respondHtml(status) {
                rendered.htmlAttributes.forEach { (name, value) -> attributes[name] = value }
                head {
                    meta(charset = "UTF-8")
                    meta(name = "viewport", content = "width=device-width, initial-scale=1.0")
                    title(title)
                }
                body {
                    unsafe { raw(rendered.html) }
                    rendered.clientBundle?.let { src -> script(src = src) { defer = true } }
                }
            }
        }

        /**
         * Strict-CSP hydrated SSR response. The renderer returns HTML and its bound
         * nonce policy together so the response cannot accidentally send mismatched values.
         * This method ensures callback context stability across coroutine thread switches,
         * which is critical for SSR hydration to work correctly. Without this, callbacks
         * registered during rendering may not match the callback IDs in the hydration data
         * sent to the client, causing onClick handlers and other interactive features to fail.
         *
         * @param status The HTTP status code for the response
         * @param lang The language code for the HTML document (e.g., "en", "ar", "he")
         * @param dir The text direction for the HTML document ("ltr" or "rtl")
         * @param content The composable content to render
         */
        suspend fun ApplicationCall.respondSummonHydrated(
            status: HttpStatusCode = HttpStatusCode.OK,
            lang: String = "en",
            dir: String = "ltr",
            content: @Composable () -> Unit
        ) = respondSummonHydrated(null, status, lang, dir, content)

        /**
         * Renders a hydrated page and embeds [publicState] (e.g. `PublicStateSlices` for query,
         * snapshot, or adaptive hydration) for the client to read on startup.
         */
        suspend fun ApplicationCall.respondSummonHydrated(
            publicState: PublicHydrationState?,
            status: HttpStatusCode = HttpStatusCode.OK,
            lang: String = "en",
            dir: String = "ltr",
            content: @Composable () -> Unit
        ) {
            val renderer = PlatformRenderer()
            val document = withContext(RenderingContextElement(renderer)) {
                renderer.renderPrivateShell(publicState, lang, dir, content)
            }
            response.headers.append(
                "Content-Security-Policy",
                document.contentSecurityPolicy
            )
            respondText(document.html, ContentType.Text.Html.withCharset(Charsets.UTF_8), status)
        }

        /**
         * Convenience alias for [respondSummonHydrated].
         * Renders a Summon page with full hydration support, automatically injecting
         * the hydration script and data for client-side interactivity.
         *
         * Usage:
         * ```kotlin
         * get("/") {
         *     call.respondSummonPage {
         *         MyLandingPage()
         *     }
         * }
         * ```
         *
         * @param status The HTTP status code for the response
         * @param lang The language code for the HTML document (e.g., "en", "ar", "he")
         * @param dir The text direction for the HTML document ("ltr" or "rtl")
         * @param content The composable content to render
         */
        suspend fun ApplicationCall.respondSummonPage(
            status: HttpStatusCode = HttpStatusCode.OK,
            lang: String = "en",
            dir: String = "ltr",
            content: @Composable () -> Unit
        ) = respondSummonHydrated(status, lang, dir, content)

        /** [respondSummonHydrated] with audited [publicState] embedded for hydration. */
        suspend fun ApplicationCall.respondSummonPage(
            publicState: PublicHydrationState?,
            status: HttpStatusCode = HttpStatusCode.OK,
            lang: String = "en",
            dir: String = "ltr",
            content: @Composable () -> Unit
        ) = respondSummonHydrated(publicState, status, lang, dir, content)

        /**
         * Serves Summon hydration assets (JS, WASM) directly from the library JAR.
         * This removes the need for users to manually extract and serve static files.
         *
         * Assets are served at the following paths:
         * - `/summon-hydration.JS` - JavaScript hydration client (for JS mode)
         * - `/summon-bootloader.JS` - Browser detection, script loading, and hydration initialization
         * - `/summon-hydration.WASM` - WebAssembly module (stable name)
         * - `/summon-hydration.WASM.JS` - WASM loader script
         * - `/{hash}.WASM` - Hashed WASM files (webpack generates these with content hashes)
         *
         * Usage:
         * ```kotlin
         * routing {
         *     summonStaticAssets()
         *     // ... other routes
         * }
         * ```
         */
        fun Route.summonStaticAssets() {
            get("/summon-hydration.js") {
                call.respondSummonAsset("summon-hydration.js", ContentType.Application.JavaScript)
            }
            get("/summon-bootloader.js") {
                call.respondSummonAsset("summon-bootloader.js", ContentType.Application.JavaScript)
            }
            get("/summon-hydration.wasm") {
                call.respondSummonAsset("summon-hydration.wasm", ContentType("application", "wasm"))
            }
            get("/summon-hydration.wasm.js") {
                call.respondSummonAsset("summon-hydration.wasm.js", ContentType.Application.JavaScript)
            }
            // Serve hashed WASM files (webpack generates these with content hashes)
            get("/{filename}.wasm") {
                val filename = call.parameters["filename"]
                if (filename != null && filename.matches(Regex("^[a-f0-9]+$"))) {
                    call.respondSummonAsset("$filename.wasm", ContentType("application", "wasm"))
                } else {
                    call.respond(HttpStatusCode.NotFound)
                }
            }
            // Also serve from /summon-assets/ prefix for consistency
            route("/summon-assets") {
                get("/summon-hydration.js") {
                    call.respondSummonAsset("summon-hydration.js", ContentType.Application.JavaScript)
                }
                get("/summon-bootloader.js") {
                    call.respondSummonAsset("summon-bootloader.js", ContentType.Application.JavaScript)
                }
                get("/summon-hydration.wasm") {
                    call.respondSummonAsset("summon-hydration.wasm", ContentType("application", "wasm"))
                }
                get("/summon-hydration.wasm.js") {
                    call.respondSummonAsset("summon-hydration.wasm.js", ContentType.Application.JavaScript)
                }
            }
        }

        /**
         * Handles callback execution requests from the hydration client.
         * This allows server-side callbacks to be triggered by client-side events.
         *
         * Endpoints:
         * - `POST /summon/callback/{callbackId}` - Executes a registered callback
         *
         * Response format (JSON):
         * - Success: `{"action":"reload","status":"ok"}`
         * - Not found: `{"action":"noop","status":"missing"}`
         * - Invalid: `{"action":"error","status":"missing-ID"}`
         *
         * Usage:
         * ```kotlin
         * routing {
         *     summonCallbackHandler()
         *     // ... other routes
         * }
         * ```
         */
        fun Route.summonCallbackHandler() {
            post("/summon/callback/{callbackId}") {
                val callbackId = call.parameters["callbackId"]
                if (callbackId.isNullOrBlank()) {
                    call.respondText(
                        """{"action":"error","status":"missing-id"}""",
                        ContentType.Application.Json,
                        HttpStatusCode.BadRequest
                    )
                } else {
                    val capability = call.request.headers["X-Summon-Callback-Context"]
                    val executed = CallbackRegistry.executeRemoteCallback(callbackId, capability)
                    val (status, payload) = if (executed) {
                        HttpStatusCode.OK to """{"action":"reload","status":"ok"}"""
                    } else {
                        HttpStatusCode.NotFound to """{"action":"noop","status":"missing"}"""
                    }
                    call.respondText(payload, ContentType.Application.Json, status)
                }
            }
        }

        // Cache for compressed assets to avoid re-compressing on each request
        private val compressedAssetCache = ConcurrentHashMap<String, ByteArray>()
        private val rawAssetCache = ConcurrentHashMap<String, ByteArray>()

        /**
         * Loads and responds with a Summon asset from the library JAR resources.
         * Supports gzip compression and caching for optimal performance.
         */
        private suspend fun ApplicationCall.respondSummonAsset(name: String, contentType: ContentType) {
            val payload = loadSummonAssetCached(name)
            if (payload == null) {
                respondText(
                    """{"status":"not-found","asset":"$name"}""",
                    ContentType.Application.Json,
                    HttpStatusCode.NotFound
                )
                return
            }

            // Add cache headers - assets are immutable, cache for 1 year
            response.header(HttpHeaders.CacheControl, "public, max-age=31536000, immutable")
            response.header(HttpHeaders.Vary, "Accept-Encoding")

            // Check if client accepts gzip
            val acceptEncoding = request.header(HttpHeaders.AcceptEncoding) ?: ""
            if (acceptEncoding.contains("gzip") && !name.endsWith(".wasm")) {
                // Serve gzip-compressed version (except for .wasm which doesn't compress well)
                val compressed = getCompressedAsset(name, payload)
                response.header(HttpHeaders.ContentEncoding, "gzip")
                respondBytes(compressed, contentType)
            } else {
                respondBytes(payload, contentType)
            }
        }

        /**
         * Gets or creates a gzip-compressed version of an asset.
         */
        private fun getCompressedAsset(name: String, original: ByteArray): ByteArray {
            return compressedAssetCache.getOrPut(name) {
                ByteArrayOutputStream().use { baos ->
                    GZIPOutputStream(baos).use { gzos ->
                        gzos.write(original)
                    }
                    baos.toByteArray()
                }
            }
        }

        /**
         * Loads a Summon asset with caching.
         */
        private fun loadSummonAssetCached(name: String): ByteArray? {
            return rawAssetCache.getOrPut(name) {
                loadSummonAsset(name) ?: return null
            }
        }

        /**
         * Loads a Summon asset from the library JAR resources.
         * Searches in multiple locations for compatibility.
         */
        private fun loadSummonAsset(name: String): ByteArray? {
            val locations = listOf(
                "static/$name",
                "META-INF/resources/static/$name",
                "codes/yousef/summon/static/$name"
            )
            for (path in locations) {
                val resource = Thread.currentThread().contextClassLoader.getResourceAsStream(path)
                if (resource != null) {
                    return resource.use { it.readBytes() }
                }
            }
            return null
        }
    }
}
