package io.github.muhrafitriandi.inspectra.ktor

import io.github.muhrafitriandi.inspectra.Inspectra
import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.network.CallRecording
import io.github.muhrafitriandi.inspectra.network.MockAnswer
import io.github.muhrafitriandi.inspectra.network.MockFailure
import io.github.muhrafitriandi.inspectra.network.NetworkTool
import io.github.muhrafitriandi.inspectra.network.NetworkTools
import io.github.muhrafitriandi.inspectra.start
import io.ktor.client.HttpClient
import io.ktor.client.call.HttpClientCall
import io.ktor.client.call.replaceResponse
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.isSaved
import io.ktor.client.plugins.sse.SSECapability
import io.ktor.client.plugins.websocket.WebSocketCapability
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.HttpSendPipeline
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpReceivePipeline
import io.ktor.client.statement.HttpResponse
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.util.AttributeKey
import io.ktor.util.date.GMTDate
import io.ktor.util.pipeline.PipelineContext
import io.ktor.util.pipeline.PipelinePhase
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.io.IOException

/**
 * Shows this client's calls in Inspectra, and starts Inspectra if it isn't running. Call it once for each client, when the app
 * starts: what was sent before isn't shown.
 *
 * It shows every attempt, so also retries, redirects and the refresh of a token. Its mocks answer here too, and the app's own
 * plugins handle them like an answer from the server.
 *
 * Common secrets such as `Authorization`, `Cookie`, `Set-Cookie`, API keys, tokens and passwords are always masked before
 * anything is stored.
 *
 * @param redact more names to mask, such as "X-Client-Id": in headers, JSON, forms and URLs, without regard to case.
 */
public fun HttpClient.inspect(redact: Set<String> = emptySet()) {
    val redaction = Redaction.Default.withNames(*redact.toTypedArray())
    if (Inspectra.start(NetworkTools.all)) inspect(NetworkTools.network, redaction)
}

internal fun HttpClient.inspect(network: NetworkTool, redaction: Redaction) {
    if (Inspected in attributes) return
    attributes.put(Inspected, Unit)
    // Right around the engine: a hook any earlier would miss attempts, depending on which plugin the app installed first.
    val before = PipelinePhase("InspectraRequest")
    val after = PipelinePhase("InspectraResponse")
    sendPipeline.insertPhaseBefore(HttpSendPipeline.Engine, before)
    sendPipeline.insertPhaseAfter(HttpSendPipeline.Engine, after)

    sendPipeline.intercept(before) { content ->
        val outgoing = content as? OutgoingContent
        val body = outgoing.bytes()
        val isLive = context.getCapabilityOrNull(WebSocketCapability) != null || context.getCapabilityOrNull(SSECapability) != null
        val mock = if (isLive) null else network.answerTo(context.method.value, context.url.buildString(), body)
        val recording = network.record(context, outgoing, body, isMocked = mock != null, redaction)
        context.attributes.put(Recording, recording)
        try {
            if (mock == null) proceed() else answer(mock, this@inspect, recording)
        } catch (cause: Throwable) {
            recording.failed(cause, context.headers.build().pairs())
            throw cause
        }
    }
    sendPipeline.intercept(after) { call ->
        val response = (call as HttpClientCall).response
        call.attributes[Recording].responded(response.status.value, response.headers.pairs())
    }
    // Late enough to see the body decompressed.
    receivePipeline.intercept(HttpReceivePipeline.After) { response ->
        // An answer from Ktor's cache has none: it never reached the network.
        val recording = response.call.attributes.getOrNull(Recording) ?: return@intercept
        proceedWith(response.recordedBy(recording))
    }
}

private val Inspected = AttributeKey<Unit>("InspectraInspected")
private val Recording = AttributeKey<CallRecording>("InspectraRecording")

