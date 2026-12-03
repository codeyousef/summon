package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.behavior.ActionEvent
import codes.yousef.summon.adaptive.behavior.AdaptiveContext
import codes.yousef.summon.adaptive.model.ActionRegistry
import codes.yousef.summon.adaptive.model.ParamSpec
import codes.yousef.summon.adaptive.model.ParamType
import codes.yousef.summon.adaptive.model.adaptiveAction

/** Invoice-manager catalog shared by the adaptive tests. */
internal class InvoiceCatalog {
    val executed = mutableListOf<String>()
    val registry = ActionRegistry().apply {
        registerAll(
            adaptiveAction("filter.overdue", "Filter: Overdue", tags = setOf("filter")) { executed += it.actionId },
            adaptiveAction("sort.highest", "Sort: Highest") { executed += it.actionId },
            adaptiveAction("export.csv", "Export CSV", requiredPermissions = setOf("invoices.export")) { executed += it.actionId },
            adaptiveAction(
                "remind.overdue", "Send reminders",
                requiredPermissions = setOf("invoices.remind"),
                parameters = listOf(ParamSpec("minAmount", ParamType.Decimal(min = 0.0)), ParamSpec("channel", ParamType.Choice(listOf("email", "sms")), required = false))
            ) { executed += "${it.actionId}>${it.double("minAmount")?.toLong()}" },
            adaptiveAction("archive.paid", "Archive paid") { executed += it.actionId },
            adaptiveAction("print", "Print") { executed += it.actionId }
        )
    }
}

internal val invoicesContext = AdaptiveContext("/invoices", mapOf("view" to "all"))

internal fun click(itemId: String, at: Long, slot: String = "toolbar", context: AdaptiveContext = invoicesContext) =
    ActionEvent(itemId, slot, context.contextHash, context.routeHash, at)
