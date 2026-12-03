package codes.yousef.summon.runtime

internal actual fun PlatformRenderer.renderBoundary(
    content: @Composable () -> Unit,
    fallback: @Composable (Throwable) -> Unit
) = renderBoundaryNode(content, fallback)
