package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolStatus
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class NetworkToolTest {
    private fun tool(limits: NetworkTool.Limits = NetworkTool.Limits(), dispatcher: CoroutineDispatcher = Dispatchers.Unconfined) = NetworkTool(mocking = null, limits, dispatcher)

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
        val tool = tool()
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
    fun masks_the_names_of_an_app_wherever_they_are() {
        val tool = tool()
        tool.record(
            "POST",
            "https://a.b/c?clientId=hunter2",
            listOf("x-client-ID" to "hunter2", "Authorization" to "hunter2", "Accept" to "text/html"),
            """{"client_id":"hunter2"}""".encodeToByteArray(),
            redaction = Redaction.Default.withNames("Client-Id", "X-Client-Id"),
        ).run {
            responded(200, listOf("X-CLIENT-ID" to "hunter2"))
            received("client-id=hunter2".encodeToByteArray())
            finished()
        }
        val call = tool.calls.value.single()
        assertTrue("hunter2" !in call.toString(), call.toString())
        assertEquals(listOf("x-client-ID" to "•••", "Authorization" to "•••", "Accept" to "text/html"), call.requestHeaders)
        assertEquals(listOf("X-CLIENT-ID" to "•••"), call.responseHeaders)
    }

    @Test
    fun masks_the_headers_before_it_hands_them_on() {
        // Runs nothing until it is asked to.
        val later = mutableListOf<Runnable>()
        val tool = tool(
            dispatcher = object : CoroutineDispatcher() {
                override fun dispatch(context: CoroutineContext, block: Runnable) {
                    later += block
                }
            },
        )
        val sent = mutableListOf("Cookie" to "a")
        val received = mutableListOf("Set-Cookie" to "b")
        tool.record("GET", "https://a.b", sent, ByteArray(0)).responded(200, received)
        sent.clear()
        received.clear()
        while (later.isNotEmpty()) later.removeAt(0).run()
        val call = tool.calls.value.single()
        assertEquals(listOf("Cookie" to "•••"), call.requestHeaders, "read before the app goes on")
        assertEquals(listOf("Set-Cookie" to "•••"), call.responseHeaders, "read before the app goes on")
    }

    @Test
    fun masks_a_header_that_an_error_quotes() {
        fun reason(message: String, vararg headers: Pair<String, String>) = tool().run {
            start().failed(IllegalStateException(message), headers.toList())
            (calls.value.single().outcome as Outcome.Failed).reason
        }
        assertEquals("IllegalStateException: Bad ••• in •••", reason("Bad Bearer hunter2 in hunter2", "Authorization" to "Bearer hunter2"))
        assertEquals("IllegalStateException: Bad text/html", reason("Bad text/html", "Accept" to "text/html", "Cookie" to ""))
    }

    @Test
    fun hides_what_it_cannot_mask() {
        val html = "<b>token</b>".encodeToByteArray()
        assertEquals(NetworkBody(null, 12, "text/html can't be masked, so it isn't shown"), tool().respond("text/html; charset=utf-8", html))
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
            val tool = tool(limits)
            // A JSON text of exactly this many characters, or none.
            sizes.forEach { tool.respond("application/json", (if (it < 2) "" else "[" + "1".repeat(it - 2) + "]").encodeToByteArray()) }
            val calls = tool.calls.value
            assertTrue(calls.size <= limits.calls)
            assertTrue(calls.sumOf { it.responseBody?.text?.length ?: 0 } <= limits.total)
            assertEquals(calls.map { it.id }.sortedDescending(), calls.map { it.id })
            if (sizes.isNotEmpty()) assertEquals(sizes.last().takeIf { it >= 2 }?.toLong() ?: 0, calls.first().responseBody?.size)
        }
    }

    @Test
    fun a_call_without_a_response_has_no_response_body() {
        assertNull(tool().also { it.start().failed(IllegalStateException()) }.calls.value.single().responseBody)
    }

    @Test
    fun a_pause_skips_new_calls_but_finishes_the_ones_under_way() {
        val tool = tool()
        val first = tool.record("GET", "https://a.b/first", emptyList(), ByteArray(0))
        tool.isPaused = true
        tool.record("GET", "https://a.b/skipped", emptyList(), ByteArray(0)).finished()
        first.responded(200, emptyList())
        first.finished()
        assertEquals(ToolStatus("Paused. 1 call", Tone.Warning), tool.status.value)
        tool.isPaused = false
        tool.record("GET", "https://a.b/second", emptyList(), ByteArray(0)).failed(IllegalStateException("x"))
        assertEquals(listOf("https://a.b/second" to Outcome.Failed("IllegalStateException: x"), "https://a.b/first" to Outcome.Done), tool.calls.value.map { it.url to it.outcome })
        assertEquals(ToolStatus("2 calls, 1 with problems", Tone.Bad, problems = 1), tool.status.value)
    }

    @Test
    fun calls_in_the_same_moment_have_an_order() {
        val moment = Instant.fromEpochSeconds(1_000_000)
        val second = moment.after(moment)
        val third = moment.after(second)
        assertTrue(moment < second && second < third)
        assertEquals(moment, moment.after(null))
        assertEquals(moment, moment.after(moment - 1.seconds))
        assertEquals(moment, moment.after(moment + 1.hours), "the clock was set back")
    }
}
