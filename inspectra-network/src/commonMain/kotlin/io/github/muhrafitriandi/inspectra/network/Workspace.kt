package io.github.muhrafitriandi.inspectra.network

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.PickedFile
import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolHost
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.WhyNote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * What someone has open besides a tool's own list: a collection, a form, a sheet. Network and Mocking show the same collections, and
 * each has a workspace of its own. The tool holds it, not the screen: a body can be too large for Android's saved state.
 *
 * @property onMock opens the editor for a new mock.
 */
internal class Workspace(
    val collections: Collections,
    val recorded: StateFlow<List<NetworkCall>>,
    private val mockingTool: MockingTool?,
    private val redaction: () -> Redaction,
    val onMock: (MockForm) -> Unit,
    val leftOut: LeftOut,
    val playBack: PlayBack,
) {
    /** Of its own: a file can be 20 MB, and the calls of the app must not wait for it. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    var collectionId by mutableStateOf<Long?>(null)
        private set
    var savedId by mutableStateOf<Long?>(null)
    var callForm by mutableStateOf<CallForm?>(null)
    var importForm by mutableStateOf<ImportForm?>(null)

    /** Above everything else of this tool. */
    var compareForm by mutableStateOf<CompareForm?>(null)

    /** The call that someone looks for another one to compare with. */
    var compareWith by mutableStateOf<NetworkCall?>(null)

    var saveForm by mutableStateOf<SaveForm?>(null)
    var shareForm by mutableStateOf<ShareForm?>(null)
    var mocksForm by mutableStateOf<ShareMocksForm?>(null)
    var report by mutableStateOf<ReportForm?>(null)

    /** Why a file can't be used. */
    var importProblem by mutableStateOf<String?>(null)

    /** Most people always share the same way. */
    private var lastFormat = ShareFormat.Markdown

    /** The collection that was last saved to. */
    private var lastTarget: Long? = null

    /** Null when a mock would do nothing. */
    val mocking: MockingTool? get() = mockingTool?.takeIf { it.isStarted }

    /** For everything that leaves the phone or comes from outside. What someone typed themselves was never masked. */
    val masking: Masking get() = Masking(redaction())

    /** Whether there is something to show beside, or in place of, the tool's own list. */
    val isOpen: Boolean get() = compareForm != null || importForm != null || callForm != null || collections.find(collectionId) != null

    /** Changes with what is open. */
    val screen: Any? get() = compareForm ?: importForm ?: callForm ?: savedId?.let { "call $it" } ?: collectionId?.let { "collection $it" }

    fun open(collectionId: Long?) {
        this.collectionId = collectionId
        savedId = null
        callForm = null
        importForm = null
        compareForm = null
    }

    /** With the call that makes the most sense, or the one that someone picks when there is none. */
    fun compare(call: NetworkCall) {
        val best = Partners(call, recorded.value, collections.all.value.orEmpty()).best
        if (best == null) compareWith = call else compare(call, best)
    }

    /** The older one comes first. One from a file that doesn't say when it was made counts as old. */
    fun compare(one: NetworkCall, other: NetworkCall) {
        compareWith = null
        compareForm = if (one.startedAt <= other.startedAt) CompareForm(one, other) else CompareForm(other, one)
    }

    fun share(form: ShareForm) {
        form.choose(form.format ?: lastFormat)
        shareForm = form
    }

    fun shared(form: ShareForm) {
        // Of a part or a collection, it isn't what someone prefers for calls.
        if (form.format == null) lastFormat = form.chosen
        shareForm = null
    }

    fun save(calls: List<NetworkCall>) {
        val all = collections.all.value.orEmpty()
        val target = all.firstOrNull { it.id == lastTarget } ?: all.firstOrNull()
        val finished = calls.filter { it.outcome != Outcome.InProgress }
        // Most likely where the same endpoint already is.
        val group = finished.firstOrNull()?.let { call -> target?.calls?.firstOrNull { it.call.isLike(call) }?.group }
        saveForm = SaveForm(finished, target?.id, group.orEmpty())
    }

    fun saved(targetId: Long) {
        lastTarget = targetId
        saveForm = null
    }

    fun mock(call: NetworkCall) {
        mocking?.let { onMock(call.toMockForm(it.newId())) }
    }

    /** @param targetId the collection to add the calls to. Null to ask. */
    fun import(
        host: ToolHost,
        targetId: Long? = null,
        onRead: () -> Unit = {},
    ): Unit = host.pickFile { import(it, targetId, onRead) }

    fun import(
        file: PickedFile,
        targetId: Long? = null,
        onRead: () -> Unit = {},
    ) {
        scope.launch {
            try {
                importForm = ImportForm(readFile(file, redaction()), targetId)
                onRead()
            } catch (e: UnreadableFile) {
                importProblem = "${file.name}: ${e.message}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The file can come from anywhere, and the app must survive it.
                importProblem = "${file.name}: ${e.message ?: "Something in it can't be read."}"
            }
        }
    }
}

/** What is open in [workspace], and its sheets. */
@Composable
internal fun WorkspaceScreen(workspace: Workspace) {
    val import = workspace.importForm
    val form = workspace.callForm
    val collections by workspace.collections.all.collectAsState()
    val collection = collections?.firstOrNull { it.id == workspace.collectionId }
    val saved = collection?.calls?.firstOrNull { it.id == workspace.savedId }
    val comparison = workspace.compareForm
    when {
        comparison != null -> CompareScreen(workspace, comparison)
        import != null -> ImportScreen(workspace, import)
        form != null -> CallEditor(workspace, form)
        collection != null && saved != null -> SavedCallScreen(workspace, collection, saved)
        collection != null -> CollectionScreen(workspace, collection)
    }
}

@Composable
internal fun WorkspaceSheets(workspace: Workspace) {
    workspace.compareWith?.let { call -> PartnerSheet(workspace, call, "Compare with", onDismiss = { workspace.compareWith = null }) { workspace.compare(call, it) } }
    workspace.saveForm?.let { SaveSheet(workspace, it) }
    workspace.shareForm?.let { form -> ShareSheet(form, workspace.masking, onDismiss = { workspace.shared(form) }) }
    workspace.mocksForm?.let { ShareMocksSheet(it, workspace.masking, onDismiss = { workspace.mocksForm = null }) }
    workspace.report?.let { ReportSheet(it, workspace.masking, onDismiss = { workspace.report = null }) }
    workspace.importProblem?.let { problem ->
        Sheet("This file can't be imported", onDismiss = { workspace.importProblem = null }) {
            WhyNote(problem, Tone.Bad)
            Text("Nothing was changed.", color = InspectraTheme.colors.muted, style = InspectraTheme.note)
        }
    }
}

/** Playing it back ends too. Otherwise the next collection could get its place. */
@Composable
internal fun Workspace.rememberDelete(): (CallCollection) -> Unit {
    val host = LocalToolHost.current
    return { collection ->
        val wasPlaying = playBack.isPlaying(collection.id)
        if (wasPlaying) playBack.play(null)
        collections.delete(collection.id)?.let { change ->
            host.message("${collection.name} deleted${if (wasPlaying) ". The server answers again" else ""}") {
                collections.undo(change)
                if (wasPlaying && playBack.current.value == null) playBack.play(collection.id)
            }
        }
    }
}

/** Says what happened, and takes it back on demand. */
@Composable
internal fun Workspace.rememberChanged(): (String, Collections.Change?) -> Unit {
    val host = LocalToolHost.current
    return { text, change -> if (change != null) host.message(text) { collections.undo(change) } }
}
