package io.github.muhrafitriandi.inspectra.ktor

import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import io.github.muhrafitriandi.inspectra.network.MockingTool
import io.github.muhrafitriandi.inspectra.network.NetworkCall
import io.github.muhrafitriandi.inspectra.network.NetworkTool
import io.github.muhrafitriandi.inspectra.network.Outcome
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.sse.SSE
import io.ktor.client.plugins.sse.sse
import io.ktor.client.plugins.timeout
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.parameters
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytesWriter
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.sse.sse
import io.ktor.server.websocket.webSocket
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.readBuffer
import io.ktor.utils.io.writeStringUtf8
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlin.coroutines.ContinuationInterceptor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import io.ktor.server.sse.SSE as ServerSSE
import io.ktor.server.websocket.WebSockets as ServerWebSockets

/** The platform's real engine: OkHttp on the JVM, Darwin (NSURLSession) on iOS. */
expect val realEngine: HttpClientEngineFactory<*>

class InspectTest {
    private val mocking = MockingTool()
    private val redaction = Redaction.Default.withNames("X-Client-Id")
    private val network = NetworkTool(mocking)

    /** More than Ktor buffers by itself. */
    private val big = """{"text":"${"x".repeat(3_000_000)}"}"""

    /** Lets the server go on with one answer. */
    private val goOn = Channel<Unit>(1)

    private fun withServer(config: HttpClientConfig<*>.() -> Unit = {}, block: suspend HttpClient.(url: String) -> Unit) = runTest {
        withContext(Dispatchers.Default) {
            val server = embeddedServer(CIO, port = 0, host = "127.0.0.1") {
                install(ServerSSE)
                install(ServerWebSockets)
                routing {
                    get("/json") { call.respondText("""{"a":1,"token":"t"}""", ContentType.Application.Json) }
                    get("/big") { call.respondText(big, ContentType.Application.Json) }
                    get("/id") {
                        call.response.headers.append("x-client-id", "hunter2")
                        call.response.headers.append("Set-Cookie", "a=hunter2")
                        call.respondText("""{"xClientId":"hunter2"}""", ContentType.Application.Json)
                    }
                    get("/busy") { call.respond(HttpStatusCode.ServiceUnavailable) }
                    get("/private") {
                        val isNew = call.request.headers[HttpHeaders.Authorization] == "Bearer new"
                        if (isNew) call.respondText("in") else call.respond(HttpStatusCode.Unauthorized)
                    }
                    get("/moved") { call.respondRedirect("/json") }
                    get("/slow") { awaitCancellation() }
                    get("/gzip") {
                        call.response.headers.append(HttpHeaders.ContentEncoding, "gzip")
                        call.respond(zipped)
                    }
                    get("/lines") {
                        call.respondBytesWriter(ContentType.Application.Json) {
                            writeStringUtf8("[1,\n")
                            flush()
                            goOn.receive()
                            writeStringUtf8("2]")
                        }
                    }
                    get("/broken") {
                        call.respondBytesWriter(ContentType.Application.Json, contentLength = 1_000) {
                            writeStringUtf8("[1,\n")
                            flush()
                            goOn.receive()
                            error("The server stops halfway")
                        }
                    }
                    post("/echo") { call.respondText(call.receiveText()) }
                    sse("/events") { send("hello") }
                    webSocket("/chat") { send(Frame.Text((incoming.receive() as Frame.Text).readText().uppercase())) }
                }
            }.start(wait = false)
            val client = HttpClient(realEngine, config)
            client.inspect(network, redaction)
            try {
                withTimeout(8_000) { client.block("http://127.0.0.1:${server.engine.resolvedConnectors().first().port}") }
            } finally {
                client.close()
                server.stop(0, 0)
            }
        }
    }

    /** Ktor's own function for this has another name in older versions. */
    private suspend fun ByteReadChannel.nextLine() = buildString {
        val byte = ByteArray(1)
        while (readAvailable(byte) > 0 && byte[0] != '\n'.code.toByte()) append(byte[0].toInt().toChar())
    }

    /** As they would have been saved in an earlier run of the app. */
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

    /** The log is written a moment after the app has its answer. Oldest first. */
    private suspend fun ended(count: Int): List<NetworkCall> = network.calls.first { calls -> calls.size == count && calls.none { it.outcome == Outcome.InProgress } }.reversed()

    private suspend fun theCall() = ended(1).single()

