package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import kotlinx.coroutines.CancellationException
import kotlin.time.TimeSource

/** What an adapter reports about one call, in the order it happens. Nothing here waits, or throws into the app. */
@InternalInspectraApi
public class CallRecording internal constructor(
    private val limit: Int,
    private val masking: Masking,
    /** Changes the call in the log, away from the app's thread. */
    private val update: ((NetworkCall) -> NetworkCall) -> Unit,
) {
    private val start = TimeSource.Monotonic.markNow()
    private val body = Received(limit)
    private var headers = emptyList<Pair<String, String>>()
    private var hasResponded = false

    /** The response has started. */
    public fun responded(status: Int, headers: List<Pair<String, String>>) {
        // Not in the update, which runs later: no one gets to hold the real ones.
        val masked = masking.headers(headers)
        this.headers = masked
        hasResponded = true
        update { it.copy(status = status, responseHeaders = masked) }
    }

    /** The next part of the response's body: the first [count] of [bytes], which the caller may use again afterwards. */
    public fun received(bytes: ByteArray, count: Int = bytes.size): Unit = body.add(bytes, count)

    /** The whole body has arrived. */
    public fun finished(): Unit = end({ Outcome.Done }) { masking.body(headers, body.bytes(), body.size, limit) }

    /**
     * The call ended early. A cancellation without a deeper cause means that the app stopped it. Ignored after the call has ended.
     *
     * @param headers of the request and the response: an error can quote the secrets in them.
     */
    public fun failed(cause: Throwable, headers: List<Pair<String, String>> = emptyList()) {
        val deepest = generateSequence(cause) { if (it is CancellationException) it.cause else null }.last()
        val outcome = if (deepest is CancellationException) Outcome.Stopped else Outcome.Failed(masking.reason(deepest, headers))
        end({ outcome }) {
            NetworkBody(null, body.size, if (body.size > 0) "Only a part arrived" else null)
        }
    }

    private fun end(outcome: () -> Outcome, body: () -> NetworkBody) {
        val duration = start.elapsedNow()
        val responseBody = if (hasResponded) body else null
        update {
            if (it.outcome != Outcome.InProgress) it else it.copy(outcome = outcome(), responseBody = responseBody?.invoke(), duration = duration)
        }
    }
}

/** Counts everything, and keeps it only while it fits. */
private class Received(private val limit: Int) {
    var size = 0L
        private set
    private var buffer = ByteArray(0)

    fun add(bytes: ByteArray, count: Int) {
        val end = size + count
        if (end > limit) {
            buffer = ByteArray(0)
        } else {
            if (end > buffer.size) buffer = buffer.copyOf(maxOf(end.toInt(), minOf(buffer.size * 2, limit)))
            bytes.copyInto(buffer, size.toInt(), endIndex = count)
        }
        size = end
    }

    fun bytes(): ByteArray = buffer.copyOf(minOf(size, buffer.size.toLong()).toInt())
}
