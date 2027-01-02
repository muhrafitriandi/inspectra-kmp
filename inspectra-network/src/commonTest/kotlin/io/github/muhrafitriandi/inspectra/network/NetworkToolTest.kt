package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Redaction
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NetworkToolTest {
    private fun tool(showOtherText: Boolean = false, limits: NetworkTool.Limits = NetworkTool.Limits()) =
        NetworkTool(Redaction.Default, showOtherText, mocking = null, limits, Dispatchers.Unconfined)

    private fun NetworkTool.start(
        url: String = "https://a.b/c",
        type: String? = null,
        body: ByteArray? = ByteArray(0),
    ) = record("POST", url, listOfNotNull(type?.let { "Content-Type" to it }), body)

    private fun NetworkTool.respond(
        type: String?,
        body: ByteArray,
        encoding: String? = null,
    ): NetworkBody {
        start().run {
            responded(200, listOfNotNull(type?.let { "content-type" to it }, encoding?.let { "content-encoding" to it }))
            received(body)
            finished()
        }
        return assertNotNull(calls.value.first().responseBody)
    }

    @Test
    fun follows_a_call_from_start_to_end() {
        val tool = tool()
        val recording = tool.start(type = "application/json", body = """{"a":1}""".encodeToByteArray())
        assertEquals(Outcome.InProgress, tool.calls.value.single().outcome)
        assertEquals(NetworkBody("""{"a":1}""", 7, null), tool.calls.value.single().requestBody)

        recording.responded(201, listOf("Content-Type" to "application/json"))
        assertEquals(201, tool.calls.value.single().status)
        assertEquals(Outcome.InProgress, tool.calls.value.single().outcome)

        recording.received("""{"b":xx""".encodeToByteArray(), count = 5)
        recording.received("2}".encodeToByteArray())
        recording.finished()
        val call = tool.calls.value.single()
        assertEquals(NetworkBody("""{"b":2}""", 7, null), call.responseBody)
        assertEquals(Outcome.Done, call.outcome)
        assertNotNull(call.duration)
    }

    @Test
    fun keeps_no_secret_anywhere() {
        val tool = tool(showOtherText = true)
        val secret = "hunter2"
        tool.record(
            "POST",
            "https://ana:$secret@a.b/c?token=$secret&page=1#access_token=$secret",
            listOf("Authorization" to "Bearer $secret", "Referer" to "/x?token=$secret", "Content-Type" to "application/x-www-form-urlencoded"),
            "user=ana&password=$secret".encodeToByteArray(),
        ).run {
            responded(
                302,
                listOf(
                    "Set-Cookie" to secret,
                    "Location" to "/cb?token=$secret",
                    "Link" to "<https://a.b/?token=$secret>; rel=next",
                    "Content-Type" to "application/json; charset=utf-8",
                ),
            )
            received("""{"id":1,"token":"$secret","photo":"https://a.b/?sig=$secret"}""".encodeToByteArray())
            finished()
        }
        tool.start().failed(IllegalStateException("Timeout [url=https://a.b/?token=$secret, 100 ms]"))
        tool.respond("text/html", "<a href=\"https://a.b/?token=$secret\">".encodeToByteArray())

        assertTrue(secret !in tool.calls.value.toString(), tool.calls.value.toString())
        val call = tool.calls.value.last()
        assertEquals("https://•••@a.b/c?token=•••&page=1#access_token=•••", call.url)
        assertEquals("user=ana&password=•••", call.requestBody.text)
        assertEquals("/cb?token=•••", call.responseHeaders.first { it.first == "Location" }.second)
    }

    @Test
    fun hides_what_it_cannot_mask() {
        val html = "<b>token</b>".encodeToByteArray()
        assertEquals(NetworkBody(null, 12, "text/html can't be masked, so it isn't shown"), tool().respond("text/html; charset=utf-8", html))
        assertEquals("<b>token</b>", tool(showOtherText = true).respond("text/html", html).text)
        assertEquals("Not valid JSON, so it can't be masked", tool().respond("application/json", "{\"token\":".encodeToByteArray()).note)
        assertEquals("image/png isn't text", tool().respond("image/png", byteArrayOf(-119, 80, -1)).note)
        assertEquals("Compressed with br", tool().respond("application/json", byteArrayOf(-119, 80, -1), encoding = "br").note)
        assertEquals("Sent as a stream, so it can't be shown", tool().also { it.start(body = null) }.calls.value.single().requestBody.note)
    }

    @Test
    fun finds_json_under_any_type() {
        listOf(null, "text/plain", "application/problem+json", "text/html").forEach {
            assertEquals("""{"pin":"•••"}""", tool().respond(it, """{"pin":1}""".encodeToByteArray()).text, it)
        }
    }

    @Test
    fun an_engine_that_already_decompressed_leaves_the_header_behind() {
        assertEquals("""{"a":1}""", tool().respond("application/json", """{"a":1}""".encodeToByteArray(), encoding = "gzip").text)
    }

    @Test
    fun an_empty_body_needs_no_note() {
        assertEquals(NetworkBody(null, 0, null), tool().respond(null, ByteArray(0)))
    }

    @Test
    fun counts_a_large_body_without_keeping_it() {
        val tool = tool(limits = NetworkTool.Limits(body = 10))
        assertEquals(NetworkBody(null, 11, "Too large to keep"), tool.respond("application/json", "[1,2,3,4,5]".encodeToByteArray()))
        assertEquals("[1,2,3,44]", tool.respond("application/json", "[1,2,3,44]".encodeToByteArray()).text)
        tool.start(type = "application/json", body = "[1,2,3,4,5]".encodeToByteArray())
        assertEquals("Too large to keep", tool.calls.value.first().requestBody.note)
    }

    @Test
    fun tells_a_failure_from_a_call_the_app_stopped() {
        val tool = tool()
        val timeout = IllegalStateException("too slow")
        tool.start().failed(timeout)
        tool.start().failed(CancellationException("cancelled", timeout))
        tool.start().failed(CancellationException("bye"))
        assertEquals(
            listOf(Outcome.Stopped, Outcome.Failed("IllegalStateException: too slow"), Outcome.Failed("IllegalStateException: too slow")),
            tool.calls.value.map { it.outcome },
        )
    }

    @Test
    fun only_the_first_end_counts() {
        val tool = tool()
        tool.start().run {
            responded(200, emptyList())
            finished()
            failed(IllegalStateException("late"))
        }
        assertEquals(Outcome.Done, tool.calls.value.single().outcome)
    }

    @Test
    fun a_part_of_a_body_is_not_shown_as_the_whole() {
        val tool = tool()
        tool.start().run {
            responded(200, listOf("Content-Type" to "application/x-www-form-urlencoded"))
            received("a=1".encodeToByteArray())
            failed(CancellationException("bye"))
        }
        assertEquals(NetworkBody(null, 3, "Only a part arrived"), tool.calls.value.single().responseBody)
    }

    @Test
    fun forgets_everything_when_cleared_including_calls_that_are_under_way() {
        val tool = tool()
        val running = tool.start()
        tool.clear()
        running.responded(200, emptyList())
        running.finished()
        assertEquals(emptyList(), tool.calls.value)
    }

    @Test
    fun stays_within_its_limits() = runTest {
        checkAll(50, Arb.list(Arb.int(0..40), 0..30)) { sizes ->
            val limits = NetworkTool.Limits(calls = 8, body = 30, total = 60)
            val tool = tool(showOtherText = true, limits = limits)
            sizes.forEach { tool.respond("text/plain", "x".repeat(it).encodeToByteArray()) }
            val calls = tool.calls.value
            assertTrue(calls.size <= limits.calls)
            assertTrue(calls.sumOf { it.responseBody?.text?.length ?: 0 } <= limits.total)
            assertEquals(calls.map { it.id }.sortedDescending(), calls.map { it.id })
            if (sizes.isNotEmpty()) assertEquals(sizes.last().toLong(), calls.first().responseBody?.size)
        }
    }

    @Test
    fun a_call_without_a_response_has_no_response_body() {
        assertNull(tool().also { it.start().failed(IllegalStateException()) }.calls.value.single().responseBody)
    }
}
