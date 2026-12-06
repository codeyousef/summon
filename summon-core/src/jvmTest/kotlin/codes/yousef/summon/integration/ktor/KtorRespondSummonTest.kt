package codes.yousef.summon.integration.ktor

import codes.yousef.summon.components.display.Text
import codes.yousef.summon.components.foundation.ClientBundle
import codes.yousef.summon.components.foundation.DocumentAttributes
import codes.yousef.summon.components.foundation.ScriptTag
import codes.yousef.summon.integration.ktor.KtorRenderer.Companion.respondSummon
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KtorRespondSummonTest {
    @Test
    fun respondSummonRendersSummonComposablesInAStandardsModeDocument() = testApplication {
        routing {
            get("/") {
                call.respondSummon(title = "Ledgerly") {
                    DocumentAttributes("data-theme" to "dark")
                    ClientBundle("/bundle.js")
                    Text("Invoices for Acme Corp")
                    ScriptTag("/app.js")
                }
            }
        }
        val response = client.get("/")
        assertEquals(HttpStatusCode.OK, response.status)
        val html = response.bodyAsText()
        assertTrue(html.trimStart().startsWith("<!DOCTYPE html>", ignoreCase = true), "document must be in standards mode")
        assertContains(html, "<title>Ledgerly</title>")
        assertContains(html, "Invoices for Acme Corp")
        assertContains(html, "src=\"/app.js\"")
        assertContains(html, "data-theme=\"dark\"")
        assertContains(html, "src=\"/bundle.js\"")
    }
}
