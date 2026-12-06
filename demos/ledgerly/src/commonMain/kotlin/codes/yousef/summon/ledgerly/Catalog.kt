package codes.yousef.summon.ledgerly

import codes.yousef.summon.adaptive.model.ActionInvocation
import codes.yousef.summon.adaptive.model.ActionRegistry
import codes.yousef.summon.adaptive.model.ParamSpec
import codes.yousef.summon.adaptive.model.ParamType
import codes.yousef.summon.adaptive.model.adaptiveAction

/** Invoice actions, shared by the browser app and the server-side macro compiler. */
fun invoiceActions(run: (ActionInvocation) -> Unit): ActionRegistry = ActionRegistry().apply {
    registerAll(
        adaptiveAction("bulk.print", "Print") { run(it) },
        adaptiveAction("bulk.archive", "Archive paid") { run(it) },
        adaptiveAction("bulk.duplicate", "Duplicate") { run(it) },
        adaptiveAction("bulk.mark-sent", "Mark as sent") { run(it) },
        adaptiveAction("filter.overdue", "Filter: Overdue", tags = setOf("filter")) { run(it) },
        adaptiveAction("sort.highest", "Sort: Highest", tags = setOf("sort")) { run(it) },
        adaptiveAction("export.csv", "Export CSV", requiredPermissions = setOf("invoices.export")) { run(it) },
        adaptiveAction(
            "remind.overdue", "Send reminders",
            description = "Email customers whose overdue invoices exceed an amount",
            requiredPermissions = setOf("invoices.remind"),
            parameters = listOf(ParamSpec("minAmount", ParamType.Decimal(min = 0.0)))
        ) { run(it) }
    )
}

/** Toolbar slot order: ties rank alphabetically, so the bulk.* actions start visible and the workflow starts in overflow. */
val toolbarActions = listOf("bulk.print", "bulk.archive", "bulk.duplicate", "bulk.mark-sent", "filter.overdue", "sort.highest", "export.csv", "remind.overdue")

fun actionIcon(id: String): String = when {
    id.startsWith("filter") -> "filter"
    id.startsWith("sort") -> "sort"
    id.startsWith("export") -> "download"
    id.startsWith("remind") -> "send"
    id == "bulk.print" -> "printer"
    id == "bulk.archive" -> "archive"
    id == "bulk.duplicate" -> "copy"
    id == "bulk.mark-sent" -> "check"
    else -> "zap"
}
