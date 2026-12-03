package codes.yousef.summon.runtime

/** Marker attribute placed on the transparent element that hosts a render boundary. */
internal const val BOUNDARY_ATTRIBUTE = "data-summon-boundary"

/**
 * Renders [content] inside a layout-transparent boundary element (`display: contents`).
 *
 * If [content] throws while composing, every node it produced is discarded and [fallback]
 * renders in the same boundary element instead. Cancellation is never intercepted.
 * This is the single rollback primitive behind error boundaries and suspense.
 */
internal expect fun PlatformRenderer.renderBoundary(
    content: @Composable () -> Unit,
    fallback: @Composable (Throwable) -> Unit
)
