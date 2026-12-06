package codes.yousef.summon.ledgerly

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val LedgerJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Serializable
data class Invoice(
    val id: String,
    val customer: String,
    val contact: String,
    val amount: Double,
    val issued: String,
    val due: String,
    val status: String,
    val daysOverdue: Int = 0
)

@Serializable
data class Customer(val id: String, val name: String, val contact: String, val outstanding: Double, val paidYtd: Double, val invoices: Int)

@Serializable
data class Metrics(val outstanding: Double, val overdue: Double, val collected30d: Double, val dso: Int, val activeCustomers: Int)

@Serializable
data class Point(val label: String, val amount: Double)

@Serializable
data class AgingBucket(val label: String, val amount: Double, val count: Int)

@Serializable
data class Debtor(val customer: String, val amount: Double, val days: Int)

@Serializable
data class PaymentResult(val customerId: String, val amount: Double, val remaining: Double)

@Serializable
data class CreatedInvoice(val id: String, val customer: String, val amount: Double)

fun statusClass(status: String): String = when (status) {
    "Overdue" -> "overdue"
    "Paid" -> "paid"
    "Sent" -> "sent"
    "Due soon" -> "due"
    else -> "draft"
}

@Serializable
data class Member(val name: String, val email: String)
