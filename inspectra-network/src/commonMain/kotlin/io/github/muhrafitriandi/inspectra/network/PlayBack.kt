package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Answers the app's calls with those of one collection. It stays on after a restart, as mocks do. */
internal class PlayBack(
    private val collections: Collections,
    private val worker: CoroutineScope,
) {
    private val chosen = MutableStateFlow<Long?>(null)

    /** The collection that is played back. Null for none, also when it was deleted. */
    val current: StateFlow<CallCollection?> = combine(chosen, collections.all) { id, all -> all?.firstOrNull { it.id == id } }.stateIn(worker, SharingStarted.Eagerly, null)

    private var storage: ToolStorage? = null
    private var reading: Job? = null

    fun start(storage: ToolStorage) {
        this.storage = storage
        reading = worker.launch { storage.read(FILE)?.trim()?.toLongOrNull()?.let { chosen.compareAndSet(null, it) } }
    }

    fun isPlaying(id: Long): Boolean = chosen.value == id

    /** Only [id] from now on. Null to let the server answer again. */
    fun play(id: Long?) {
        if (storage == null) return
        chosen.value = id
        worker.launch { chosen.value.let { if (it == null) storage?.delete(FILE) else storage?.write(FILE, "$it") } }
    }

    /** Null when the call should go to the server. */
    suspend fun answerTo(
        method: String,
        url: String,
        body: ByteArray?,
    ): MockAnswer? {
        // The app's first calls can come before everything is read. Large collections take a moment, so only wait for one that is needed.
        reading?.join()
        val id = chosen.value ?: return null
        collections.reading?.join()
        val collection = collections.find(id) ?: return null
        return collection.answerTo(method, url, body)
    }

    private companion object {
        const val FILE = "play-back"
    }
}

/**
 * The best call that fits decides, even when its answer can't be played: then the server answers. Another one with less in common
 * would be an answer that nobody expects.
 */
internal fun CallCollection.answerTo(
    method: String,
    url: String,
    body: ByteArray?,
): MockAnswer? {
    val address = Address(url)
    val fitting = calls.filter { (call) -> call.method.equals(method, ignoreCase = true) && call.address.path == address.path }
    val best = if (fitting.size < 2) {
        fitting.firstOrNull()
    } else {
        val query = pairsAsJson(queryParameters(address.query))
        val sent = body?.decodeToString()?.ifEmpty { null }?.let { NetworkBody(it, null, null).asJson() }
        fitting.maxWithOrNull(
            compareBy<SavedCall> { it.call.address.host.equals(address.host, ignoreCase = true) }
                .thenBy { fits(pairsAsJson(queryParameters(it.call.address.query)), query) }
                .thenBy { fits(it.call.requestBody.asJson(), sent) }
                .thenBy { it.call.startedAt }
                // Written later, when nobody knows the time.
                .thenBy { it.id },
        )
    }
    return best?.takeIf { it.whyNotPlayed == null }?.call?.toAnswer(name)
}

/** What was masked fits every value: nobody can tell. */
private fun fits(saved: JsonElement?, sent: JsonElement?): Boolean = when {
    saved is JsonPrimitive && Redaction.MASK in saved.content -> sent != null
    saved is JsonObject && sent is JsonObject -> saved.keys == sent.keys && saved.all { (name, value) -> fits(value, sent[name]) }
    saved is JsonArray && sent is JsonArray -> saved.size == sent.size && saved.indices.all { fits(saved[it], sent[it]) }
    else -> saved == sent
}

/** Without the spaces that a mock gets for people who edit it. */
private fun NetworkCall.toAnswer(collection: String): MockAnswer = toMock(0).answer.copy(body = responseBody?.text.orEmpty(), playedFrom = collection).withHonestHeaders()

/** Why the server has to answer this call while the collection is played back. Null when it is played. */
internal val SavedCall.whyNotPlayed: String?
    get() = when {
        call.outcome == Outcome.Stopped -> "the app stopped the call before it had an answer"
        call.outcome is Outcome.Failed && call.status == null -> null
        (call.status ?: 0) < 200 -> "a mock can't answer with ${call.code}"
        isPlayedAnyway -> null
        else -> call.unsure
    }

/** What is missing in the answer. Someone can play it anyway. */
internal val NetworkCall.unsure: String?
    get() = when {
        responseBody?.text?.contains(Redaction.MASK) == true -> "the answer has hidden values"

        outcome is Outcome.Failed -> "the answer didn't arrive completely"

        // It means "use the one you have", and the app may have none now.
        status == 304 -> "the server only said that nothing changed"

        responseBody?.note != null -> "the body wasn't kept"

        else -> null
    }

/** Says above the lists that the app doesn't get what the server says. */
@Composable
internal fun PlayBackNote(workspace: Workspace) {
    val playing by workspace.playBack.current.collectAsState()
    val collection = playing ?: return
    if (workspace.mocking == null) return
    val host = LocalToolHost.current
    val colors = InspectraTheme.colors
    val active = colors.of(Tone.Active)
    Row(
        Modifier.fillMaxWidth().background(colors.tintOf(Tone.Active, .14f)).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ToolIcons.Play, contentDescription = null, Modifier.size(20.dp), active)
        Column(Modifier.weight(1f)) {
            Text("Playing back ${collection.name}", color = active, style = InspectraTheme.strong.copy(lineHeight = InspectraTheme.strong.fontSize * 1.3f))
            val played = collection.calls.count { it.whyNotPlayed == null }
            val text = if (played == 1) "1 call is answered from the file, not by the server" else "$played calls are answered from the file, not by the server"
            Text(text, color = active, style = InspectraTheme.small.copy(lineHeight = InspectraTheme.small.fontSize * 1.3f))
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(active)
                .clickable(role = Role.Button) {
                    workspace.playBack.play(null)
                    host.message("The server answers again") { workspace.playBack.play(collection.id) }
                }.heightIn(min = 38.dp)
                .padding(horizontal = 14.dp),
            Alignment.Center,
        ) { Text("Stop", color = colors.background, style = InspectraTheme.action) }
    }
}

/** For the switch of a collection, wherever it stands. */
@Composable
internal fun Workspace.rememberPlay(): (CallCollection, Boolean) -> Unit {
    val host = LocalToolHost.current
    return { collection, isOn ->
        playBack.play(if (isOn) collection.id else null)
        host.message(if (isOn) "Playing back ${collection.name}. The button shows PLAY" else "The server answers again")
    }
}
