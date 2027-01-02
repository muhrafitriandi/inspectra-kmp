package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * Answers chosen network calls instead of the server: with a response, a failure, or either of them late. Pass it to the
 * [NetworkTool] too, which has the connection to the app's client.
 *
 * Mocks are kept between runs. They only work after [start].
 */
@InternalInspectraApi
public class MockingTool internal constructor(dispatcher: CoroutineDispatcher) : InspectraTool {
    public constructor() : this(Dispatchers.Default.limitedParallelism(1))

    override val id: String get() = "mocking"
    override val title: String get() = "Mocking"
    override val risk: ToolRisk get() = ToolRisk.Simulate

    override val icon: ImageVector get() = ToolIcons.Mock

    private val worker = CoroutineScope(SupervisorJob() + dispatcher + CoroutineExceptionHandler { _, _ -> })
    private val storage = MutableStateFlow<ToolStorage?>(null)
    private val saved = MutableStateFlow<List<Mock>?>(null)

    /** What was changed before the mocks were read, in order. Null once they are. */
    private val early = MutableStateFlow<List<(List<Mock>) -> List<Mock>>?>(emptyList())
    private val note = MutableStateFlow<String?>(null)
    override val buttonNote: StateFlow<String?> get() = note
    private val currentStatus = MutableStateFlow<ToolStatus?>(null)
    override val status: StateFlow<ToolStatus?> get() = currentStatus

    /** The newest first, which is also the order in which they are tried. Null until they are read from the device. */
    internal val mocks: StateFlow<List<Mock>?> get() = saved

    /** How often each one answered since the app started, by its id. */
    internal val hits = MutableStateFlow(emptyMap<Long, Int>())

    /** What the [NetworkTool] has recorded: to try a mock on, and to make one from. */
    internal var recorded: StateFlow<List<NetworkCall>> = MutableStateFlow(emptyList())

    /** The name of the collection that is played back, which the [NetworkTool] tells. */
    internal val playing = MutableStateFlow<String?>(null)

    internal fun onPlaying(name: String?) {
        worker.launch {
            playing.value = name
            updateStatus()
        }
    }

    internal val isStarted: Boolean get() = storage.value != null

    override fun start(storage: ToolStorage) {
        this.storage.value = storage
        worker.launch {
            // Without readable mocks the app still has to work, so it starts with none.
            val read = runCatching { storage.read(NAME)?.let { Format.decodeFromString<List<Mock>>(it) } }.getOrNull()
            while (true) {
                val changes = early.value ?: break
                saved.value = changes.fold(read.orEmpty()) { mocks, change -> change(mocks) }
                // Another one can come in meanwhile.
                if (early.compareAndSet(changes, null)) {
                    // A file that can't be read stays as it is until someone changes something.
                    if (changes.isEmpty()) updateStatus() else changed()
                    break
                }
            }
        }
    }

    /** The answer of the first mock that is on and fits. Null when the call should go to the server. */
    public suspend fun answerTo(
        method: String,
        url: String,
        body: ByteArray?,
    ): MockAnswer? {
        if (!isStarted) return null
        // The app's first calls can come before the mocks are read.
        val mock = saved.filterNotNull().first().firstOrNull { it.isOn && it.matches(method, url, body) } ?: return null
        hits.update { it + (mock.id to (it[mock.id] ?: 0) + 1) }
        return mock.answer.withHonestHeaders()
    }

    /** The mock that most likely answered [call]. Null when it is gone. */
    internal fun mockOf(call: NetworkCall): Mock? = mocks.value.orEmpty().firstOrNull { it.matches(call.method, call.url, call.requestBody.text?.encodeToByteArray()) }

    /** Adds [mock], or replaces the one with its id. */
    internal fun save(mock: Mock) = change { mocks ->
        if (mocks.any { it.id == mock.id }) mocks.map { if (it.id == mock.id) mock else it } else listOf(mock) + mocks
    }

    internal fun delete(id: Long) = change { mocks -> mocks.filterNot { it.id == id } }

    /** Puts a deleted one back in its place. */
    internal fun restore(mock: Mock, index: Int) = change { mocks -> mocks.toMutableList().apply { add(minOf(index, size), mock) } }

    /** Right under the original and switched off, or it would never answer. */
    internal fun duplicate(mock: Mock) {
        val copy = mock.copy(id = newId(), isOn = false)
        change { mocks -> mocks.flatMap { if (it.id == mock.id) listOf(it, copy) else listOf(it) } }
    }

    /** One mock for each kind of call, all on. @return what was added. */
    internal fun mock(calls: List<NetworkCall>): List<Mock> {
        val first = newId()
        val mocks = calls.filter {
            it.outcome != Outcome.InProgress
        }.distinctBy { Triple(it.method, it.address.path, it.status) }.mapIndexed { index, call -> call.toMock(first + index) }
        change { mocks + it }
        return mocks
    }

    /** @return what was there before. */
    internal fun replaceAll(action: (List<Mock>) -> List<Mock>): List<Mock> {
        val before = saved.value.orEmpty()
        change(action)
        return before
    }

    internal fun newId(): Long = (saved.value.orEmpty().maxOfOrNull { it.id } ?: 0) + 1

    /** Switches every mock off, so that the app talks to its server again. The mocks themselves stay. */
    internal fun allOff() = change { mocks -> mocks.map { it.copy(isOn = false) } }

    private fun change(action: (List<Mock>) -> List<Mock>) {
        if (!isStarted) return
        // Not applied before the mocks are read, and never ahead of an earlier change.
        if (early.updateAndGet { it?.plus(action) } != null) return
        saved.update { action(it.orEmpty()) }
        changed()
    }

    private fun changed() {
        updateStatus()
        worker.launch {
            storage.value?.write(NAME, Format.encodeToString(saved.value.orEmpty()))
            // Once more, in order: a collection can start to play at the same moment.
            updateStatus()
        }
    }

    private fun updateStatus() {
        val mocks = saved.value.orEmpty()
        val on = mocks.count { it.isOn }
        val playing = playing.value
        note.value = when {
            playing != null -> "PLAY"
            on > 0 -> "MOCK"
            else -> null
        }
        currentStatus.value = when {
            playing != null -> ToolStatus("Playing back $playing" + if (on > 0) ", ${counted(on, "mock")} on" else "", Tone.Active)
            on > 0 -> ToolStatus("${counted(on, "mock")} on", Tone.Active)
            mocks.isEmpty() -> ToolStatus("No mocks yet")
            else -> ToolStatus("${counted(mocks.size, "mock")}, all off")
        }
    }

    internal var form by mutableStateOf<MockForm?>(null)

    /** Collections open here too. Null without a [NetworkTool]. */
    internal var workspace: Workspace? = null

    @Composable
    override fun Content(): Unit = MockingScreen(this, form, workspace, onForm = { form = it })

    /** Nobody should wonder in another tool where these answers come from. */
    @Composable
    override fun Banner() {
        workspace?.let { PlayBackNote(it) }
    }

    private companion object {
        const val NAME = "mocks"

        /** An older version may meet what a newer one saved. */
        val Format = Json { ignoreUnknownKeys = true }
    }
}
