package dev.inspectra.spike

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.callContext
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlin.coroutines.CoroutineContext

class Mock(val status: Int, val body: String, val delayMillis: Long = 0)

/** What one attempt looked like. [captured] never holds more than the cap. */
class Attempt(val request: HttpRequestData, val mocked: Boolean) {
    var captured: ByteArray = ByteArray(0)
    var totalBytes: Long = 0
    var finished: Boolean = false
}

/** Candidate A: wraps the host's engine, so shared code only ever sees a Ktor type. */
class InspectingEngine(
    private val delegate: HttpClientEngine,
    private val capBytes: Int = 1024,
    private val mock: (HttpRequestData, Int) -> Mock?,
) : HttpClientEngine by delegate {
    val attempts = mutableListOf<Attempt>()

    override suspend fun execute(data: HttpRequestData): HttpResponseData {
        val answer = mock(data, attempts.size + 1)
        val attempt = Attempt(data, mocked = answer != null).also { attempts += it }
        if (answer != null) {
            val context = callContext()
            delay(answer.delayMillis)
            return answer.toResponse(context)
        }
        return delegate.execute(data).captureInto(attempt, capBytes)
    }

    // Without this the delegate installs itself, and this class never sees a request.
    override fun install(client: HttpClient) = super<HttpClientEngine>.install(client)
}

internal fun Mock.toResponse(context: CoroutineContext) = HttpResponseData(
    statusCode = HttpStatusCode.fromValue(status),
    requestTime = GMTDate(),
    headers = headersOf("X-Inspectra-Mock", "1"),
    version = HttpProtocolVersion.HTTP_1_1,
    body = ByteReadChannel(body),
    callContext = context,
)

/** Passes the body on as it arrives and keeps a bounded copy of its start. */
internal fun HttpResponseData.captureInto(attempt: Attempt, capBytes: Int): HttpResponseData {
    val source = body as? ByteReadChannel ?: return this
    val copy = CoroutineScope(callContext).writer {
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = source.readAvailable(buffer)
            if (read < 0) break
            attempt.totalBytes += read
            val room = capBytes - attempt.captured.size
            if (room > 0) attempt.captured += buffer.copyOf(minOf(room, read))
            channel.writeFully(buffer, 0, read)
        }
        attempt.finished = true
    }.channel
    return HttpResponseData(statusCode, requestTime, headers, version, copy, callContext)
}
