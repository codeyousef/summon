package codes.yousef.summon.ledgerly

import codes.yousef.summon.annotation.Composable
import codes.yousef.summon.components.input.TextField
import codes.yousef.summon.desktop.communication.createBroadcastChannel
import codes.yousef.summon.modifier.Modifier
import codes.yousef.summon.modifier.attribute
import codes.yousef.summon.state.snapshot.ConflictResolution
import codes.yousef.summon.state.mutableStateOf
import codes.yousef.summon.state.snapshot.AppStateSnapshot
import codes.yousef.summon.state.snapshot.SnapshotApplyReport
import codes.yousef.summon.state.snapshot.StateSnapshotRegistry
import kotlinx.serialization.builtins.serializer

/**
 * One device editing a draft invoice. Its state is registered with a [StateSnapshotRegistry],
 * handed off whole to another device, and merged after both edited offline (video 6).
 */
class HandoffScreen(private val device: String) {
    private val me = if (device == "desk") "Office desktop" else "Laptop"
    private val other = if (device == "desk") "Laptop" else "Office desktop"
    private val customer = mutableStateOf("")
    private val amount = mutableStateOf("")
    private val terms = mutableStateOf("Net 30")
    private val notes = mutableStateOf("")
    private val registry = StateSnapshotRegistry(instanceId = device).apply {
        register("draft.customer", customer, String.serializer())
        register("draft.amount", amount, String.serializer())
        register("draft.terms", terms, String.serializer())
        register("draft.notes", notes, String.serializer())
    }
    private val online = mutableStateOf(true)
    private val report = mutableStateOf<Pair<String, List<Pair<String, String>>>?>(null)
    private val flashed = mutableStateOf(setOf<String>())
    private val revision = mutableStateOf(0L)
    private var lastSynced: AppStateSnapshot? = null
    private val channel = createBroadcastChannel("ledgerly-handoff")

    init {
        listOf(customer, amount, terms, notes).forEach { state -> state.addListener { revision.value = currentRevision() } }
        channel.onMessage { raw -> receive(raw) }
    }

    private fun currentRevision(): Long = registry.snapshot().entries.values.maxOfOrNull { it.revision } ?: 0

    private fun send(kind: String) {
        channel.postMessage("$kind|$device|${registry.snapshot().encode()}")
    }

    private fun receive(raw: String) {
        val (kind, from, payload) = raw.split("|", limit = 3).takeIf { it.size == 3 } ?: return
        if (from == device || !online.value) return
        val remote = AppStateSnapshot.decode(payload) ?: return
        when (kind) {
            "handoff" -> {
                val result = registry.restore(remote)
                lastSynced = registry.snapshot()
                show("Picked up the draft from $other", result, restored = true)
            }
            "sync", "reply" -> {
                val result = registry.merge(remote, base = lastSynced)
                lastSynced = registry.snapshot()
                show(if (kind == "sync") "Merged changes from $other" else "In sync with $other", result, restored = false)
                if (kind == "sync") send("reply")
            }
        }
        revision.value = currentRevision()
    }

    private fun show(title: String, result: SnapshotApplyReport, restored: Boolean) {
        val lines = mutableListOf<Pair<String, String>>()
        val conflictKeys = result.conflicts.map { it.first.key }.toSet()
        result.applied.filterNot { it in conflictKeys }.sorted().forEach { lines += it to if (restored) "restored" else "taken from $other" }
        result.conflicts.forEach { (conflict, resolution) ->
            val winner = when (resolution) {
                ConflictResolution.KeepLocal -> "kept this device's value"
                ConflictResolution.TakeRemote -> "took $other's value"
                is ConflictResolution.Merged -> "merged"
            }
            lines += conflict.key to "changed on both · last writer wins (rev ${conflict.local.revision} vs ${conflict.remote.revision}) → $winner"
        }
        if (lines.isEmpty()) lines += "—" to "nothing new"
        report.value = title to lines
        flashed.value = result.applied
        Toasts.show(title, "${result.applied.size} field${if (result.applied.size == 1) "" else "s"} updated", kind = "info", icon = "swap")
    }

    @Composable
    fun Content() {
        Div("device") {
            Div("device-bar") {
                Div("logo") { T("L") }
                Div("user-text") { T("Draft invoice", "user-name"); T("$me · instance ‘$device’", "user-mail") }
                Div("grow")
                T("Lamport rev ${revision.value}", "rev")
                Div(if (online.value) "status-dot" else "status-dot off")
                T(if (online.value) "Online" else "Offline", "who-name")
                Div(if (online.value) "switch on" else "switch", modifier = attr("data-online", device), onClick = { online.value = !online.value }) { Tag("i", "knob") }
            }
            Div("device-body") {
                Div("card") {
                    Div("card-body") {
                        Div("form-grid") {
                            Input("draft.customer", "Customer", customer, "Customer name")
                            Input("draft.amount", "Amount", amount, "0.00", prefix = "$")
                            Div("field") {
                                Tag("label", "field-label") { T("Payment terms") }
                                Div(if ("draft.terms" in flashed.value) "chips flash" else "chips") {
                                    listOf("Net 15", "Net 30", "Net 45").forEach { option ->
                                        Div(if (terms.value == option) "chip on" else "chip", modifier = attr("data-terms", option), onClick = { terms.value = option }) { T(option) }
                                    }
                                }
                            }
                            Input("draft.notes", "Notes", notes, "Add a note for the customer", full = true)
                        }
                    }
                    Div("form-foot") {
                        Div("grow")
                        Btn("btn", modifier = attr("data-sync", device), onClick = { if (online.value) send("sync") }) { Icon("refresh", "sm"); T("Sync now") }
                        Btn("btn primary", modifier = attr("data-handoff", device), onClick = { if (online.value) send("handoff") }) { Icon("swap", "sm"); T("Hand off to $other") }
                    }
                }
                report.value?.let { (title, lines) ->
                    Div("report") {
                        Div("report-title") { Icon("check-circle", "sm"); T(title) }
                        lines.forEach { (key, what) -> Div("report-line") { T(key, "report-key"); T(what) } }
                    }
                }
            }
        }
        Toasts.Host()
    }

    @Composable
    private fun Input(key: String, label: String, state: codes.yousef.summon.state.MutableState<String>, placeholder: String, prefix: String? = null, full: Boolean = false) {
        Div("field${if (full) " full" else ""}") {
            Tag("label", "field-label") { T(label) }
            Div((if (prefix != null) "input-wrap has-prefix" else "input-wrap") + if (key in flashed.value) " flash" else "") {
                prefix?.let { T(it, "prefix") }
                TextField(value = state.value, onValueChange = { state.value = it }, placeholder = placeholder,
                    modifier = Modifier().attribute("data-field", key).attribute("autocomplete", "off"))
            }
        }
    }
}