    @Test
    fun records_a_call_and_leaves_its_answer_alone() = withServer { url ->
        val response = get("$url/json?token=abc&page=2")
        assertEquals("""{"a":1,"token":"t"}""", response.bodyAsText())
        assertEquals("""{"a":1,"token":"t"}""", response.bodyAsText(), "a body can still be read twice")
        val call = theCall()
        assertEquals("$url/json?token=•••&page=2", call.url)
        assertEquals("GET", call.method)
        assertEquals(200, call.status)
        assertEquals("""{"a":1,"token":"•••"}""", call.responseBody?.text)
        assertEquals("application/json", call.responseHeaders.first { it.first.equals("Content-Type", ignoreCase = true) }.second)
        assertEquals(Outcome.Done, call.outcome)
    }

    @Test
    fun records_what_is_sent() = withServer { url ->
        post("$url/echo") { setBody(TextContent("""{"pin":1}""", ContentType.Application.Json)) }
        submitForm("$url/echo", parameters { append("password", "x") })
        post("$url/echo") {
            setBody(
                object : OutgoingContent.WriteChannelContent() {
                    override val contentLength = 3L

                    override suspend fun writeTo(channel: ByteWriteChannel) = channel.writeStringUtf8("abc")
                },
            )
        }.also { assertEquals("abc", it.bodyAsText(), "a stream can be read only once, and that is for the server") }
        val (json, form, stream) = ended(3)
        assertEquals("""{"pin":"•••"}""", json.requestBody.text)
        assertEquals("application/json", json.requestHeaders.first { it.first == "Content-Type" }.second)
        assertEquals("password=•••", form.requestBody.text)
        assertEquals(3L, stream.requestBody.size)
        assertNotNull(stream.requestBody.note)
    }

    @Test
    fun passes_a_large_body_on_whole() = withServer { url ->
        assertEquals(big, get("$url/big").bodyAsText())
        assertEquals(big, prepareGet("$url/big").execute { it.bodyAsText() })
        ended(2).forEach { assertEquals(big.length.toLong(), it.responseBody?.size) }
    }

    @Test
    fun sees_every_attempt() = withServer(
        {
            install(HttpRequestRetry) {
                retryOnServerErrors(1)
                constantDelay(1, 0)
            }
            install(Auth) {
                bearer {
                    loadTokens { BearerTokens("old", "r") }
                    refreshTokens { BearerTokens("new", "r") }
                }
            }
        },
    ) { url ->
        get("$url/busy")
        assertEquals("in", get("$url/private").bodyAsText())
        get("$url/moved")
        assertEquals(listOf(503, 503, 401, 200, 302, 200), ended(6).map { it.status })
    }

    @Test
    fun hands_over_a_stream_as_it_arrives() = withServer { url ->
        prepareGet("$url/lines").execute {
            val body = it.bodyAsChannel()
            assertEquals("[1,", body.nextLine())
            goOn.send(Unit)
            assertEquals("2]", body.nextLine())
        }
        assertEquals("[1,2]", theCall().responseBody?.text)
    }

    @Test
    fun a_connection_that_breaks_halfway_fails_in_the_app_too() = withServer { url ->
        suspend fun HttpClient.readBroken(): Result<Any> {
            val read = CompletableDeferred<Result<Any>>()
            // After the read has failed, Ktor's own clean-up hangs about once in 400 times, also without Inspectra.
            withTimeoutOrNull(1_000) {
                prepareGet("$url/broken").execute {
                    val body = it.bodyAsChannel()
                    goOn.send(Unit)
                    read.complete(runCatching { body.readBuffer() })
                }
            }
            assertTrue(read.isCompleted, "the read itself never hangs")
            return read.await()
        }
        HttpClient(realEngine).use { assertTrue(it.readBroken().isFailure, "the engine alone should notice") }
        assertTrue(readBroken().isFailure, "the app should notice with Inspectra too")
        val call = theCall()
        assertIs<Outcome.Failed>(call.outcome, "was ${call.outcome}")
        assertNull(call.responseBody?.text)
    }

    @Test
    fun a_body_the_app_does_not_read_holds_nothing_up() = withServer { url ->
        // Often enough to also stop before the copying has started.
        repeat(50) { assertEquals(HttpStatusCode.OK, prepareGet("$url/big").execute { it.status }) }
        ended(50).forEach {
            assertEquals(200, it.status)
            assertEquals(Outcome.Stopped, it.outcome)
        }
    }

