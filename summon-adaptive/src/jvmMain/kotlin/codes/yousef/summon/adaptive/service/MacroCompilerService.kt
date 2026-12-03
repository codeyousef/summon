package codes.yousef.summon.adaptive.service

import codes.yousef.summon.adaptive.behavior.AdaptiveScope
import codes.yousef.summon.adaptive.compiler.CompileOutcome
import codes.yousef.summon.adaptive.compiler.CompileResult
import codes.yousef.summon.adaptive.compiler.CompilerChain
import codes.yousef.summon.adaptive.compiler.CompilerWire
import codes.yousef.summon.adaptive.compiler.CompilerWireRequest
import codes.yousef.summon.adaptive.compiler.DeterministicCompiler
import codes.yousef.summon.adaptive.compiler.FeatureRequestEvent
import codes.yousef.summon.adaptive.compiler.FixedWindowRateLimiter
import codes.yousef.summon.adaptive.compiler.LanguageModelBackend
import codes.yousef.summon.adaptive.compiler.LanguageModelCompiler
import codes.yousef.summon.adaptive.compiler.MacroDraft
import codes.yousef.summon.adaptive.model.ActionRegistry
import codes.yousef.summon.adaptive.model.AdaptivePermissions
import codes.yousef.summon.adaptive.model.MacroValidator
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The authenticated caller, resolved by the host framework from its own session.
 *
 * @property scope Tenant and user.
 * @property permissions Permissions they hold.
 */
data class CompilerPrincipal(val scope: AdaptiveScope, val permissions: AdaptivePermissions)

/**
 * A framework-neutral HTTP response.
 *
 * @property status HTTP status code.
 * @property body JSON body ([CompilerWire] format).
 */
data class CompilerHttpResponse(val status: Int, val body: String)

/**
 * Server-side macro compiler endpoint logic, independent of Ktor, Spring, or Quarkus.
 *
 * Each call is rate limited per tenant and user, and the catalog shown to the model is stripped
 * to the actions the authenticated user may run before anything leaves the server. Model output
 * is validated, and the deterministic compiler is used when the model is unavailable or wrong.
 * Provider credentials stay on the server; clients never see them.
 *
 * @param registry The server's action registry (authoritative; the client's catalog is ignored).
 * @param languageModel Backend for the configured provider, or null for deterministic-only.
 * @param rateLimiter Per-user compile budget (20 per day by default).
 * @param maxSteps Step cap for compiled macros.
 * @param onFeatureRequest Receives unsupported requests for the product backlog.
 */
class MacroCompilerService(
    registry: ActionRegistry,
    languageModel: LanguageModelBackend?,
    private val rateLimiter: FixedWindowRateLimiter = FixedWindowRateLimiter(),
    maxSteps: Int = 10,
    onFeatureRequest: (FeatureRequestEvent) -> Unit = {}
) {
    private val chain = CompilerChain(
        registry = registry,
        validator = MacroValidator(registry, maxSteps),
        compilers = listOfNotNull(
            languageModel?.let { LanguageModelCompiler(it, name = "server-llm", maxSteps = maxSteps) },
            DeterministicCompiler()
        ),
        onFeatureRequest = onFeatureRequest
    )
    private val limiterLock = Mutex()

    /** Compiles [request] for [principal]. */
    suspend fun compile(principal: CompilerPrincipal, request: CompilerWireRequest): CompilerHttpResponse {
        val allowed = limiterLock.withLock { rateLimiter.tryAcquire(principal.scope.storageKey) }
        if (!allowed) return respond(429, CompileResult.Failed("Daily custom-action limit reached"))
        val result = when (val outcome = chain.compile(request.request, principal.permissions)) {
            is CompileOutcome.Compiled -> CompileResult.Compiled(MacroDraft(outcome.macro.label, outcome.macro.steps))
            is CompileOutcome.Unsupported -> CompileResult.Unsupported(outcome.userMessage, outcome.event.missingCapability)
            is CompileOutcome.Failed -> CompileResult.Failed(outcome.reasons.joinToString("; "))
        }
        return respond(200, result)
    }

    /** Parses a raw JSON [body] and compiles it; malformed bodies get a 400. */
    suspend fun handle(principal: CompilerPrincipal, body: String): CompilerHttpResponse {
        val request = CompilerWire.decodeRequest(body) ?: return respond(400, CompileResult.Failed("Malformed compile request"))
        return compile(principal, request)
    }

    private fun respond(status: Int, result: CompileResult) = CompilerHttpResponse(status, CompilerWire.encodeResult(result))
}
