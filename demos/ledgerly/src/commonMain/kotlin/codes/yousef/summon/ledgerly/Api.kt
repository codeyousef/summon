package codes.yousef.summon.ledgerly

import codes.yousef.summon.effects.monotonicTimeMillis
import codes.yousef.summon.effects.HttpMethod
import codes.yousef.summon.effects.HttpRequest
import codes.yousef.summon.network.HttpClientNetworkAdapter
import codes.yousef.summon.network.NetworkInterceptor
import codes.yousef.summon.network.defaultHeader
import codes.yousef.summon.network.withInterceptors
import codes.yousef.summon.state.mutableStateOf
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer

/** One request seen by the logging interceptor. */
data class NetworkEntry(val seq: Int, val method: String, val url: String, val status: Int, val millis: Int, val workspace: String?)

/** Requests observed by [Api]'s interceptor; drives the in-app network inspector. */
object NetworkLog {
    val entries = mutableStateOf(listOf<NetworkEntry>())
    /** Requests that reached the macro compiler endpoint (the only place a model can run). */
    val compilerCalls = mutableStateOf(0)
    private var seq = 0
    fun record(entry: (Int) -> NetworkEntry) {
        seq += 1
        val built = entry(seq)
        if (built.url.startsWith("/api/adaptive")) compilerCalls.value += 1
        entries.value = (listOf(built) + entries.value).take(8)
    }
}

/** Ledgerly's API client: Summon's network adapter plus two interceptors. */
object Api {
    val network = HttpClientNetworkAdapter().withInterceptors(
        defaultHeader("X-Workspace") { "acme-corp" },
        NetworkInterceptor { request, proceed ->
            val started = monotonicTimeMillis()
            val response = proceed(request)
            NetworkLog.record { seq ->
                NetworkEntry(seq, request.method.name, request.url, response.status, (monotonicTimeMillis() - started).toInt(), request.headers["X-Workspace"])
            }
            response
        }
    )

    suspend fun <T> get(url: String, serializer: KSerializer<T>): T {
        val response = network.execute(HttpRequest(url))
        check(response.isSuccess) { errorMessage(response.body, response.status) }
        return LedgerJson.decodeFromString(serializer, response.body)
    }

    suspend fun <T> post(url: String, body: String, serializer: KSerializer<T>): T {
        val response = network.execute(HttpRequest(url, HttpMethod.POST, mapOf("Content-Type" to "application/json"), body))
        check(response.isSuccess) { errorMessage(response.body, response.status) }
        return LedgerJson.decodeFromString(serializer, response.body)
    }

    suspend fun invoices() = get("/api/invoices", ListSerializer(Invoice.serializer()))

    private fun errorMessage(body: String, status: Int): String =
        Regex("\"error\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1) ?: "Request failed ($status)"
}
