package codes.yousef.summon.runtime

/** Marker attribute placed on the transparent element that hosts a render boundary. */
internal const val BOUNDARY_ATTRIBUTE = "data-summon-boundary"

private object BoundaryContentGroup
private object BoundaryFallbackGroup

/**
 * Renders [content] inside a layout-transparent boundary element (`display: contents`).
 *
 * If [content] throws while composing, every node it produced is discarded and [fallback]
 * renders in the same boundary element instead. Content and fallback compose in separate groups,
 * so remembered state on one side never lands in the other's slots. Cancellation is never
 * intercepted. This is the single rollback primitive behind error boundaries and suspense.
 */
internal fun PlatformRenderer.renderBoundary(
    content: @Composable () -> Unit,
    fallback: @Composable (Throwable) -> Unit
) = renderBoundaryElement(
    content = { compositionGroup(BoundaryContentGroup) { content() } },
    fallback = { error -> compositionGroup(BoundaryFallbackGroup) { fallback(error) } }
)

/** Platform rollback: renders [content] speculatively and replaces it with [fallback] on failure. */
internal expect fun PlatformRenderer.renderBoundaryElement(
    content: @Composable () -> Unit,
    fallback: @Composable (Throwable) -> Unit
)