/** Does what Ktor's engine and the phase after it do, without the network. */
@OptIn(InternalAPI::class)
private suspend fun PipelineContext<Any, HttpRequestBuilder>.answer(
    mock: MockAnswer,
    client: HttpClient,
    recording: CallRecording,
) {
    // Nothing after this phase: the engine would send the call.
    finish()
    val requestContext = context.executionContext
    // The app can cancel itself or only the request, which is also how Ktor's timeout works.
    val waiting = CoroutineScope(requestContext).launch { delay(mock.delayMillis) }
    try {
        waiting.join()
    } finally {
        waiting.cancel()
    }
    requestContext.ensureActive()
    when (mock.failure) {
        MockFailure.NoConnection -> throw IOException("No connection, says a mock in Inspectra")
        MockFailure.Timeout -> throw HttpRequestTimeoutException(context)
        null -> Unit
    }
    val content = subject
    val request = HttpRequestBuilder().apply {
        takeFromWithExecutionContext(context)
        setBody(content)
    }.build()
    val response = HttpResponseData(
        statusCode = HttpStatusCode.fromValue(mock.status),
        requestTime = GMTDate(),
        headers = Headers.build { mock.headers.forEach { (name, value) -> append(name, value) } },
        version = HttpProtocolVersion.HTTP_1_1,
        body = ByteReadChannel(mock.body),
        // With the dispatcher of the engine, as a real response has.
        callContext = client.coroutineContext + requestContext,
    )
    recording.responded(mock.status, mock.headers)
    val received = client.receivePipeline.execute(Unit, HttpClientCall(client, request, response).response)
    proceedWith(received.call)
}

private fun NetworkTool.record(
    request: HttpRequestBuilder,
    content: OutgoingContent?,
    body: ByteArray?,
    isMocked: Boolean,
    redaction: Redaction,
): CallRecording {
    val ofContent = listOfNotNull(
        content?.contentType?.let { HttpHeaders.ContentType to it.toString() },
        content?.contentLength?.let { HttpHeaders.ContentLength to it.toString() },
    )
    val headers = request.headers.build().pairs() + content?.headers?.pairs().orEmpty() + ofContent
    return record(request.method.value, request.url.buildString(), headers, body, body?.size?.toLong() ?: content?.contentLength, isMocked, redaction)
}

private tailrec fun OutgoingContent?.bytes(): ByteArray? = when (this) {
    null, is OutgoingContent.NoContent, is OutgoingContent.ProtocolUpgrade -> ByteArray(0)
    is OutgoingContent.ByteArrayContent -> bytes()
    is OutgoingContent.ContentWrapper -> delegate().bytes()
    else -> null
}

private fun Headers.pairs() = entries().flatMap { (name, values) -> values.map { name to it } }

@OptIn(InternalAPI::class)
private suspend fun HttpResponse.recordedBy(recording: CallRecording): HttpResponse {
    if (isSaved) {
        rawContent.forEachPart(recording::received)
        recording.finished()
        return this
    }
    val source = rawContent
    val responseContext = coroutineContext
    // Passes the body on as it arrives. It belongs to the response, so it ends with it.
    val copy = CoroutineScope(responseContext).writer {
        try {
            source.forEachPart { bytes, count ->
                recording.received(bytes, count)
                channel.writeFully(bytes, 0, count)
                channel.flush()
            }
            // A broken connection or a cancelled call can look like the end of the body. Never pass that on as a complete one.
            source.closedCause?.let { throw it }
            responseContext.ensureActive()
            recording.finished()
        } catch (cause: Throwable) {
            val cancelled = runCatching { responseContext.ensureActive() }.exceptionOrNull()
            // Nobody can read the copy any more: that was the app, not the connection.
            val dropped = if (channel.isClosedForWrite) CancellationException("The app dropped the response") else null
            recording.failed(cancelled ?: dropped ?: cause, sentAndReceived())
            throw cause
        }
    }
    // When the app drops the response at once, the copying above never even starts.
    copy.job.invokeOnCompletion { cause ->
        recording.failed(cause ?: CancellationException("The app dropped the response"), sentAndReceived())
        source.cancel(cause)
    }
    return call.replaceResponse { copy.channel }.response
}

private fun HttpResponse.sentAndReceived() = call.request.headers.pairs() + headers.pairs()

private suspend fun ByteReadChannel.forEachPart(action: suspend (bytes: ByteArray, count: Int) -> Unit) {
    val buffer = ByteArray(8 * 1024)
    while (true) {
        val count = readAvailable(buffer)
        if (count < 0) return
        action(buffer, count)
    }
}
