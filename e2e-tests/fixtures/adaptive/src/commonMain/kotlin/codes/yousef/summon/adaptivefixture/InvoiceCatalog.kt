package codes.yousef.summon.adaptivefixture

import codes.yousef.summon.adaptive.model.ActionInvocation
import codes.yousef.summon.adaptive.model.ActionRegistry
import codes.yousef.summon.adaptive.model.ParamSpec
import codes.yousef.summon.adaptive.model.ParamType
import codes.yousef.summon.adaptive.model.adaptiveAction

/** The invoice actions, shared by the browser app and the server-side compiler service. */
fun invoiceActionRegistry(run: (ActionInvocation) -> Unit): ActionRegistry = ActionRegistry().apply {
    registerAll(
        adaptiveAction("filter.overdue", "Filter: Overdue", tags = setOf("filter")) { run(it) },
        adaptiveAction("sort.highest", "Sort: Highest") { run(it) },
        adaptiveAction("export.csv", "Export CSV", requiredPermissions = setOf("invoices.export")) { run(it) },
        adaptiveAction(
            "remind.overdue", "Send reminders",
            description = "Email customers whose overdue invoices exceed an amount",
            requiredPermissions = setOf("invoices.remind"),
            parameters = listOf(ParamSpec("minAmount", ParamType.Decimal(min = 0.0)))
        ) { run(it) },
        adaptiveAction("archive.paid", "Archive paid") { run(it) },
        adaptiveAction("print", "Print") { run(it) }
    )
}
