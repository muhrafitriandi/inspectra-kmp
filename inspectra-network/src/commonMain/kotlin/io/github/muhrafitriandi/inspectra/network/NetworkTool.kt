package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import io.github.muhrafitriandi.inspectra.core.ToolStatus
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Two calls in the same moment still have an order. Android 7 counts only milliseconds, which is long enough for several calls.
 *
 * @param last when the call before this one started. Much later than this one when someone has set the clock back.
 */
internal fun Instant.after(last: Instant?): Instant = if (last != null && last >= this && last - this < 1.seconds) last + 1.nanoseconds else this

/**
 * Shows the app's network calls. An adapter feeds it, such as `inspect()` for a Ktor client.
 *
 * Calls are kept in memory only, and masked before that: see [Redaction] for what it can and can't recognise. Bodies other than
 * JSON and forms have no names to judge by, so only their size is shown.
 *
 * @param mocking answers calls of the same clients, once it is started.
 */
@InternalInspectraApi
public class NetworkTool internal constructor(
    internal val mocking: MockingTool?,
    private val limits: Limits,
    /** Runs one thing at a time, in order: that is what keeps the log consistent. */
    dispatcher: CoroutineDispatcher,
) : InspectraTool {
    public constructor(mocking: MockingTool? = null) : this(mocking, Limits(), Dispatchers.Default.limitedParallelism(1))

    override val id: String get() = "network"
    override val title: String get() = "Network"
    override val risk: ToolRisk get() = ToolRisk.Observe

    override val icon: ImageVector get() = ToolIcons.Network

    private val log = MutableStateFlow(emptyList<NetworkCall>())
    private var lastId = 0L

    // A mistake in here must never reach the app, so it costs the record of a call at most.
    private val worker = CoroutineScope(SupervisorJob() + dispatcher + CoroutineExceptionHandler { _, _ -> })

    private val paused = MutableStateFlow(false)

    /** Calls that start meanwhile aren't recorded. Until the app starts again. */
    internal var isPaused: Boolean by paused::value

    override val status: StateFlow<ToolStatus?> = combine(log, paused, ::statusOf).stateIn(worker, SharingStarted.Eagerly, statusOf(emptyList(), isPaused = false))

    internal val collections = Collections(worker)

    /** Masks every name that any client of the app told. */
    internal var redaction = Redaction.Default
        private set

    internal val playBack = PlayBack(collections, worker)
    private val leftOut = LeftOut(worker)

    override fun start(storage: ToolStorage) {
        collections.start(storage)
        playBack.start(storage)
        leftOut.start(storage)
    }

    /** In bytes. A larger body is not kept, so an adapter needn't read it. */
    public val bodyLimit: Int get() = limits.body

    /** The newest call first. */
    public val calls: StateFlow<List<NetworkCall>> get() = log

    /** What an adapter has to answer with instead of sending the call. Null when it should be sent. */
    public suspend fun answerTo(
        method: String,
        url: String,
        body: ByteArray?,
    ): MockAnswer? {
        val mocking = mocking?.takeIf { it.isStarted } ?: return null
        return mocking.answerTo(method, url, body) ?: playBack.answerTo(method, url, body)
    }

    /**
     * Starts the record of one call.
     *
     * @param body null when it can only be read by sending it, such as an upload from a file.
     * @param mock from [answerTo], when that answers.
     * @param redaction what to mask in this call. Each client can have names of its own.
     */
    public fun record(
        method: String,
        url: String,
        headers: List<Pair<String, String>>,
        body: ByteArray?,
        bodySize: Long? = body?.size?.toLong(),
        mock: MockAnswer? = null,
        redaction: Redaction = Redaction.Default,
    ): CallRecording {
        val masking = Masking(redaction)
        this.redaction += redaction
        if (isPaused) return CallRecording(limits.body, masking) {}
        val startedAt = Clock.System.now()
        val kept = body?.takeIf { it.size <= limits.body }?.copyOf() ?: body?.let { ByteArray(0) }
        // Here and not on the worker: no one gets to hold the real ones.
        val maskedUrl = masking.url(url)
        val maskedHeaders = masking.headers(headers)
        var id = 0L
        worker.launch {
            id = ++lastId
            val requestBody = masking.body(maskedHeaders, kept, bodySize, limits.body)
            val moment = startedAt.after(log.value.firstOrNull()?.startedAt)
            val call = NetworkCall(id, method, maskedUrl, moment, maskedHeaders, requestBody, isMocked = mock != null, playedFrom = mock?.playedFrom)
            log.value = (listOf(call) + log.value).withinLimits()
        }
        return CallRecording(limits.body, masking) { change ->
            worker.launch {
                val before = log.value.firstOrNull { it.id == id } ?: return@launch
                val after = change(before)
                log.value = log.value.map { if (it.id == id) after else it }.withinLimits()
                if (before.outcome == Outcome.InProgress && after.outcome != Outcome.InProgress) collections.onEnded(after)
            }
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
    private val workspace = workspace { mockForm = it }

    init {
        mocking?.run {
            recorded = log
            worker.launch { playBack.current.collect { onPlaying(it?.name) } }
            workspace = workspace { form = it }
        }
    }

    private fun workspace(onMock: (MockForm) -> Unit) = Workspace(collections, log, mocking, { redaction }, onMock, leftOut, playBack)

    @Composable
    override fun Content() {
        val current by log.collectAsState()
        val isPausedNow by paused.collectAsState()
        val host = LocalToolHost.current
        val recording = RecordingActions(
            isPausedNow,
            onPause = {
                isPaused = !isPaused
                host.message(if (isPaused) "Recording is paused" else "Recording again")
            },
            onClear = ::clear,
        )
        NetworkScreen(current, recording, workspace, mockForm, onForm = { mockForm = it })
        WorkspaceSheets(workspace)
    }

    private fun statusOf(calls: List<NetworkCall>, isPaused: Boolean): ToolStatus {
        val problems = calls.count { it.isProblem }
        val counts = when {
            calls.isEmpty() -> "No calls yet"
            problems == 0 -> counted(calls.size, "call")
            else -> "${counted(calls.size, "call")}, $problems with problems"
        }
        val tone = when {
            isPaused -> Tone.Warning
            problems > 0 -> Tone.Bad
            else -> Tone.Neutral
        }
        return ToolStatus(if (isPaused) "Paused. $counts" else counts, tone, problems)
    }

    /** @property total of all bodies together, in characters. The oldest calls go first. */
    internal class Limits(
        val calls: Int = 200,
        val body: Int = 256 * 1024,
        val total: Int = 10 * 1024 * 1024,
    )
}
