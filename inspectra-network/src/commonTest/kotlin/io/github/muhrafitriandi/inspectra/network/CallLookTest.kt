package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Tone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CallLookTest {
    private fun parts(url: String) = Address(url).run { Triple(host, path, query) }

    @Test
    fun splits_an_address() {
        assertEquals(Triple("a.b:8080", "/v1/users", "a=1&b=x?y"), parts("https://a.b:8080/v1/users?a=1&b=x?y#top"))
        assertEquals(Triple("a.b", "/", ""), parts("https://a.b"))
        assertEquals(Triple("a.b", "/", "q=1"), parts("https://a.b?q=1"))
        assertEquals(Triple("a.b", "/x", ""), parts("a.b/x#part?not=query"))
    }

    @Test
    fun reads_a_query_as_the_server_does() {
        assertEquals(
            listOf("q" to "a b c", "name" to "José 👋", "odd" to "100%", "empty" to "", "flag" to "", "twice" to "1", "twice" to "2", "eq" to "a=b"),
            queryParameters("q=a+b%20c&name=Jos%C3%A9%20👋&odd=100%&empty=&flag&&twice=1&twice=2&eq=a=b"),
        )
        assertEquals("%zz" to "%4", queryParameters("%zz=%4").single())
    }

    @Test
    fun headers_go_by_name_and_the_same_name_keeps_its_order() {
        assertEquals(
            listOf("accept" to "1", "Set-Cookie" to "b", "set-cookie" to "a", "X" to "2"),
            listOf("X" to "2", "Set-Cookie" to "b", "accept" to "1", "set-cookie" to "a").byName(),
        )
    }

    @Test
    fun a_status_has_a_colour_and_a_name() {
        assertEquals(listOf(Tone.Good, Tone.Info, Tone.Warning, Tone.Bad, Tone.Neutral, Tone.Neutral), listOf(204, 304, 404, 503, 101, 999).map(::toneOf))
        assertEquals("404" to "Not found", call(status = 404).run { code to codeName })
        assertEquals("799" to null, call(status = 799).run { code to codeName })
        val failed = call(status = 200, outcome = Outcome.Failed("reset"))
        assertEquals(Triple("Failed", Tone.Bad, true), Triple(failed.code, failed.tone, failed.isProblem))
        val running = call(status = null, outcome = Outcome.InProgress)
        assertEquals(Triple("Running", Tone.Neutral, false), Triple(running.code, running.tone, running.isProblem))
    }

    @Test
    fun the_reason_is_in_the_servers_words() {
        fun reason(body: String, status: Int = 400) = call(status = status, responseBody = bodyOf(body)).reason()
        assertEquals("No stock", reason("""{"message":"No stock","error":"E1"}"""))
        assertEquals("No stock", reason("""{"error":{"code":7,"message":"No stock"}}"""))
        assertEquals("No stock", reason("""{"errors":[{"detail":"No stock"}]}"""))
        assertEquals("E1", reason("""{"message":"•••","error":"E1"}"""))
        listOf("[1]", "<html>", """{"message":5}""", "{}").forEach { assertNull(reason(it), it) }
        assertNull(reason("""{"message":"Welcome"}""", status = 200))
        assertEquals("reset", call(outcome = Outcome.Failed("reset")).reason())
    }
}
