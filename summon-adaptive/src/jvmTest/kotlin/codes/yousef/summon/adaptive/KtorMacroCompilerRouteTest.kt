package codes.yousef.summon.adaptive

import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.compiler.CompileRequest
import codes.yousef.summon.adaptive.compiler.CompileResult
import codes.yousef.summon.adaptive.compiler.CompilerWire
import codes.yousef.summon.adaptive.compiler.CompilerWireRequest
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.service.CompilerPrincipal
import codes.yousef.summon.adaptive.service.MacroCompilerService
import codes.yousef.summon.adaptive.service.macroCompilerRoute
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class KtorMacroCompilerRouteTest {
    @Test
    fun routeCompilesForSignedInCallersAndRejectsAnonymousOnes() = testApplication {
        val service = MacroCompilerService(InvoiceCatalog().registry, languageModel = null)
        var caller: CompilerPrincipal? = CompilerPrincipal(AdaptiveScope("acme", "dana"), AdaptivePermissions.None)
        routing { macroCompilerRoute(service) { caller } }
        val body = CompilerWire.encodeRequest(CompilerWireRequest(CompileRequest.FromText("filter", "toolbar"), emptyList()))

        val compiled = client.post("/api/adaptive/compile") { setBody(body) }
        assertEquals(HttpStatusCode.OK, compiled.status)
        assertIs<CompileResult.Compiled>(CompilerWire.decodeResult(compiled.bodyAsText()))

        caller = null
        val anonymous = client.post("/api/adaptive/compile") { setBody(body) }
        assertEquals(HttpStatusCode.Unauthorized, anonymous.status)
        assertIs<CompileResult.Failed>(CompilerWire.decodeResult(anonymous.bodyAsText()))
    }
}
