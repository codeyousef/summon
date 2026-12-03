package codes.yousef.summon.adaptivefixture

import codes.yousef.summon.mountComposableRoot

fun main() {
    val demo = InvoiceDemo("WASM")
    mountComposableRoot("root") { demo.Content() }
    demo.start()
}
