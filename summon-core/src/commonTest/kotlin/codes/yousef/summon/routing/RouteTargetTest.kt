package codes.yousef.summon.routing

import codes.yousef.summon.effects.monotonicTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RouteTargetTest {
    @Test
    fun parsesPathAndDecodedQuery() {
        val target = RouteTarget.parse("/handoff?device=laptop&tag=a&tag=b%20c&q=one+two")!!
        assertEquals("/handoff", target.path.encodedPath)
        assertEquals("laptop", target.query["device"])
        assertEquals(listOf("a", "b c"), target.query.all("tag"))
        assertEquals("one two", target.query["q"])
        assertEquals("/handoff?device=laptop&tag=a&tag=b%20c&q=one%20two", target.encoded)
    }

    @Test
    fun pathWithoutQueryHasEmptyParameters() {
        val target = RouteTarget.parse("/app/invoices")!!
        assertTrue(target.query.isEmpty())
        assertEquals("/app/invoices", target.encoded)
    }

    @Test
    fun rejectsUnsafeTargets() {
        assertNull(RouteTarget.parse("/a#frag"))
        assertNull(RouteTarget.parse("//evil.example/a?x=1"))
        assertNull(RouteTarget.parse("https://evil.example/?x=1"))
        assertNull(RouteTarget.parse("/a?x=%E0%A4"), "invalid UTF-8 must be rejected")
        assertNull(RouteTarget.parse("/a?x=%0A"), "decoded control characters must be rejected")
        assertNull(RouteTarget.parse("/a?x=%G1"))
    }

    @Test
    fun enforcesQueryLimits() {
        assertNull(QueryParameters.parse("x=" + "a".repeat(QueryParameters.MAX_QUERY_BYTES)))
        assertNull(QueryParameters.parse((0..QueryParameters.MAX_PARAMETERS).joinToString("&") { "p$it=1" }))
        assertEquals(QueryParameters.MAX_PARAMETERS, QueryParameters.parse((1..QueryParameters.MAX_PARAMETERS).joinToString("&") { "p$it=1" })!!.names.size)
    }

    @Test
    fun buildsAndEncodesParameters() {
        val query = QueryParameters.of("next" to "/app/dashboard", "name" to "Dana Whitaker")
        assertEquals("next=%2Fapp%2Fdashboard&name=Dana%20Whitaker", query.encode())
        assertEquals(query, QueryParameters.parse(query.encode()))
        assertFailsWith<IllegalArgumentException> { QueryParameters.of("" to "x") }
    }

    @Test
    fun monotonicTimeNeverGoesBackwards() {
        val first = monotonicTimeMillis()
        var last = first
        repeat(1000) { val now = monotonicTimeMillis(); assertTrue(now >= last); last = now }
    }

    @Test
    fun coversQueryEdgeCases() {
        assertEquals(QueryParameters.Empty, QueryParameters.parse("?"))
        assertEquals(QueryParameters.Empty, QueryParameters.parse(""))
        val query = QueryParameters.parse("?flag&=ignored&empty=&x=%C3%A9")!!
        assertEquals("", query["flag"])
        assertEquals("", query["empty"])
        assertEquals("é", query["x"])
        assertEquals(setOf("flag", "empty", "x"), query.names)
        assertEquals("fallback", query.getOrDefault("missing", "fallback"))
        assertEquals(listOf("é"), query.asMap()["x"])
        assertTrue(query.all("missing").isEmpty())
        assertEquals("x=%C3%A9", QueryParameters.of("x" to "é").encode())
        assertEquals("QueryParameters(a=1)", QueryParameters.of("a" to "1").toString())
        assertEquals(QueryParameters.of("a" to "1").hashCode(), QueryParameters.parse("a=1")!!.hashCode())
        assertNull(QueryParameters.parse("a=1#frag"))
        assertNull(QueryParameters.parse("a=%"))
        assertNull(QueryParameters.parse("%0A=1"), "decoded control characters in names are rejected")
        assertFailsWith<IllegalArgumentException> { QueryParameters.of("a" to "\u0001") }
        assertFailsWith<IllegalArgumentException> { QueryParameters.of(*Array(QueryParameters.MAX_PARAMETERS + 1) { "p$it" to "1" }) }
    }

    @Test
    fun routeTargetsCompareByCanonicalForm() {
        val fromLocation = RouteTarget.fromLocation("/search", "?q=a+b")!!
        assertEquals(RouteTarget.parse("/search?q=a%20b"), fromLocation)
        assertEquals(fromLocation.hashCode(), RouteTarget.parse("/search?q=a%20b")!!.hashCode())
        assertEquals("/search?q=a%20b", fromLocation.toString())
        assertNull(RouteTarget.parse("/a?x=%ZZ"))
    }

    @Test
    fun navigationTargetsHonourTheQueryOptIn() {
        assertEquals("/a?x=1", requireNavigationTarget("/a?x=1", acceptsQuery = true).encoded)
        assertFailsWith<IllegalArgumentException> { requireNavigationTarget("/a?x=1", acceptsQuery = false) }
        assertFailsWith<IllegalArgumentException> { requireNavigationTarget("https://evil.example/", acceptsQuery = true) }
        assertNull(navigationTargetOrNull("/a?x=1", acceptsQuery = false))
        assertEquals("/a", navigationTargetOrNull("/a", acceptsQuery = false)?.encoded)
        assertEquals("/a", locationTarget("/a", "?x=1", acceptsQuery = false)?.encoded)
        assertEquals("/a?x=1", locationTarget("/a", "?x=1", acceptsQuery = true)?.encoded)
    }
}
