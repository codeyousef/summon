package codes.yousef.summon.adaptive.service

import codes.yousef.summon.adaptive.compiler.CompileResult
import codes.yousef.summon.adaptive.compiler.CompilerWire
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.post

/**
 * Mounts `POST {path}` for `RemoteMacroCompiler`.
 *
 * @param service Compiler service.
 * @param path Route path.
 * @param principal Resolves the signed-in caller; return null to reject with 401.
 */
fun Route.macroCompilerRoute(
    service: MacroCompilerService,
    path: String = "/api/adaptive/compile",
    principal: suspend ApplicationCall.() -> CompilerPrincipal?
) {
    post(path) {
        val caller = call.principal()
            ?: return@post call.respondText(
                CompilerWire.encodeResult(CompileResult.Failed("Sign in to create custom actions")),
                ContentType.Application.Json,
                HttpStatusCode.Unauthorized
            )
        val response = service.handle(caller, call.receiveText())
        call.respondText(response.body, ContentType.Application.Json, HttpStatusCode.fromValue(response.status))
    }
}
