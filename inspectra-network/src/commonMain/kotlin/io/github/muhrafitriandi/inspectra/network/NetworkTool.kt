package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * Shows the app's network calls. An adapter feeds it, such as `inspect(network)` in a Ktor client's configuration.
 *
 * Calls are kept in memory only, and masked before that: see [Redaction] for what it can and can't recognise. Bodies other than
 * JSON and forms have no names to judge by, so only their size is shown, unless [showOtherText] is on.
 *
 * @param showOtherText also shows HTML, XML and plain text. Only links in them are masked, so leave it off if they can hold secrets.
 * @param mocking answers calls of the same clients. Add it to the app's tools too, or it stays off.
 */
public class NetworkTool internal constructor(
    redaction: Redaction,
    showOtherText: Boolean,
    internal val mocking: MockingTool?,
    private val limits: Limits,
    /** Runs one thing at a time, in order: that is what keeps the log consistent. */
    dispatcher: CoroutineDispatcher,
) : InspectraTool {
    public constructor(redaction: Redaction = Redaction.Default, showOtherText: Boolean = false, mocking: MockingTool? = null) :
        this(redaction, showOtherText, mocking, Limits(), Dispatchers.Default.limitedParallelism(1))

    override val id: String get() = "network"
    override val title: String get() = "Network"
    override val risk: ToolRisk get() = ToolRisk.Observe

    private val masking = Masking(redaction, showOtherText)
    private val log = MutableStateFlow(emptyList<NetworkCall>())
    private var lastId = 0L

    // A mistake in here must never reach the app, so it costs the record of a call at most.
    private val worker = CoroutineScope(SupervisorJob() + dispatcher + CoroutineExceptionHandler { _, _ -> })

    /** In bytes. A larger body is not kept, so an adapter needn't read it. */
    @InternalInspectraApi
    public val bodyLimit: Int get() = limits.body

    /** The newest call first. */
    @InternalInspectraApi
    public val calls: StateFlow<List<NetworkCall>> get() = log

    /** What an adapter has to answer with instead of sending the call. Null when it should be sent. */
    @InternalInspectraApi
    public suspend fun answerTo(
        method: String,
        url: String,
        body: ByteArray?,
    ): MockAnswer? = mocking?.answerTo(method, url, body)

    /**
     * Starts the record of one call.
     *
     * @param body null when it can only be read by sending it, such as an upload from a file.
     * @param isMocked the answer comes from [answerTo].
     */
    @InternalInspectraApi
    public fun record(
        method: String,
        url: String,
        headers: List<Pair<String, String>>,
        body: ByteArray?,
        bodySize: Long? = body?.size?.toLong(),
        isMocked: Boolean = false,
    ): CallRecording {
        val startedAt = Clock.System.now()
        val kept = body?.takeIf { it.size <= limits.body }?.copyOf() ?: body?.let { ByteArray(0) }
        var id = 0L
        worker.launch {
            id = ++lastId
            val requestBody = masking.body(headers, kept, bodySize, limits.body)
            val call = NetworkCall(id, method, masking.url(url), startedAt, masking.headers(headers), requestBody, isMocked = isMocked)
            log.value = (listOf(call) + log.value).withinLimits()
        }
        return CallRecording(limits.body, masking) { change ->
            worker.launch { log.value = log.value.map { if (it.id == id) change(it) else it }.withinLimits() }
        }
    }

    override fun clear() {
        worker.launch { log.value = emptyList() }
    }

    private fun List<NetworkCall>.withinLimits(): List<NetworkCall> {
        var total = 0
        // The newest call stays whatever its size.
        return take(limits.calls).filterIndexed { index, call ->
            total += (call.requestBody.text?.length ?: 0) + (call.responseBody?.text?.length ?: 0)
            index == 0 || total <= limits.total
        }
    }

    /** The mock that is being made from a call. */
    private var mockForm by mutableStateOf<MockForm?>(null)

    @Composable
    override fun Content() {
        val current by log.collectAsState()
        // Only when a mock would do something.
        NetworkScreen(current, mocking?.takeIf { it.isStarted }, mockForm, onForm = { mockForm = it })
    }

    /** @property total of all bodies together, in characters. The oldest calls go first. */
    internal class Limits(
        val calls: Int = 200,
        val body: Int = 256 * 1024,
        val total: Int = 10 * 1024 * 1024,
    )
}
