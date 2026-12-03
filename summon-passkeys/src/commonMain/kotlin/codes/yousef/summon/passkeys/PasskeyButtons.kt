package codes.yousef.summon.passkeys

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.input.Button
import codes.yousef.summon.components.input.ButtonVariant
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.attribute
import codes.yousef.summon.runtime.DisposableEffect
import codes.yousef.summon.runtime.remember
import codes.yousef.summon.state.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@Composable
private fun PasskeyActionButton(
    label: String,
    busyLabel: String,
    modifier: Modifier,
    variant: ButtonVariant,
    action: suspend () -> PasskeyOutcome,
    onOutcome: (PasskeyOutcome) -> Unit
) {
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    DisposableEffect(scope) { { scope.cancel() } }
    val busy = remember { mutableStateOf(false) }
    Button(
        onClick = {
            if (!busy.value) {
                busy.value = true
                scope.launch {
                    try {
                        onOutcome(action())
                    } finally {
                        busy.value = false
                    }
                }
            }
        },
        label = if (busy.value) busyLabel else label,
        disabled = busy.value,
        variant = variant,
        modifier = modifier.attribute("aria-busy", busy.value.toString())
    )
}

/** Button that signs in with a passkey (any passkey for this site, or one for [username]). */
@Composable
fun PasskeySignInButton(
    flows: PasskeyFlows,
    onOutcome: (PasskeyOutcome) -> Unit,
    username: String? = null,
    label: String = "Sign in with a passkey",
    modifier: Modifier = Modifier()
) = PasskeyActionButton(label, "Waiting for passkey…", modifier, ButtonVariant.PRIMARY, { flows.signIn(username) }, onOutcome)

/** Button that registers a passkey for the signed-in user. */
@Composable
fun PasskeyRegisterButton(
    flows: PasskeyFlows,
    onOutcome: (PasskeyOutcome) -> Unit,
    label: String = "Create a passkey",
    modifier: Modifier = Modifier()
) = PasskeyActionButton(label, "Creating passkey…", modifier, ButtonVariant.SECONDARY, { flows.register() }, onOutcome)
