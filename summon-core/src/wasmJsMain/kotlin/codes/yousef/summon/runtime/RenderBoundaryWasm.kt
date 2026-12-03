package codes.yousef.summon.runtime

internal actual fun PlatformRenderer.renderBoundaryElement(
    content: @Composable () -> Unit,
    fallback: @Composable (Throwable) -> Unit
) = renderBoundaryNode(content, fallback)
