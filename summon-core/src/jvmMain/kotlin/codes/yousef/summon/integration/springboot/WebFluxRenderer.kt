package codes.yousef.summon.integration.springboot

import codes.yousef.summon.security.PublicHydrationState
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.PlatformRenderer
import codes.yousef.summon.runtime.clearPlatformRenderer
import codes.yousef.summon.runtime.setPlatformRenderer
import kotlinx.html.*
import kotlinx.html.stream.createHTML
import reactor.core.publisher.Mono
import reactor.core.scheduler.Schedulers
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity

/**
 * Integration class for rendering Summon components in a Spring WebFlux application.
 * This class provides methods to easily render Summon components to reactive responses.
 *
 * IMPORTANT: To use this class, you must add the following dependencies to your project:
 * - org.springframework.boot:spring-boot-starter-webflux
 * - io.projectreactor.kotlin:reactor-kotlin-extensions
 */
class WebFluxRenderer {

    /**
     * Renders a Summon component as HTML and returns it as a Mono<String>.
     * This is useful for returning HTML responses in WebFlux controllers.
     *
     * @param content The composable function that defines the UI to render
     * @return A Mono<String> containing the HTML representation of the component
     */
    fun renderHtml(content: @Composable () -> Unit): Mono<String> {
        return Mono.fromCallable {
            val renderer = PlatformRenderer()
            setPlatformRenderer(renderer)
            try {
                createHTML().html {
                    head {
                        meta(charset = "UTF-8")
                        meta(name = "viewport", content = "width=device-width, initial-scale=1.0")
                        title("Summon WebFlux Application")
                        style {
                            unsafe {
                                +"""
                            body { 
                                font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif;
                                margin: 0;
                                padding: 20px;
                                color: #333;
                            }
                            """
                            }
                        }
                    }
                    body {
                        content()
                    }
                }
            } finally {
                clearPlatformRenderer()
            }
        }.subscribeOn(Schedulers.boundedElastic())
    }

    /**
     * Renders a Summon component as a stream of HTML and returns it as a Mono<String>.
     * This is useful for server-sent events (SSE) or streaming responses in WebFlux applications.
     *
     * @param content The composable function that defines the UI to render
     * @return A Mono<String> containing the HTML representation of the component
     */
    fun renderStream(content: @Composable () -> Unit): Mono<String> {
        return Mono.fromCallable {
            val renderer = PlatformRenderer()
            setPlatformRenderer(renderer)
            try {
                val body = renderer.renderBodyFragment(content)
                createHTML().html {
                    head {
                        meta(charset = "UTF-8")
                        meta(name = "viewport", content = "width=device-width, initial-scale=1.0")
                        title("Summon WebFlux Stream")
                    }
                    body {
                        unsafe { +body }
                    }
                }
            } finally {
                clearPlatformRenderer()
            }
        }.subscribeOn(Schedulers.boundedElastic())
    }

    /**
     * Renders a strict-CSP hydrated response with its per-document style nonce.
     */
    fun renderHydrated(content: @Composable () -> Unit): Mono<ResponseEntity<String>> = renderHydrated(null, content)

    /** [renderHydrated] with audited [publicState] embedded for hydration. */
    fun renderHydrated(publicState: PublicHydrationState?, content: @Composable () -> Unit): Mono<ResponseEntity<String>> {
        return Mono.fromCallable {
            val renderer = PlatformRenderer()
            setPlatformRenderer(renderer)
            try {
                val document = renderer.renderPrivateShell(publicState, composable = content)
                ResponseEntity.ok()
                    .header("Content-Security-Policy", document.contentSecurityPolicy)
                    .contentType(MediaType.TEXT_HTML)
                    .body(document.html)
            } finally {
                clearPlatformRenderer()
            }
        }.subscribeOn(Schedulers.boundedElastic())
    }
}
