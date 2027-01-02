package io.github.muhrafitriandi.inspectra.okhttp

import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import io.github.muhrafitriandi.inspectra.network.MockingTool
import io.github.muhrafitriandi.inspectra.network.NetworkCall
import io.github.muhrafitriandi.inspectra.network.NetworkTool
import io.github.muhrafitriandi.inspectra.network.Outcome
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import okio.Buffer
import okio.BufferedSink
import okio.GzipSink
import okio.buffer
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InspectTest {
    private val mocking = MockingTool()
    private val network = NetworkTool(mocking)
    private val server = MockWebServer()
    private val client = OkHttpClient.Builder().inspect(network, Redaction.Default.withNames("X-Client-Id")).readTimeout(2, TimeUnit.SECONDS).build()
    private val json = "application/json".toMediaType()

    @AfterTest
    fun stop() = server.shutdown()

    private fun url(path: String) = server.url(path).toString()

    private fun call(path: String, request: Request.Builder.() -> Unit = {}): Call = client.newCall(Request.Builder().url(url(path)).apply(request).build())

    private fun answer(body: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(body)

    /** Oldest first. */
    private fun ended(count: Int): List<NetworkCall> = runBlocking {
        withTimeout(3_000) { network.calls.first { calls -> calls.size == count && calls.none { it.outcome == Outcome.InProgress } } }.reversed()
    }

    private fun startMocking(mocks: String) = mocking.start(
        object : ToolStorage {
            override fun names() = emptyList<String>()

            override fun read(name: String) = mocks

            override fun write(name: String, text: String) = Unit

            override fun delete(name: String) = Unit
        },
    )

    /** As it would have been saved in an earlier run of the app. */
    private fun startPlayingBack(calls: String) {
        startMocking("[]")
        val files = mapOf("play-back" to "1", "collection-1" to """{"format":"inspectra-collection","version":1,"name":"Sprint","calls":[$calls]}""")
        network.start(
            object : ToolStorage {
                override fun names() = files.keys.toList()

                override fun read(name: String) = files[name]

                override fun write(name: String, text: String) = Unit

                override fun delete(name: String) = Unit
            },
        )
    }

    @Test
    fun masks_the_usual_headers_and_those_of_the_app_both_ways() {
        server.enqueue(answer("{}").setHeader("x-client-id", "hunter2").setHeader("Set-Cookie", "a=hunter2"))
        val request: Request.Builder.() -> Unit = { header("X-CLIENT-ID", "hunter2").header("Authorization", "Bearer hunter2") }
        assertEquals("hunter2", call("/id", request).execute().use { it.header("X-Client-Id").also { _ -> it.body!!.string() } }, "the app gets the real one")
        assertEquals("hunter2", server.takeRequest().getHeader("X-Client-Id"), "the server too")
        val call = ended(1).single()
        assertTrue("hunter2" !in call.toString(), call.toString())
        assertEquals(listOf("•••", "•••"), call.requestHeaders.filter { it.first.lowercase() in setOf("x-client-id", "authorization") }.map { it.second })
        assertEquals(listOf("•••", "•••"), call.responseHeaders.filter { it.first.lowercase() in setOf("x-client-id", "set-cookie") }.map { it.second })
    }

    @Test
    fun a_second_time_changes_nothing() {
        server.enqueue(answer("{}"))
        val copy = client.newBuilder().inspect(network, Redaction.Default).build()
        copy.newCall(Request.Builder().url(url("/id")).header("X-Client-Id", "hunter2").build()).execute().use { it.body!!.string() }
        assertTrue("hunter2" !in ended(1).single().toString())
    }

    @Test
    fun does_nothing_where_inspectra_cannot_run() {
        assertEquals(emptyList(), OkHttpClient.Builder().inspect(redact = setOf("X-Client-Id")).build().interceptors)
    }

    @Test
    fun records_a_call_and_leaves_its_answer_alone() {
        server.enqueue(answer("""{"a":1,"token":"t"}"""))
        val text = call("/json?token=abc") { post("""{"pin":1}""".toRequestBody(json)) }.execute().use { it.body!!.string() }
        assertEquals("""{"a":1,"token":"t"}""", text)
        assertEquals("""{"pin":1}""", server.takeRequest().body.readUtf8())
        val call = ended(1).single()
        assertEquals(url("/json?token=") + "•••", call.url)
        assertEquals("POST", call.method)
        assertEquals("""{"pin":"•••"}""", call.requestBody.text)
        assertEquals("application/json", call.requestHeaders.toMap()["Content-Type"]?.substringBefore(';'))
        assertEquals(200, call.status)
        assertEquals("""{"a":1,"token":"•••"}""", call.responseBody?.text)
        assertEquals(Outcome.Done, call.outcome)
    }

    @Test
    fun shows_what_was_compressed() {
        val zipped = Buffer().also { target -> GzipSink(target).buffer().use { it.writeUtf8("""{"zipped":true}""") } }
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setHeader("Content-Encoding", "gzip").setBody(zipped))
        assertEquals("""{"zipped":true}""", call("/").execute().use { it.body!!.string() })
        assertEquals("""{"zipped":true}""", ended(1).single().responseBody?.text)
    }

    @Test
    fun leaves_an_upload_that_can_be_read_only_once_to_the_server() {
        server.enqueue(answer("{}"))
        val upload = object : RequestBody() {
            var reads = 0

            override fun contentType() = json

            override fun isOneShot() = true

            override fun writeTo(sink: BufferedSink) {
                reads++
                sink.writeUtf8("abc")
            }
        }
        call("/") { post(upload) }.execute().close()
        assertEquals(1, upload.reads)
        assertEquals("abc", server.takeRequest().body.readUtf8())
        assertNull(ended(1).single().requestBody.text)
    }

    @Test
    fun an_upload_in_parts_arrives_whole() {
        server.enqueue(answer("{}"))
        val big = "x".repeat(600_000)
        call("/") { post(MultipartBody.Builder().addFormDataPart("file", "a.txt", big.toRequestBody()).build()) }.execute().use { it.body!!.string() }
        assertTrue(big in server.takeRequest().body.readUtf8())
        assertTrue(ended(1).single().requestBody.size!! > 600_000)
    }

    @Test
    fun a_connection_that_breaks_halfway_fails_in_the_app_too() {
        server.enqueue(answer("x".repeat(100_000)).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        assertFailsWith<IOException> { call("/").execute().use { it.body!!.string() } }
        val call = ended(1).single()
        assertIs<Outcome.Failed>(call.outcome)
        assertNull(call.responseBody?.text)
    }

    @Test
    fun a_server_that_is_not_there() {
        assertFailsWith<IOException> { client.newCall(Request.Builder().url("http://127.0.0.1:1/").build()).execute() }
        assertIs<Outcome.Failed>(ended(1).single().outcome)
    }

    @Test
    fun a_body_the_app_does_not_read() {
        server.enqueue(answer("x".repeat(500_000)))
        server.enqueue(MockResponse().setHeader("Content-Length", "9"))
        server.enqueue(MockResponse().setResponseCode(204))
        call("/").execute().close()
        call("/") { head() }.execute().close()
        call("/").execute().close()
        assertEquals(listOf(Outcome.Stopped, Outcome.Done, Outcome.Done), ended(3).map { it.outcome })
    }

    @Test
    fun a_parser_that_stops_right_at_the_end_has_read_it_all() {
        server.enqueue(answer("""{"a":1}"""))
        call("/").execute().use { it.body!!.source().readUtf8(7) }
        val call = ended(1).single()
        assertEquals(Outcome.Done, call.outcome)
        assertEquals("""{"a":1}""", call.responseBody?.text)
    }

    @Test
    fun a_call_the_app_cancels() {
        server.enqueue(answer("{}").setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val call = call("/")
        thread {
            server.takeRequest()
            call.cancel()
        }
        assertFailsWith<IOException> { call.execute() }
        assertEquals(Outcome.Stopped, ended(1).single().outcome)
    }

    @Test
    fun live_connections_still_work_and_are_never_mocked() {
        startMocking("""[{"id":1,"url":"*/chat"}]""")
        server.enqueue(
            MockResponse().withWebSocketUpgrade(
                object : WebSocketListener() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        webSocket.send(text.uppercase())
                        webSocket.close(1000, null)
                    }
                },
            ),
        )
        val message = CompletableFuture<String>()
        client.newWebSocket(
            Request.Builder().url(url("/chat")).build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    webSocket.send("hi")
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    message.complete(text)
                }

                override fun onFailure(
                    webSocket: WebSocket,
                    t: Throwable,
                    response: Response?,
                ) {
                    message.completeExceptionally(t)
                }
            },
        )
        assertEquals("HI", message.get(5, TimeUnit.SECONDS))
        assertEquals(101, ended(1).single().status)

        server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody("data: hello\n\n"))
        val event = CompletableFuture<String>()
        EventSources.createFactory(client).newEventSource(
            Request.Builder().url(url("/events")).build(),
            object : EventSourceListener() {
                override fun onEvent(
                    eventSource: EventSource,
                    id: String?,
                    type: String?,
                    data: String,
                ) {
                    event.complete(data)
                }
            },
        )
        assertEquals("hello", event.get(5, TimeUnit.SECONDS))
    }

    @Test
    fun a_mock_answers_instead_of_the_server() {
        startMocking("""[{"id":1,"url":"*/json","answer":{"status":418,"headers":[{"first":"Content-Type","second":"application/json"}],"body":"{\"mock\":1}"}}]""")
        call("/json").execute().use {
            assertEquals(418, it.code)
            assertEquals(json, it.body!!.contentType()?.let { type -> "${type.type}/${type.subtype}".toMediaType() })
            assertEquals("""{"mock":1}""", it.body!!.string())
        }
        assertEquals(0, server.requestCount)
        val call = ended(1).single()
        assertTrue(call.isMocked)
        assertEquals("""{"mock":1}""", call.responseBody?.text)
        assertNotNull(call.duration)
    }

    @Test
    fun a_collection_answers_instead_of_the_server() {
        startPlayingBack("""{"method":"GET","host":"https://live.example","path":"/json","response":{"status":418,"headers":["X-A: 1"],"body":{"price":1.50}}}""")
        call("/json").execute().use {
            assertEquals(418 to "1", it.code to it.header("X-A"))
            assertEquals("""{"price":1.50}""", it.body!!.string())
        }
        assertEquals(0, server.requestCount)
        assertEquals("Sprint", ended(1).single().playedFrom)
    }

    /** Some backends answer with their own. The mock editor allows them, so they must reach the app. */
    @Test
    fun a_mock_can_answer_with_any_status() {
        val statuses = listOf(200, 204, 299, 418, 599, 600, 999)
        startMocking(statuses.joinToString(prefix = "[", postfix = "]") { """{"id":$it,"url":"*/$it","answer":{"status":$it}}""" })
        statuses.forEach { status -> call("/$status").execute().use { assertEquals(status, it.code) } }
        assertEquals(statuses, ended(statuses.size).map { it.status })
    }

    @Test
    fun a_mock_fails_as_the_network_does() {
        startMocking("""[{"id":1,"url":"*/json","answer":{"failure":"NoConnection"}},{"id":2,"url":"*/big","answer":{"failure":"Timeout"}}]""")
        assertFailsWith<IOException> { call("/json").execute() }
        assertFailsWith<InterruptedIOException> { call("/big").execute() }
        ended(2).forEach { assertIs<Outcome.Failed>(it.outcome) }
    }

    @Test
    fun a_late_mock_can_time_out_and_be_cancelled() {
        startMocking("""[{"id":1,"url":"*/json","answer":{"delayMillis":60000}}]""")
        val hasty = client.newBuilder().callTimeout(200, TimeUnit.MILLISECONDS).build()
        assertFailsWith<InterruptedIOException> { hasty.newCall(Request.Builder().url(url("/json")).build()).execute() }
        val call = call("/json")
        thread {
            runBlocking { withTimeout(3_000) { network.calls.first { it.size == 2 } } }
            call.cancel()
        }
        assertFailsWith<IOException> { call.execute() }
        val (late, cancelled) = ended(2)
        assertIs<Outcome.Failed>(late.outcome)
        assertEquals(Outcome.Stopped, cancelled.outcome)
    }
}
