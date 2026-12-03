package codes.yousef.summon.adaptive.ui

import codes.yousef.summon.adaptive.compiler.CompilerChain
import codes.yousef.summon.adaptive.engine.AdaptiveEngine
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.runtime.CompositionLocal
import codes.yousef.summon.runtime.ProvideCompositionLocal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * What adaptive composables need from their surroundings.
 *
 * @property engine The user's adaptive engine.
 * @property permissions The user's permissions.
 * @property compiler Compiler chain for shortcuts; null disables custom actions.
 * @property scope Scope in which clicks and compilations run.
 */
class AdaptiveEnvironment(
    val engine: AdaptiveEngine,
    val permissions: AdaptivePermissions,
    val compiler: CompilerChain? = null,
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
)

/** The adaptive environment of the composition; null outside [AdaptiveProvider]. */
val LocalAdaptiveEnvironment = CompositionLocal.compositionLocalOf<AdaptiveEnvironment?>(null)

/** Supplies the adaptive engine and the user's permissions to [content]. */
@Composable
fun AdaptiveProvider(environment: AdaptiveEnvironment, content: @Composable () -> Unit) {
    ProvideCompositionLocal(LocalAdaptiveEnvironment, environment, content)
}

internal fun requireAdaptiveEnvironment(): AdaptiveEnvironment =
    checkNotNull(LocalAdaptiveEnvironment.current) { "Adaptive composables must be inside AdaptiveProvider" }
