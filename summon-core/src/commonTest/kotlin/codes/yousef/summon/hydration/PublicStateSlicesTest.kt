package codes.yousef.summon.hydration

import codes.yousef.summon.security.PublicHydrationState
import kotlinx.serialization.json.JsonPrimitive
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PublicStateSlicesTest {
    @Test
    fun slicesRoundTripThroughPublicHydrationState() {
        val state = PublicStateSlices.Empty
            .with("b", JsonPrimitive(2))
            .with("a", JsonPrimitive("one"))
            .toPublicHydrationState()
        assertEquals("""{"a":"one","b":2}""", state.json, "slices are emitted in a stable order")
        val parsed = PublicStateSlices.from(state)
        assertEquals(setOf("a", "b"), parsed.names)
        assertEquals(JsonPrimitive(2), parsed["b"])
    }

    @Test
    fun nonObjectPayloadsYieldNoSlices() {
        assertTrue(PublicStateSlices.from(PublicHydrationState("[1,2]")).names.isEmpty())
        assertTrue(PublicStateSlices.from(null).names.isEmpty())
    }

    @Test
    fun sliceNamesAreValidated() {
        assertFailsWith<IllegalArgumentException> { PublicStateSlices.Empty.with("bad name", JsonPrimitive(1)) }
    }

    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun documentPayloadDecodingEnforcesEncodingAndLimits() {
        val encoded = Base64.encode("""{"theme":"dark"}""".encodeToByteArray())
        assertEquals("""{"theme":"dark"}""", decodePublicHydrationState(" $encoded\n")?.json)
        assertNull(decodePublicHydrationState("not base64!"))
        assertNull(decodePublicHydrationState(Base64.encode("é".encodeToByteArray())), "non-ASCII JSON is rejected")
        assertNull(decodePublicHydrationState("A".repeat(MAX_ENCODED_PUBLIC_STATE_CHARS + 4)))
    }
}
