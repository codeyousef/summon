package codes.yousef.summon.ssr.middleware

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.CompositionLocal
import codes.yousef.summon.runtime.ProvideCompositionLocal

/** The request context injected by SSR middleware; null outside a server-rendered request. */
val LocalRequestContext = CompositionLocal.compositionLocalOf<RequestContext?>(null)

/** Makes [context] readable via [requestAttribute] inside [content]. */
@Composable
fun ProvideRequestContext(context: RequestContext, content: @Composable () -> Unit) {
    ProvideCompositionLocal(LocalRequestContext, context, content)
}

/** Reads the value middleware injected under [key], or null. */
@Composable
fun <T : Any> requestAttribute(key: RequestAttributeKey<T>): T? = LocalRequestContext.current?.get(key)