    @Test
    fun a_call_the_app_cancels() = withServer { url ->
        val call = launch { get("$url/slow") }
        network.calls.first { it.isNotEmpty() }
        call.cancelAndJoin()
        assertEquals(Outcome.Stopped, theCall().outcome)
    }

    @Test
    fun a_timeout_and_a_server_that_is_not_there() = withServer({ install(HttpTimeout) { requestTimeoutMillis = 300 } }) { url ->
        assertFailsWith<HttpRequestTimeoutException> { get("$url/slow") }
        assertFails { get("http://127.0.0.1:1/") }
        val (timeout, refused) = ended(2).map { assertIs<Outcome.Failed>(it.outcome).reason }
        assertEquals("HttpRequestTimeoutException", timeout.substringBefore(':'))
        assertEquals(true, refused.isNotBlank())
    }

    @Test
    fun calls_at_the_same_time_stay_apart() = withServer { url ->
        val lengths = List(20) { async { get("$url/${if (it % 2 == 0) "big" else "json"}?n=$it").bodyAsText().length } }.awaitAll()
        ended(20).forEach {
            val n = it.url.substringAfter("n=").toInt()
            assertEquals(lengths[n].toLong(), it.responseBody?.size)
        }
    }

    @Test
    fun an_answer_without_a_body() = withServer { url ->
        head("$url/busy")
        assertEquals(0L, theCall().responseBody?.size)
    }

    @Test
    fun server_sent_events_still_arrive() = withServer({ install(SSE) }) { url ->
        sse("$url/events") { assertEquals("hello", incoming.first().data) }
        assertEquals(200, theCall().status)
    }

    @Test
    fun a_web_socket_still_works() = withServer({ install(WebSockets) }) { url ->
        webSocket(url.replace("http", "ws") + "/chat") {
            send(Frame.Text("hi"))
            assertEquals("HI", (incoming.receive() as Frame.Text).readText())
        }
        assertEquals(101, theCall().status)
    }

    @Test
    fun masks_the_usual_headers_and_those_of_the_app_both_ways() = withServer { url ->
        val response = get("$url/id") {
            header("X-CLIENT-ID", "hunter2")
            header("Authorization", "Bearer hunter2")
        }
        assertEquals("hunter2", response.headers["X-Client-Id"], "the app gets the real one")
        val call = theCall()
        assertTrue("hunter2" !in call.toString(), call.toString())
        assertEquals(listOf("•••", "•••"), call.requestHeaders.filter { it.first.lowercase() in setOf("x-client-id", "authorization") }.map { it.second })
        assertEquals(listOf("•••", "•••"), call.responseHeaders.filter { it.first.lowercase() in setOf("x-client-id", "set-cookie") }.map { it.second })
    }

    @Test
    fun a_second_time_changes_nothing() = withServer { url ->
        inspect(network, Redaction.Default)
        get("$url/id") { header("X-Client-Id", "hunter2") }
        assertTrue("hunter2" !in theCall().toString())
    }

    @Test
    fun shows_what_was_compressed() = withServer(compression) { url ->
        assertEquals("""{"zipped":true}""", get("$url/gzip").bodyAsText())
        assertEquals("""{"zipped":true}""", theCall().responseBody?.text)
    }

    @Test
    fun a_mock_answers_instead_of_the_server() = withServer { url ->
        startMocking("""[{"id":1,"method":"GET","url":"*/json","answer":{"status":418,"headers":[{"first":"X-A","second":"1"}],"body":"{\"mock\":1}"}}]""")
        val response = get("$url/json?page=1")
        assertEquals(418, response.status.value)
        assertEquals("1", response.headers["X-A"])
        assertEquals("""{"mock":1}""", response.bodyAsText())
        assertEquals("""{"mock":1}""", prepareGet("$url/json").execute { it.bodyAsChannel().nextLine() }, "a stream too")
        assertEquals("real", post("$url/echo") { setBody("real") }.bodyAsText(), "the rest still reaches the server")
        val calls = ended(3)
        assertEquals(listOf(true, true, false), calls.map { it.isMocked })
        assertEquals(listOf(Outcome.Done, Outcome.Done, Outcome.Done), calls.map { it.outcome })
        assertEquals(10L, calls.first().responseBody?.size)
    }

