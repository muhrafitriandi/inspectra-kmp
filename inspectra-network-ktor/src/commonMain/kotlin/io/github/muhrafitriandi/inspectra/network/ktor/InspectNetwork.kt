package io.github.muhrafitriandi.inspectra.network.ktor

import io.github.muhrafitriandi.inspectra.network.CallRecording
import io.github.muhrafitriandi.inspectra.network.NetworkTool
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.HttpClientCall
import io.ktor.client.call.replaceResponse
import io.ktor.client.plugins.isSaved
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.HttpSendPipeline
import io.ktor.client.statement.HttpReceivePipeline
import io.ktor.client.statement.HttpResponse
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.content.OutgoingContent
import io.ktor.util.AttributeKey
import io.ktor.util.pipeline.PipelinePhase
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive

/** Shows the client's calls in [network]: every attempt, so also retries, redirects and the refresh of a token. */
public fun HttpClientConfig<*>.inspect(network: NetworkTool) {
    install("InspectraNetwork") {
        // Right around the engine: a hook any earlier would miss attempts, depending on which plugin the app installed first.
        val before = PipelinePhase("InspectraRequest")
        val after = PipelinePhase("InspectraResponse")
        sendPipeline.insertPhaseBefore(HttpSendPipeline.Engine, before)
        sendPipeline.insertPhaseAfter(HttpSendPipeline.Engine, after)

        sendPipeline.intercept(before) { content ->
            val recording = network.record(context, content as? OutgoingContent)
            context.attributes.put(Recording, recording)
            try {
                proceed()
            } catch (cause: Throwable) {
                recording.failed(cause)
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
}

private val Recording = AttributeKey<CallRecording>("InspectraRecording")

private fun NetworkTool.record(request: HttpRequestBuilder, content: OutgoingContent?): CallRecording {
    val ofContent = listOfNotNull(
        content?.contentType?.let { HttpHeaders.ContentType to it.toString() },
        content?.contentLength?.let { HttpHeaders.ContentLength to it.toString() },
    )
    val headers = request.headers.build().pairs() + content?.headers?.pairs().orEmpty() + ofContent
    val body = content.bytes()
    return record(request.method.value, request.url.buildString(), headers, body, body?.size?.toLong() ?: content?.contentLength)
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
            recording.failed(cancelled ?: dropped ?: cause)
            throw cause
        }
    }
    // When the app drops the response at once, the copying above never even starts.
    copy.job.invokeOnCompletion { cause ->
        recording.failed(cause ?: CancellationException("The app dropped the response"))
        source.cancel(cause)
    }
    return call.replaceResponse { copy.channel }.response
}

private suspend fun ByteReadChannel.forEachPart(action: suspend (bytes: ByteArray, count: Int) -> Unit) {
    val buffer = ByteArray(8 * 1024)
    while (true) {
        val count = readAvailable(buffer)
        if (count < 0) return
        action(buffer, count)
    }
}
