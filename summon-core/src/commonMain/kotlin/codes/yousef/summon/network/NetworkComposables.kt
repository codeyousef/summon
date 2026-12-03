package codes.yousef.summon.network

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.CompositionLocal
import codes.yousef.summon.runtime.ProvideCompositionLocal

/** The [NetworkAdapter] available to the composition; null when none is provided. */
val LocalNetworkAdapter = CompositionLocal.compositionLocalOf<NetworkAdapter?>(null)

/** Makes [adapter] available to [content] through [LocalNetworkAdapter]. */
@Composable
fun NetworkAdapterProvider(adapter: NetworkAdapter, content: @Composable () -> Unit) {
    ProvideCompositionLocal(LocalNetworkAdapter, adapter, content)
}
