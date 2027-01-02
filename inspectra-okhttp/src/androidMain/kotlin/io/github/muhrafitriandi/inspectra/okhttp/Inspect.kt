package io.github.muhrafitriandi.inspectra.okhttp

import io.github.muhrafitriandi.inspectra.Inspectra
import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.network.CallRecording
import io.github.muhrafitriandi.inspectra.network.MockAnswer
import io.github.muhrafitriandi.inspectra.network.MockFailure
import io.github.muhrafitriandi.inspectra.network.NetworkTool
import io.github.muhrafitriandi.inspectra.network.NetworkTools
import io.github.muhrafitriandi.inspectra.start
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Source
import okio.buffer
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection.HTTP_NOT_MODIFIED
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.util.concurrent.TimeUnit

/**
 * Shows the client's calls in Inspectra, and starts Inspectra if it isn't running. Call it after the app's own interceptors are
 * added, or what those change in a call won't show.
 *
 * It sees a call as the app does: one with its redirects, its retries and an `Authenticator`'s second try, and maybe answered by
 * OkHttp's cache. Not for a Ktor client on OkHttp: that has an `inspect` of its own, and both would show each call twice.
 *
 * Common secrets such as `Authorization`, `Cookie`, `Set-Cookie`, API keys, tokens and passwords are always masked before
 * anything is stored.
 *
 * @param redact more names to mask, such as "X-Client-Id": in headers, JSON, forms and URLs, without regard to case.
 */
@JvmOverloads
public fun OkHttpClient.Builder.inspect(redact: Set<String> = emptySet()): OkHttpClient.Builder {
    val redaction = Redaction.Default.withNames(*redact.toTypedArray())
    return if (Inspectra.start(NetworkTools.all)) inspect(NetworkTools.network, redaction) else this
}

internal fun OkHttpClient.Builder.inspect(network: NetworkTool, redaction: Redaction): OkHttpClient.Builder = // A copy of an inspected client already has it.
    if (interceptors().any { it is NetworkInterceptor }) this else addInterceptor(NetworkInterceptor(network, redaction))

private class NetworkInterceptor(
    private val network: NetworkTool,
    private val redaction: Redaction,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url.toString()
        val body = request.body.bytes()
        val isLive = request.header("Upgrade") != null
        val mock = if (isLive) null else runBlocking { network.answerTo(request.method, url, body) }
        val ofBody = listOfNotNull(request.body?.contentType()?.let { "Content-Type" to it.toString() })
        val size = request.body.let { if (it == null) 0 else it.contentLength().takeIf { length -> length >= 0 } }
        val recording = network.record(request.method, url, request.headers.pairs() + ofBody, body, size, isMocked = mock != null, redaction)
        val start = System.nanoTime()
        try {
            val response = if (mock == null) chain.proceed(request) else chain.answer(mock)
            return response.recordedBy(recording)
        } catch (cause: Throwable) {
            val timeout = chain.call().timeout().timeoutNanos()
            val isTimeout = timeout > 0 && System.nanoTime() - start >= timeout
            recording.failed(
                when {
                    !chain.call().isCanceled() -> cause
                    isTimeout -> InterruptedIOException("The call's timeout passed")
                    else -> CancellationException("The app cancelled the call")
                },
                request.headers.pairs(),
            )
            throw cause
        }
    }

    /** Null when reading it here would use it up, or cost more than it's worth. */
    private fun RequestBody?.bytes(): ByteArray? = when {
        this == null -> ByteArray(0)
        isOneShot() || isDuplex() || contentLength() !in 0..network.bodyLimit -> null
        else -> Buffer().also(::writeTo).readByteArray()
    }
}

private fun Headers.pairs() = map { (name, value) -> name to value }

private fun Interceptor.Chain.answer(mock: MockAnswer): Response {
    val end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(mock.delayMillis)
    while (true) {
        // Nothing wakes a waiting interceptor when its call is cancelled.
        if (call().isCanceled()) throw IOException("Canceled")
        val left = TimeUnit.NANOSECONDS.toMillis(end - System.nanoTime())
        if (left <= 0) break
        try {
            Thread.sleep(left.coerceAtMost(CANCEL_CHECK_MILLIS))
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("interrupted")
        }
    }
    when (mock.failure) {
        MockFailure.NoConnection -> throw IOException("No connection, says a mock in Inspectra")
        MockFailure.Timeout -> throw InterruptedIOException("Timeout, says a mock in Inspectra")
        null -> Unit
    }
    val headers = Headers.Builder().apply { mock.headers.forEach { (name, value) -> add(name, value) } }.build()
    return Response.Builder()
        .request(request())
        .protocol(Protocol.HTTP_1_1)
        .code(mock.status)
        .message("Mocked")
        .headers(headers)
        .body(mock.body.toResponseBody(headers["Content-Type"]?.toMediaTypeOrNull()))
        .build()
}

private fun Response.recordedBy(recording: CallRecording): Response {
    recording.responded(code, headers.pairs())
    val original = body
    val hasBody = request.method != "HEAD" && code >= HTTP_OK && code != HTTP_NO_CONTENT && code != HTTP_NOT_MODIFIED
    // Without a body the app has nothing to read or close. That includes a web socket.
    if (original == null || !hasBody) {
        recording.finished()
        return this
    }
    return newBuilder().body(RecordedBody(this, original, recording)).build()
}

private class RecordedBody(
    response: Response,
    private val original: ResponseBody,
    recording: CallRecording,
) : ResponseBody() {
    private val source = RecordedSource(response, original.source(), original.contentLength(), recording).buffer()

    override fun contentType(): MediaType? = original.contentType()

    override fun contentLength(): Long = original.contentLength()

    override fun source(): BufferedSource = source
}

/** Reports what the app reads, when it reads it. */
private class RecordedSource(
    private val response: Response,
    original: Source,
    private val length: Long,
    private val recording: CallRecording,
) : ForwardingSource(original) {
    private var total = 0L

    override fun read(sink: Buffer, byteCount: Long): Long {
        val count = try {
            super.read(sink, byteCount)
        } catch (cause: IOException) {
            recording.failed(cause, response.request.headers.pairs() + response.headers.pairs())
            throw cause
        }
        if (count < 0) {
            recording.finished()
        } else {
            total += count
            recording.received(Buffer().also { sink.copyTo(it, sink.size - count, count) }.readByteArray())
        }
        return count
    }

    override fun close() {
        // Changes nothing when the end was reached before.
        if (total == length) recording.finished() else recording.failed(CancellationException("The app dropped the response"))
        super.close()
    }
}

private const val CANCEL_CHECK_MILLIS = 50L
private const val HTTP_OK = 200
