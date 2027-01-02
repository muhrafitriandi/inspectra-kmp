package io.github.muhrafitriandi.inspectra.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class CallTextTest {
    private fun call(
        method: String = "GET",
        url: String = "https://a.b/users?page=1",
        headers: List<Pair<String, String>> = emptyList(),
        body: NetworkBody = NetworkBody(null, 0, null),
        status: Int? = 200,
        outcome: Outcome = Outcome.Done,
    ) = NetworkCall(1, method, url, Instant.DISTANT_PAST, headers, body, status, outcome = outcome)

    @Test
    fun a_simple_call_as_curl() {
        assertEquals("curl 'https://a.b/users?page=1'", call().toCurl())
    }

    @Test
    fun a_call_with_everything_as_curl() {
        val headers = listOf("Authorization" to "•••", "X-Name" to "it's", "Content-Length" to "9", "Host" to "a.b")
        assertEquals(
            """
            curl -X PUT 'https://a.b/users?page=1' \
              -H 'Authorization: •••' \
              -H 'X-Name: it'\''s' \
              --data-raw '{"a":"'\''; rm -rf /"}'
            """.trimIndent(),
            call("PUT", headers = headers, body = NetworkBody("""{"a":"'; rm -rf /"}""", 9, null)).toCurl(),
        )
    }

    @Test
    fun curl_takes_brackets_literally_and_only_asks_for_headers_on_head() {
        assertEquals("curl --globoff --head 'https://a.b/?id[]={1}'", call("HEAD", "https://a.b/?id[]={1}").toCurl())
    }

    @Test
    fun curl_says_when_the_body_is_missing() {
        assertEquals(
            "# The body is missing: Too large to keep\ncurl -X POST 'https://a.b/users?page=1'",
            call("POST", body = NetworkBody(null, 9, "Too large to keep")).toCurl(),
        )
    }

    @Test
    fun search_needs_every_word_somewhere() {
        listOf("", "  ", "USERS", "get users", "200 page").forEach { assertTrue(call().matches(it), it) }
        listOf("post", "users 404").forEach { assertFalse(call().matches(it), it) }
        assertTrue(call(status = null, outcome = Outcome.Failed("SocketTimeoutException: slow")).matches("timeout"))
    }

    @Test
    fun sizes_and_durations_are_short() {
        assertEquals(listOf("0 B", "1023 B", "1.0 KB", "1.5 KB", "1.0 MB"), listOf(0L, 1023, 1024, 1536, 1024 * 1024).map(::sizeText))
        assertEquals(listOf("0 ms", "999 ms", "1.5 s", "75.0 s"), listOf(0.milliseconds, 999.milliseconds, 1549.milliseconds, 75.seconds).map(::durationText))
    }

    @Test
    fun json_is_spread_out_and_long_lines_are_cut() {
        assertEquals(
            """
            {
              "a": [
                1.50,
                12345678901234567890.123
              ],
              "b\"": {},
              "c": []
            }
            """.trimIndent().lines(),
            readableLines("""{"a":[1.50,12345678901234567890.123],"b\"":{},"c":[]}"""),
        )
        assertEquals(listOf("a=1"), readableLines("a=1"))
        val long = "x".repeat(4_500)
        assertEquals(listOf(2_000, 2_000, 500), readableLines(long).map { it.length })
        assertEquals(long, readableLines(long).joinToString(""))
    }
}
