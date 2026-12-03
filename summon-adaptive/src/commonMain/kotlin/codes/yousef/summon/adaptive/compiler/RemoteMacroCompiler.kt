package codes.yousef.summon.adaptive.compiler

import codes.yousef.summon.adaptive.model.ActionDescriptor
import codes.yousef.summon.effects.HttpMethod
import codes.yousef.summon.effects.HttpRequest
import codes.yousef.summon.network.NetworkAdapter
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Body POSTed to a compiler endpoint. The server re-derives the catalog from its own registry
 * and the authenticated user, so [catalogIds] is advisory only.
 *
 * @property request What to compile.
 * @property catalogIds Actions the client believes the user may run.
 */
@Serializable
data class CompilerWireRequest(val request: CompileRequest, val catalogIds: List<String>)

/** JSON codec for the compiler wire protocol. */
object CompilerWire {
    /** Shared configuration for both ends of the protocol. */
    val json: Json = Json { ignoreUnknownKeys = true; classDiscriminator = "type" }

    /** Encodes a request body. */
    fun encodeRequest(request: CompilerWireRequest): String = json.encodeToString(CompilerWireRequest.serializer(), request)

    /** Decodes a request body, or null when malformed. */
    fun decodeRequest(body: String): CompilerWireRequest? =
        runCatching { json.decodeFromString(CompilerWireRequest.serializer(), body) }.getOrNull()

    /** Encodes a response body. */
    fun encodeResult(result: CompileResult): String = json.encodeToString(CompileResult.serializer(), result)

    /** Decodes a response body, or null when malformed. */
    fun decodeResult(body: String): CompileResult? =
        runCatching { json.decodeFromString(CompileResult.serializer(), body) }.getOrNull()
}

/**
 * Sends requests to a developer-hosted compiler endpoint (see `MacroCompilerService` on the JVM).
 * No API key ever reaches the client: the endpoint authenticates the user with the app's own
 * session and holds any provider credentials itself.
 *
 * @param network Transport (inject interceptors for auth headers or CSRF).
 * @param endpoint Endpoint URL, e.g. `/api/adaptive/compile`.
 */
class RemoteMacroCompiler(
    private val network: NetworkAdapter,
    private val endpoint: String
) : MacroCompiler {
    override val name: String = "remote"

    override suspend fun isAvailable(): Boolean = true

    override suspend fun compile(request: CompileRequest, catalog: List<ActionDescriptor>): CompileResult {
        val response = network.execute(
            HttpRequest(
                url = endpoint,
                method = HttpMethod.POST,
                headers = mapOf("Content-Type" to "application/json", "Accept" to "application/json"),
                body = CompilerWire.encodeRequest(CompilerWireRequest(request, catalog.map { it.id }))
            )
        )
        if (!response.isSuccess) return CompileResult.Failed("compiler endpoint returned ${response.status}")
        return CompilerWire.decodeResult(response.body) ?: CompileResult.Failed("compiler endpoint returned an invalid body")
    }
}
