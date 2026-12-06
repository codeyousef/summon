package codes.yousef.summon.ledgerly

/** In-memory books for Acme Corp. */
class DemoData {
    var invoices: List<Invoice> = emptyList(); private set
    var customers: List<Customer> = emptyList(); private set

    init { reset() }

    fun reset() {
        invoices = listOf(
            Invoice("INV-1038", "Lumen Health", "Priya Raman", 21600.0, "Oct 2", "Nov 1", "Overdue", 35),
            Invoice("INV-1039", "Northwind Traders", "Liam Carter", 12480.0, "Oct 9", "Nov 8", "Overdue", 28),
            Invoice("INV-1040", "Kestrel Robotics", "Sofia Mendes", 8950.0, "Oct 15", "Nov 14", "Overdue", 22),
            Invoice("INV-1041", "Harbor & Pine", "Noah Fischer", 4320.0, "Oct 20", "Nov 19", "Overdue", 17),
            Invoice("INV-1042", "Brightline Logistics", "Maya Okafor", 2740.0, "Oct 28", "Nov 27", "Overdue", 9),
            Invoice("INV-1043", "Atlas Freight", "Ethan Brooks", 320.0, "Nov 1", "Dec 1", "Overdue", 5),
            Invoice("INV-1044", "Juniper Studio", "Ava Lindqvist", 6150.0, "Nov 10", "Dec 10", "Due soon"),
            Invoice("INV-1045", "Meridian Bank", "Oliver Grant", 18900.0, "Nov 12", "Dec 12", "Sent"),
            Invoice("INV-1046", "Fable & Co", "Chloe Martin", 3480.0, "Nov 18", "Dec 18", "Sent"),
            Invoice("INV-1047", "Solace Energy", "Hugo Laurent", 9725.0, "Nov 3", "Dec 3", "Paid"),
            Invoice("INV-1048", "Cobalt Systems", "Isla Novak", 1260.0, "Nov 22", "Dec 22", "Draft"),
            Invoice("INV-1049", "Verdant Farms", "Mateo Silva", 5400.0, "Nov 24", "Dec 24", "Draft"),
        )
        customers = listOf(
            Customer("lumen", "Lumen Health", "Priya Raman", 21600.0, 86400.0, 3),
            Customer("northwind", "Northwind Traders", "Liam Carter", 12480.0, 41200.0, 2),
            Customer("meridian", "Meridian Bank", "Oliver Grant", 18900.0, 132000.0, 1),
            Customer("kestrel", "Kestrel Robotics", "Sofia Mendes", 8950.0, 27600.0, 2),
            Customer("juniper", "Juniper Studio", "Ava Lindqvist", 6150.0, 18450.0, 1),
            Customer("harbor", "Harbor & Pine", "Noah Fischer", 4320.0, 12960.0, 1),
            Customer("brightline", "Brightline Logistics", "Maya Okafor", 2740.0, 54800.0, 1),
        )
    }

    fun metrics() = Metrics(
        outstanding = customers.sumOf { it.outstanding },
        overdue = invoices.filter { it.status == "Overdue" }.sumOf { it.amount },
        collected30d = 212480.0 + (initialOutstanding - customers.sumOf { it.outstanding }),
        dso = 31,
        activeCustomers = customers.size
    )

    private val initialOutstanding = 75140.0

    fun recordPayment(customerId: String): PaymentResult {
        val customer = customers.first { it.id == customerId }
        val paid = customer.outstanding
        customers = customers.map { if (it.id == customerId) it.copy(outstanding = 0.0, paidYtd = it.paidYtd + paid, invoices = 0) else it }
        return PaymentResult(customerId, paid, 0.0)
    }

    fun create(number: String, customer: String, email: String, amount: Double): CreatedInvoice {
        invoices = invoices + Invoice(number, customer, email, amount, "Dec 6", "Jan 5", "Draft")
        return CreatedInvoice(number, customer, amount)
    }

    val revenue = listOf(Point("Jul", 148200.0), Point("Aug", 163900.0), Point("Sep", 139400.0), Point("Oct", 187300.0), Point("Nov", 176800.0), Point("Dec", 204600.0))
    val aging = listOf(AgingBucket("Current", 68400.0, 14), AgingBucket("1–30 days", 41250.0, 9), AgingBucket("31–60 days", 23800.0, 4), AgingBucket("61–90+ days", 14610.0, 2))
    val debtors = listOf(Debtor("Lumen Health", 21600.0, 35), Debtor("Northwind Traders", 12480.0, 28), Debtor("Kestrel Robotics", 8950.0, 22), Debtor("Harbor & Pine", 4320.0, 17))
    val dso = listOf(Point("Jul", 44.0), Point("Aug", 41.0), Point("Sep", 38.0), Point("Oct", 36.0), Point("Nov", 33.0), Point("Dec", 31.0))
    val forecast = listOf(Point("W1", 38200.0), Point("W2", 45100.0), Point("W3", 29800.0), Point("W4", 52600.0), Point("W5", 41900.0), Point("W6", 47300.0))
}