    @Test
    fun a_collection_answers_and_the_server_does_the_rest() = withServer { url ->
        startPlayingBack("""{"method":"GET","host":"https://live.example","path":"/json","response":{"status":418,"headers":["X-A: 1"],"body":{"price":1.50}}}""")
        val response = get("$url/json?page=1")
        assertEquals(418 to "1", response.status.value to response.headers["X-A"])
        assertEquals("""{"price":1.50}""", response.bodyAsText())
        assertEquals("real", post("$url/echo") { setBody("real") }.bodyAsText())
        assertEquals(listOf("Sprint", null), ended(2).map { it.playedFrom })
    }

    /** Some backends answer with their own. The mock editor allows them, so they must reach the app. */
    @Test
    fun a_mock_can_answer_with_any_status() = withServer { url ->
        val statuses = listOf(200, 299, 418, 599, 600, 999)
        startMocking(statuses.joinToString(prefix = "[", postfix = "]") { """{"id":$it,"url":"*/$it","answer":{"status":$it,"body":"x"}}""" })
        statuses.forEach { assertEquals(it, get("$url/$it").status.value) }
        assertEquals(statuses, ended(statuses.size).map { it.status })
    }

    @Test
    fun a_mock_runs_where_the_engine_does() = withServer { url ->
        startMocking("""[{"id":1,"url":"*/json"}]""")
        // Ktor reads a stream there: always on iOS, and everywhere from version 4.
        suspend fun dispatcher(path: String) = prepareGet("$url/$path").execute { it.coroutineContext[ContinuationInterceptor] }
        assertNotNull(dispatcher("big"))
        assertEquals(dispatcher("big"), dispatcher("json"))
    }

    @Test
    fun the_app_handles_a_mock_like_a_real_answer() = withServer(
        {
            expectSuccess = true
            install(HttpRequestRetry) {
                retryOnServerErrors(1)
                constantDelay(1, 0)
            }
        },
    ) { url ->
        startMocking("""[{"id":1,"url":"*/json","answer":{"status":503}}]""")
        assertFailsWith<ServerResponseException> { get("$url/json") }
        assertEquals(listOf(503, 503), ended(2).map { it.status })
    }

    @Test
    fun a_mock_fails_as_the_network_does() = withServer { url ->
        startMocking("""[{"id":1,"url":"*/json","answer":{"failure":"NoConnection"}},{"id":2,"url":"*/big","answer":{"failure":"Timeout"}}]""")
        assertFailsWith<IOException> { get("$url/json") }
        assertFailsWith<HttpRequestTimeoutException> { get("$url/big") }
        ended(2).forEach {
            assertIs<Outcome.Failed>(it.outcome)
            assertTrue(it.isMocked)
        }
    }

    @Test
    fun a_late_mock_can_time_out_and_be_cancelled() = withServer({ install(HttpTimeout) { requestTimeoutMillis = 300 } }) { url ->
        startMocking("""[{"id":1,"url":"*/json","answer":{"delayMillis":60000}},{"id":2,"url":"*/big","answer":{"delayMillis":50}}]""")
        assertEquals(200, get("$url/big").status.value)
        assertFailsWith<HttpRequestTimeoutException> { get("$url/json") }
        val call = launch {
            get("$url/json") { timeout { requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS } }
        }
        network.calls.first { it.size == 3 }
        call.cancelAndJoin()
        val (_, late, cancelled) = ended(3)
        assertIs<Outcome.Failed>(late.outcome)
        assertEquals(Outcome.Stopped, cancelled.outcome)
    }

    @Test
    fun live_connections_are_never_mocked() = withServer({
        install(SSE)
        install(WebSockets)
    }) { url ->
        startMocking("""[{"id":1,"url":"*"}]""")
        sse("$url/events") { assertEquals("hello", incoming.first().data) }
        webSocket(url.replace("http", "ws") + "/chat") {
            send(Frame.Text("hi"))
            assertEquals("HI", (incoming.receive() as Frame.Text).readText())
        }
        assertEquals(listOf(false, false), ended(2).map { it.isMocked })
    }

    private companion object {
        /** `{"zipped":true}` */
        val zipped = "1f8b08000000000002ffab56aaca2c28484d51b22a292a4dad05008428bc080f000000".hexToByteArray()
        val compression: HttpClientConfig<*>.() -> Unit = { install(ContentEncoding) { gzip() } }
    }
}
