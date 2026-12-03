package codes.yousef.summon.network.ktor

import codes.yousef.summon.effects.HttpError
import codes.yousef.summon.effects.HttpRequest
import codes.yousef.summon.effects.HttpResponse
import codes.yousef.summon.network.NetworkAdapter
import io.ktor.client.HttpClient
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException

/**
 * [NetworkAdapter] backed by a Ktor [HttpClient], for applications that already standardize on
 * Ktor (engines, plugins, auth, logging). Requests and responses use Summon's models, and
 * failures are reported with the same [HttpError] types as Summon's built-in transport.
 *
 * @param client Configured Ktor client; the adapter does not close it.
 */
class KtorNetworkAdapter(private val client: HttpClient) : NetworkAdapter {
    /** Sends [request] through the Ktor client and converts the response to Summon's model. */
    override suspend fun execute(request: HttpRequest): HttpResponse {
        val response = try {
            client.request(request.url) {
                method = HttpMethod.parse(request.method.name)
                request.headers.forEach { (name, value) ->
                    if (!name.equals(HttpHeaders.ContentType, ignoreCase = true)) headers.append(name, value)
                }
                request.body?.let { body ->
                    val contentType = request.headers.entries
                        .firstOrNull { it.key.equals(HttpHeaders.ContentType, ignoreCase = true) }
                        ?.value?.let(ContentType::parse) ?: ContentType.Text.Plain
                    setBody(TextContent(body, contentType))
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: HttpError) {
            throw error
        } catch (_: Throwable) {
            throw HttpError.NetworkError()
        }
        val body = response.bodyAsText()
        request.responseByteLimit?.let { limit ->
            if (body.encodeToByteArray().size > limit) throw HttpError.ResponseTooLarge(limit)
        }
        return HttpResponse(
            status = response.status.value,
            statusText = response.status.description,
            headers = response.headers.entries().associate { (name, values) -> name to values.joinToString(", ") },
            body = body
        )
    }
}

/**
 * The Ktor-based default adapter: a [KtorNetworkAdapter] over `HttpClient()` with the platform's
 * bundled engine (the JDK client on the JVM, `fetch` in browsers).
 */
fun ktorNetworkAdapter(): NetworkAdapter = KtorNetworkAdapter(HttpClient())
