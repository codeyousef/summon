package codes.yousef.summon.query

import codes.yousef.summon.hydration.PublicStateSlices
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Name of the public-state slice that carries server-fetched query data. */
const val QUERY_STATE_SLICE: String = "queries"

/**
 * Serializes every successful query that was registered with a serializer, so the client can
 * render the same data on first paint without refetching.
 */
fun QueryClient.dehydrate(): JsonObject = buildJsonObject {
    serializableEntries().forEach { (query, serializer) ->
        val state = query.state.value
        val updatedAt = state.updatedAtMillis
        if (state.isSuccess && updatedAt != null) {
            @Suppress("UNCHECKED_CAST")
            val data = Json.encodeToJsonElement(serializer as KSerializer<Any?>, state.data)
            put(query.key.encode(), buildJsonObject {
                put("data", data)
                put("updatedAt", updatedAt)
            })
        }
    }
}

/**
 * Seeds the cache with [payload] from [dehydrate]. Each entry is adopted by the first query for
 * that key that supplies a serializer; malformed entries are ignored.
 */
fun QueryClient.hydrate(payload: JsonElement?) {
    val entries = payload as? JsonObject ?: return
    entries.forEach { (encodedKey, value) ->
        val key = QueryKey.decode(encodedKey) ?: return@forEach
        val entry = runCatching { value.jsonObject }.getOrNull() ?: return@forEach
        val data = entry["data"] ?: return@forEach
        val updatedAt = entry["updatedAt"]?.jsonPrimitive?.longOrNull ?: return@forEach
        seed(key, HydratedQuery(data, updatedAt))
    }
}

/** Adds this client's dehydrated cache to the public hydration slices. */
fun PublicStateSlices.withQueries(client: QueryClient): PublicStateSlices =
    with(QUERY_STATE_SLICE, client.dehydrate())

/** Seeds [client] from the query slice, if present. */
fun PublicStateSlices.hydrateQueries(client: QueryClient) {
    client.hydrate(get(QUERY_STATE_SLICE))
}
