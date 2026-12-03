package codes.yousef.summon.hydration

import codes.yousef.summon.security.PublicHydrationState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Namespaced slices of the audited public hydration state.
 *
 * Several features (query cache, state snapshots, adaptive layouts) need to ship state from the
 * server to the client. They all share the single `summon-state` document payload, so each one
 * owns a named slice inside one JSON object instead of competing for the whole payload.
 *
 * Size and character limits are enforced by [PublicHydrationState] itself.
 */
class PublicStateSlices private constructor(private val slices: Map<String, JsonElement>) {

    /** Names of the slices present. */
    val names: Set<String> get() = slices.keys

    /** Returns the slice stored under [name], or null if absent. */
    operator fun get(name: String): JsonElement? = slices[name]

    /** Returns a copy with [name] set to [value]. */
    fun with(name: String, value: JsonElement): PublicStateSlices {
        requireValidName(name)
        return PublicStateSlices(slices + (name to value))
    }

    /** Encodes all slices as one public hydration payload. */
    fun toPublicHydrationState(): PublicHydrationState =
        PublicHydrationState(Json.encodeToString(JsonObject.serializer(), JsonObject(slices.entries.sortedBy { it.key }.associate { it.key to it.value })))

    /** Factories for [PublicStateSlices]. */
    companion object {
        /** An empty slice set. */
        val Empty: PublicStateSlices = PublicStateSlices(emptyMap())

        /**
         * Parses a public hydration payload. A payload that is not a JSON object yields [Empty],
         * because pre-existing applications may embed arbitrary public JSON.
         */
        fun from(state: PublicHydrationState?): PublicStateSlices {
            if (state == null) return Empty
            val root = runCatching { Json.parseToJsonElement(state.json) }.getOrNull() as? JsonObject ?: return Empty
            return PublicStateSlices(root.toMap())
        }

        /** Reads the slices hydrated into the current document, if any. */
        fun fromDocument(): PublicStateSlices = from(readHydratedPublicState())

        private fun requireValidName(name: String) {
            require(name.isNotEmpty() && name.length <= 64 && name.all { it.isLetterOrDigit() || it in "._-" }) {
                "Invalid public state slice name"
            }
        }
    }
}

/**
 * Reads the public hydration state that the server embedded in the current document.
 *
 * Accepts both server encodings: the base64 `summon-state` element written by
 * `renderComposableRootWithHydration`/`renderPrivateShell`, and the script-safe JSON
 * `summon-public-state` element written by the SSR renderers. Returns null on the server, when
 * no state was embedded, or when the payload is malformed.
 */
fun readHydratedPublicState(): PublicHydrationState? =
    readPublicStateElement(ENCODED_PUBLIC_STATE_ELEMENT_ID)?.let(::decodePublicHydrationState)
        ?: readPublicStateElement(JSON_PUBLIC_STATE_ELEMENT_ID)?.let { text ->
            runCatching { PublicHydrationState(text.trim()) }.getOrNull()
        }

/**
 * Decodes the base64 `summon-state` element text into a validated [PublicHydrationState].
 * Returns null when the encoding or payload limits are violated.
 */
@OptIn(ExperimentalEncodingApi::class)
internal fun decodePublicHydrationState(encoded: String): PublicHydrationState? {
    val trimmed = encoded.trim()
    if (trimmed.isEmpty() || trimmed.length > MAX_ENCODED_PUBLIC_STATE_CHARS) return null
    return runCatching { PublicHydrationState(Base64.decode(trimmed).decodeToString()) }.getOrNull()
}

/** Element holding base64-encoded public state. */
internal const val ENCODED_PUBLIC_STATE_ELEMENT_ID = "summon-state"

/** Element holding script-safe JSON public state. */
internal const val JSON_PUBLIC_STATE_ELEMENT_ID = "summon-public-state"

/** Base64 expansion of the 64 KiB public state limit, with padding headroom. */
internal const val MAX_ENCODED_PUBLIC_STATE_CHARS = 87_384

/** Text content of the element with [id] on web platforms; null elsewhere. */
internal expect fun readPublicStateElement(id: String): String?
