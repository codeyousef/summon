package codes.yousef.summon.ledgerly

fun main() = startLedgerly("JS") {
    route("/stage") { StageView() }
}
