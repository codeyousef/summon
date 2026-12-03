package codes.yousef.summon.integration.springboot

import codes.yousef.summon.security.CspDocument
import codes.yousef.summon.security.PublicHydrationState
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.CallbackRegistry
import codes.yousef.summon.runtime.PlatformRenderer
import codes.yousef.summon.runtime.clearPlatformRenderer
import codes.yousef.summon.runtime.setPlatformRenderer
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import kotlinx.html.*
import kotlinx.html.stream.appendHTML
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPOutputStream

/**
 * Integration class for rendering Summon components in a Spring Boot application.
 * This class provides methods to easily render Summon components to HTTP responses.
 *
 * IMPORTANT: To use this class, you must add the following dependencies to your project:
 * - org.springframework.boot:spring-boot-starter-web
 * - org.springframework.boot:spring-boot-starter-thymeleaf (optional, for template integration)
 */
class SpringBootRenderer {

    /**
     * Renders a Summon composable function to a Spring ResponseEntity.
     *
     * @param content The composable content to render
     * @param title Optional title for the HTML page
     * @param status HTTP status code to use in the response
     * @return ResponseEntity containing the rendered HTML
     */
    fun render(
        title: String = "Summon App",
        status: HttpStatus = HttpStatus.OK,
        content: @Composable () -> Unit
    ): ResponseEntity<String> {
        val renderer = PlatformRenderer()
        setPlatformRenderer(renderer)
        val html = try {
            buildString {
                appendHTML().html {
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
        } finally {
            clearPlatformRenderer()
        }

        return ResponseEntity.status(status)
            .contentType(MediaType.TEXT_HTML)
            .body(html)
    }

    /**
     * Renders a Summon composable function directly to the HttpServletResponse.
     * Useful when you need to directly access the response in a controller.
     *
     * @param response The HttpServletResponse to write to
     * @param content The composable content to render
     * @param title Optional title for the HTML page
     */
    fun renderToResponse(
        response: HttpServletResponse,
        title: String = "Summon App",
        content: @Composable () -> Unit
    ) {
        val renderer = PlatformRenderer()
        setPlatformRenderer(renderer)

        val html = try {
            buildString {
                appendHTML().html {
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
        } finally {
            clearPlatformRenderer()
        }

        // Write the response
        response.status = HttpStatus.OK.value()
        response.contentType = MediaType.TEXT_HTML_VALUE
        response.writer.use {
            it.write(html)
        }
    }

    /**
     * Renders a Summon composable function to HttpServletResponse.
     * Simplified version of renderToResponse.
     *
     * @param response The HttpServletResponse to write to
     * @param content The composable content to render
     */
    fun renderHtml(
        response: HttpServletResponse,
        content: @Composable () -> Unit
    ) {
        renderToResponse(response, "Summon App", content)
    }

    /**
     * Renders a Summon composable with hydration metadata inside a ResponseEntity.
     */
    fun renderHydrated(
        status: HttpStatus = HttpStatus.OK,
        content: @Composable () -> Unit
    ): ResponseEntity<String> = renderHydrated(null, status, content)

    /**
     * Renders a hydrated page with audited [publicState] (e.g. `PublicStateSlices` for query,
     * snapshot, or adaptive hydration) embedded for the client.
     */
    fun renderHydrated(
        publicState: PublicHydrationState?,
        status: HttpStatus = HttpStatus.OK,
        content: @Composable () -> Unit
    ): ResponseEntity<String> {
        val document = privateShell(publicState, content)
        return ResponseEntity.status(status)
            .header("Content-Security-Policy", document.contentSecurityPolicy)
            .contentType(MediaType.TEXT_HTML)
            .body(document.html)
    }

    /**
     * Writes a hydrated Summon response directly to the servlet response.
     */
    fun renderHydratedToResponse(
        response: HttpServletResponse,
        status: HttpStatus = HttpStatus.OK,
        content: @Composable () -> Unit
    ) = renderHydratedToResponse(response, null, status, content)

    /** [renderHydratedToResponse] with audited [publicState] embedded for hydration. */
    fun renderHydratedToResponse(
        response: HttpServletResponse,
        publicState: PublicHydrationState?,
        status: HttpStatus = HttpStatus.OK,
        content: @Composable () -> Unit
    ) {
        val document = privateShell(publicState, content)
        response.status = status.value()
        response.contentType = MediaType.TEXT_HTML_VALUE
        response.setHeader("Content-Security-Policy", document.contentSecurityPolicy)
        response.writer.use { it.write(document.html) }
    }

    private fun privateShell(publicState: PublicHydrationState?, content: @Composable () -> Unit): CspDocument {
        val renderer = PlatformRenderer()
        setPlatformRenderer(renderer)
        return try {
            renderer.renderPrivateShell(publicState, composable = content)
        } finally {
            clearPlatformRenderer()
        }
    }

    /**
     * Renders a Summon composable function as a streaming response.
     * This is useful for large pages or server-sent events.
     *
     * @param response The HttpServletResponse to write to
     * @param content The composable content to render
     */
    fun renderStream(
        response: HttpServletResponse,
        content: @Composable () -> Unit
    ) {
        // Set up the renderer
        // Set response headers
        response.contentType = "text/html; charset=UTF-8"

        val renderer = PlatformRenderer()
        setPlatformRenderer(renderer)

        val writer = response.writer
        try {
            writer.write("<!DOCTYPE html><html><head>")
            writer.write("<meta charset=\"UTF-8\">")
            writer.write("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">")
            writer.write("<title>Summon Streaming App</title></head><body>")
            writer.flush()

            val html = renderer.renderBodyFragment(content)

            writer.write(html)
            writer.write("</body></html>")
            writer.flush()
        } finally {
            clearPlatformRenderer()
        }
    }

    /** Provides spring boot renderer factory and constant members. */
    companion object {
        /**
         * Extension function to get a SpringBootRenderer for the current request.
         */
        fun getCurrentRenderer(): SpringBootRenderer {
            return SpringBootRenderer()
        }

        /**
         * Handles requests for Summon hydration assets from the library JAR.
         * Use this method in a Spring controller to serve assets.
         *
         * Supported paths:
         * - `/summon-hydration.JS` - JavaScript hydration client (for JS mode)
         * - `/summon-hydration.WASM` - WebAssembly module (stable name)
         * - `/summon-hydration.WASM.JS` - WASM loader script
         * - `/{hash}.WASM` - Hashed WASM files (webpack generates these with content hashes)
         *
         * Example usage in a controller:
         * ```kotlin
         * @GetMapping(
         *     "/summon-hydration.JS", "/summon-hydration.WASM", "/summon-hydration.WASM.JS",
         *     "/{hash:[a-f0-9]+}.WASM"
         * )
         * fun summonAssets(request: HttpServletRequest, response: HttpServletResponse) {
         *     SpringBootRenderer.handleSummonAsset(request, response)
         * }
         * ```
         */
        fun handleSummonAsset(request: HttpServletRequest, response: HttpServletResponse) {
            val path = request.servletPath

            // Determine the asset name based on the path
            val assetName = when {
                // Handle /static/* paths
                path.startsWith("/static/") -> path.removePrefix("/static/")
                // Handle hashed WASM files (e.g., /abc123def456.wasm)
                path.matches(Regex("^/[a-f0-9]+\\.wasm$")) -> path.removePrefix("/")
                // Handle root-level assets
                else -> path.substringAfterLast('/')
            }

            val contentType = when {
                assetName.endsWith(".wasm") && !assetName.endsWith(".wasm.js") -> "application/wasm"
                assetName.endsWith(".js") -> "application/javascript"
                else -> "application/octet-stream"
            }

            val payload = loadSummonAsset(assetName)
            if (payload != null) {
                response.status = HttpStatus.OK.value()
                response.contentType = contentType
                // Add cache headers for optimal performance
                response.setHeader(
                    codes.yousef.summon.ssr.CacheHeaders.Headers.CACHE_CONTROL,
                    codes.yousef.summon.ssr.CacheHeaders.forAsset(assetName)
                )
                response.outputStream.use { it.write(payload) }
            } else {
                response.status = HttpStatus.NOT_FOUND.value()
                response.contentType = MediaType.APPLICATION_JSON_VALUE
                response.writer.write("""{"status":"not-found","asset":"$assetName"}""")
            }
        }

        // Cache for compressed assets
        private val compressedAssetCache = ConcurrentHashMap<String, ByteArray>()
        private val rawAssetCache = ConcurrentHashMap<String, ByteArray>()

        /**
         * Returns a ResponseEntity for a Summon asset with gzip support.
         *
         * Example usage:
         * ```kotlin
         * @GetMapping("/summon-hydration.js")
         * fun summonJs(request: HttpServletRequest): ResponseEntity<ByteArray> =
         *     SpringBootRenderer.getSummonAsset("summon-hydration.JS", request)
         * ```
         */
        fun getSummonAsset(name: String, request: HttpServletRequest? = null): ResponseEntity<ByteArray> {
            val contentType = when {
                name.endsWith(".wasm") && !name.endsWith(".wasm.js") -> MediaType("application", "wasm")
                name.endsWith(".js") -> MediaType.parseMediaType("application/javascript")
                else -> MediaType.APPLICATION_OCTET_STREAM
            }

            val payload = loadSummonAssetCached(name) ?: return ResponseEntity.notFound().build()

            // Check if client accepts gzip
            val acceptEncoding = request?.getHeader("Accept-Encoding") ?: ""
            val useGzip = acceptEncoding.contains("gzip") && !name.endsWith(".wasm")

            val builder = ResponseEntity.ok()
                .contentType(contentType)
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000, immutable")
                .header(HttpHeaders.VARY, "Accept-Encoding")

            return if (useGzip) {
                val compressed = getCompressedAsset(name, payload)
                builder.header(HttpHeaders.CONTENT_ENCODING, "gzip")
                    .body(compressed)
            } else {
                builder.body(payload)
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
         * Handles callback execution requests from the hydration client.
         *
         * Example usage in a controller:
         * ```kotlin
         * @PostMapping("/summon/callback/{callbackId}")
         * fun callback(
         *     @PathVariable callbackId: String,
         *     @RequestHeader("X-Summon-Callback-Context") callbackContext: String?
         * ): ResponseEntity<String> {
         *     return SpringBootRenderer.handleCallback(callbackId, callbackContext)
         * }
         * ```
         */
        fun handleCallback(callbackId: String?, callbackContext: String?): ResponseEntity<String> {
            if (callbackId.isNullOrBlank() || callbackContext.isNullOrBlank()) {
                return ResponseEntity.badRequest()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"action":"error","status":"missing-capability"}""")
            }

            val executed = CallbackRegistry.executeRemoteCallback(callbackId, callbackContext)
            return if (executed) {
                ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"action":"reload","status":"ok"}""")
            } else {
                ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"action":"noop","status":"missing"}""")
            }
        }

        /**
         * Loads a Summon asset from the library JAR resources.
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
