package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ToolHost
import io.github.muhrafitriandi.inspectra.core.ui.ActionBar
import io.github.muhrafitriandi.inspectra.core.ui.BarAction
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceChip
import io.github.muhrafitriandi.inspectra.core.ui.ComboField
import io.github.muhrafitriandi.inspectra.core.ui.ComboOption
import io.github.muhrafitriandi.inspectra.core.ui.EmptyNote
import io.github.muhrafitriandi.inspectra.core.ui.FoldTitle
import io.github.muhrafitriandi.inspectra.core.ui.FormBar
import io.github.muhrafitriandi.inspectra.core.ui.GoalRow
import io.github.muhrafitriandi.inspectra.core.ui.GroupTitle
import io.github.muhrafitriandi.inspectra.core.ui.HoldMenu
import io.github.muhrafitriandi.inspectra.core.ui.IconAction
import io.github.muhrafitriandi.inspectra.core.ui.InputField
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.Labelled
import io.github.muhrafitriandi.inspectra.core.ui.MenuAction
import io.github.muhrafitriandi.inspectra.core.ui.MoreMenu
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import io.github.muhrafitriandi.inspectra.core.ui.ToolSwitch
import io.github.muhrafitriandi.inspectra.core.ui.WhyNote
import io.github.muhrafitriandi.inspectra.core.ui.entering
import io.github.muhrafitriandi.inspectra.core.ui.held
import io.github.muhrafitriandi.inspectra.core.ui.menuAnchor
import io.github.muhrafitriandi.inspectra.core.ui.rememberMenuAnchor
import kotlin.time.Duration.Companion.milliseconds

/** The list of mocks and the one that is open: side by side when there is room. */
@Composable
internal fun MockingScreen(
    tool: MockingTool,
    form: MockForm?,
    workspace: Workspace?,
    onForm: (MockForm?) -> Unit,
) {
    // Null for the moment that reading takes.
    val mocks = tool.mocks.collectAsState().value ?: return
    // Read here, so that the screen follows when a collection is deleted.
    val collections = workspace?.collections?.all?.collectAsState()?.value.orEmpty()
    val opened = workspace?.takeIf { it.isOpen }
    val list = @Composable { MockList(tool, mocks, form?.id, workspace, collections, onForm) }
    val detail: (@Composable () -> Unit)? = when {
        form != null -> { -> MockEditor(tool, form, onForm) }
        opened != null -> { -> WorkspaceScreen(opened) }
        else -> null
    }
    val screen = form ?: opened?.screen
    if (LocalToolHost.current.isWide) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(290.dp).fillMaxHeight()) { list() }
            VerticalDivider(color = InspectraTheme.colors.line)
            Box(Modifier.weight(1f).fillMaxHeight().entering(screen)) { detail?.invoke() ?: EmptyNote("Pick a mock to change it here.") }
        }
    } else {
        Box(Modifier.fillMaxSize().entering(screen)) { (detail ?: list)() }
    }
    workspace?.let { WorkspaceSheets(it) }
}

@Composable
private fun MockList(
    tool: MockingTool,
    mocks: List<Mock>,
    openId: Long?,
    workspace: Workspace?,
    collections: List<CallCollection>,
    onForm: (MockForm?) -> Unit,
) = Column(Modifier.fillMaxSize()) {
    val host = LocalToolHost.current
    val hits by tool.hits.collectAsState()
    var isNew by rememberSaveable { mutableStateOf(false) }
    val playing by tool.playing.collectAsState()
    val isAnyOn = mocks.any { it.isOn } || playing != null
    val share = { workspace?.mocksForm = ShareMocksForm(mocks) }
    ScreenBar("Mocking", isFirst = true) {
        val actions = listOfNotNull(
            MenuAction(ToolIcons.Share, "Share all mocks", onClick = share).takeIf { workspace != null && mocks.isNotEmpty() },
            workspace?.let { MenuAction(ToolIcons.File, "Import a file") { it.import(host) } },
            MenuAction(ToolIcons.Trash, "Delete all mocks", isDanger = true) {
                val before = tool.replaceAll { emptyList() }
                onForm(null)
                host.message("${counted(before.size, "mock")} deleted") { tool.replaceAll { it + before } }
            }.takeIf { mocks.isNotEmpty() },
        )
        if (actions.isNotEmpty()) MoreMenu(actions)
    }
    if (workspace != null) PlayBackNote(workspace)
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        item { GroupTitle("Mocks", Modifier.padding(horizontal = 16.dp)) }
        if (mocks.isEmpty()) item { ListNote("No mocks yet. Make one from a call, or import a file with mocks.") }
        items(mocks, key = { it.id }) { mock ->
            MockRow(
                mock,
                hits[mock.id] ?: 0,
                isOpen = mock.id == openId,
                onOpen = { onForm(MockForm(mock)) },
                onSwitch = {
                    tool.save(mock.copy(isOn = it))
                    host.message(if (it) "${mock.url} is answered by the mock" else "${mock.url} goes to the server again")
                },
                actions = listOf(
                    MenuAction(ToolIcons.Copy, "Duplicate") {
                        tool.duplicate(mock)
                        host.message("Copy made, switched off")
                    },
                    MenuAction(ToolIcons.Trash, "Delete mock", isDanger = true) {
                        if (openId == mock.id) onForm(null)
                        delete(tool, mock, host::message)
                    },
                ),
            )
        }
        if (mocks.isNotEmpty()) item { ListNote("If two mocks fit, the upper one answers. Hold a mock${if (collections.isEmpty()) "" else " or a collection"} to delete it.") }
        if (workspace != null) {
            item { GroupTitle("Play back a collection", Modifier.padding(horizontal = 16.dp)) }
            item {
                ListNote(
                    if (collections.isEmpty()) {
                        "No collections yet. Save calls in Network, or import a file."
                    } else {
                        "All saved answers at once. Single mocks go first, and calls that aren't in the collection go to the server. Tap one to see what's inside."
                    },
                )
            }
            items(collections, key = { "collection ${it.id}" }) { CollectionRow(workspace, it, hasSwitch = true) }
        }
    }
    ActionBar {
        BarAction(ToolIcons.Plus, "New mock", { isNew = true }, isMain = true)
        if (workspace != null) {
            BarAction(ToolIcons.Share, "Share", { if (mocks.isEmpty()) host.message("No mocks yet") else share() }, isOn = mocks.isNotEmpty())
            BarAction(ToolIcons.File, "Import", { workspace.import(host) })
        }
        BarAction(ToolIcons.Pause, "All off", {
            if (isAnyOn) {
                tool.allOff()
                workspace?.playBack?.play(null)
            }
            host.message(if (isAnyOn) "Everything goes to the server again" else "Nothing is on")
        }, isOn = isAnyOn)
    }
    if (isNew) {
        NewMockSheet(tool, onDismiss = { isNew = false }) {
            isNew = false
            onForm(it)
        }
    }
}

/** Under a title or a list: what it is about. */
@Composable
internal fun ListNote(text: String) = Text(text, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), InspectraTheme.colors.muted, style = InspectraTheme.note)

private fun delete(
    tool: MockingTool,
    mock: Mock,
    message: (String, () -> Unit) -> Unit,
) {
    val index = tool.mocks.value.orEmpty().indexOfFirst { it.id == mock.id }
    val saved = tool.mocks.value?.getOrNull(index) ?: return
    tool.delete(mock.id)
    message("Mock for ${mock.url} deleted") { tool.restore(saved, index) }
}

@Composable
private fun MockRow(
    mock: Mock,
    hits: Int,
    isOpen: Boolean,
    onOpen: () -> Unit,
    onSwitch: (Boolean) -> Unit,
    actions: List<MenuAction>,
) {
    val colors = InspectraTheme.colors
    val anchor = rememberMenuAnchor()
    var isHeld by remember { mutableStateOf(false) }
    val title = "${mock.method ?: "Any method"} ${mock.url}"
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .menuAnchor(anchor)
                .background(if (isOpen) colors.surface else Color.Transparent)
                .held(isHeld)
                .combinedClickable(role = Role.Button, onLongClickLabel = "Duplicate or delete", onLongClick = { isHeld = true }, onClick = onOpen)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = if (mock.isOn) colors.ink else colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis, style = InspectraTheme.strong)
                val tone = if (mock.answer.failure != null) Tone.Bad else toneOf(mock.answer.status)
                Text(mock.answer.summary(), color = if (mock.isOn) colors.of(tone) else colors.muted, style = InspectraTheme.small.copy(fontWeight = FontWeight.Bold))
                if (hits > 0) Text("Used ${counted(hits, "time")}", color = colors.muted, style = InspectraTheme.small)
            }
            ToolSwitch(mock.isOn, onSwitch, "Use the mock for ${mock.url}")
        }
        HorizontalDivider(color = colors.line)
    }
    if (isHeld) HoldMenu(anchor, title, actions, onDismiss = { isHeld = false })
}

/** Such as "500 Server error, after 3.0 s". */
internal fun MockAnswer.summary(): String {
    val answer = when (failure) {
        MockFailure.NoConnection -> "No connection"
        MockFailure.Timeout -> "Timeout"
        null -> listOfNotNull("$status", StatusNames[status]).joinToString(" ")
    }
    return if (delayMillis > 0) "$answer, after ${durationText(delayMillis.milliseconds)}" else answer
}

/** From nothing, or from a call: of each kind the newest. */
@Composable
private fun NewMockSheet(
    tool: MockingTool,
    onDismiss: () -> Unit,
    onForm: (MockForm) -> Unit,
) = Sheet("New mock", onDismiss) {
    val recorded by tool.recorded.collectAsState()
    val calls = remember(recorded) { recorded.filter { it.outcome != Outcome.InProgress && !it.isMocked }.distinctBy { Triple(it.method, it.address.path, it.status) }.take(50) }
    GoalRow("Write one yourself", "For an endpoint that doesn't exist yet") { onForm(blankForm(tool.newId())) }
    if (calls.isEmpty()) return@Sheet
    Labelled("Or start from a recorded call") {
        Column {
            calls.forEach { call -> CallRow(Found(call), "", showHost = false, isOpen = false, inset = 0.dp, hasBar = false, onClick = { onForm(call.toMockForm(tool.newId())) }) }
        }
    }
}

private fun blankForm(id: Long) = MockForm(Mock(id, method = "GET", url = "/", answer = MockAnswer(body = "{\n  \"items\": []\n}")), isNew = true)

@Composable
internal fun MockEditor(
    tool: MockingTool,
    form: MockForm,
    onForm: (MockForm?) -> Unit,
) = key(form) {
    val host = LocalToolHost.current
    val calls by tool.recorded.collectAsState()

    fun leave() = form.leave(host, onForm)

    fun save() {
        val mock = form.toMock() ?: return host.message(form.problem().orEmpty())
        tool.save(mock)
        onForm(null)
        host.message(if (form.isNew) "The mock is on. Close Inspectra and use the app" else "Saved")
    }
    ToolBackHandler(::leave)
    Column(Modifier.fillMaxSize()) {
        ScreenBar(if (form.isNew) "New mock" else "Mock") {
            if (!form.isNew) {
                IconAction(ToolIcons.Trash, "Delete this mock", {
                    onForm(null)
                    tool.mocks.value?.firstOrNull { it.id == form.id }?.let { delete(tool, it, host::message) }
                })
            }
        }
        FormRows {
            form.hint?.let { item { NoteText(FieldNote(it, Tone.Warning)) } }
            item(key = "call") { WhichCall(form, calls) }
            item(key = "situations") { Situations(form) }
            item(key = "delay") { DelayField(form) }
            if (form.failure == null) {
                item(key = "status") { StatusField(form.status) { form.status = it } }
                bodyEditor(form.body, host, form.bodyNote(), onField = { form.field = it })
                item(key = "headers") { HeadersField(form.headers, { form.headers = it }, form.headersNote()) }
            }
        }
        FormBar(if (form.isNew) "Save and turn on" else "Save", ::leave, ::save)
    }
    form.field?.let { FieldSheet(form.body, it, onForm = { next -> form.field = next }) }
}

/** The fields of a form that fills the screen. */
@Composable
internal fun ColumnScope.FormRows(content: LazyListScope.() -> Unit) =
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), content = content)

/** Nothing asks before leaving, so nothing typed may be lost by it. */
internal fun MockForm.leave(host: ToolHost, onForm: (MockForm?) -> Unit) {
    onForm(null)
    if (isChanged()) host.message("Not saved") { onForm(this) }
}

/** What the fields under it are for. */
@Composable
internal fun FormTitle(text: String, isFirst: Boolean = false) = GroupTitle(text, Modifier.padding(bottom = 8.dp), top = if (isFirst) 14.dp else 24.dp)

@Composable
private fun WhichCall(form: MockForm, calls: List<NetworkCall>) = Column {
    FormTitle("Which call", isFirst = true)
    val method = form.methodNote()
    ComboField(form.method, { form.method = it }, "Method", MethodOptions, placeholder = "Any method", isError = method?.isMistake == true)
    method?.let { NoteText(it) }
    val fits = remember(form.url, form.method, form.bodyContains, calls) { form.urlNote(calls) }
    InputField(
        form.url,
        { form.url = it },
        "Address",
        Modifier.fillMaxWidth().padding(top = 10.dp),
        placeholder = "/v2/orders, or /v2/orders/*",
        isError = fits.isMistake,
        type = KeyboardType.Uri,
    )
    NoteText(fits)
    var hasMore by rememberSaveable { mutableStateOf(form.bodyContains.isNotEmpty()) }
    Column(Modifier.padding(top = 10.dp)) { FoldTitle("Only for some requests", hasMore, { hasMore = !hasMore }) }
    if (hasMore) {
        InputField(form.bodyContains, {
            form.bodyContains = it
        }, "Request body contains", Modifier.fillMaxWidth(), placeholder = "Request body contains", type = KeyboardType.Text)
    }
}

internal val OneMethod = Methods.map { (method, use) -> ComboOption(method, use) }
private val MethodOptions = listOf(ComboOption("", "", "Any method")) + OneMethod
private val StatusOptions = StatusNames.filterKeys { it >= 200 }.map { (status, name) -> ComboOption("$status", name) }

@Composable
private fun Situations(form: MockForm) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val (situations, current) = form.choices()
    Column {
        FormTitle("What the app gets")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            situations.forEach { ChoiceChip(it.title, it == current, { form.choose(it) }) }
        }
    }
    when (form.failure) {
        MockFailure.NoConnection -> WhyNote("The app gets no answer, as if the phone had no connection.", Tone.Bad)
        MockFailure.Timeout -> WhyNote("The app waits and then gives up, as with a server that hangs.", Tone.Bad)
        null -> Unit
    }
}

@Composable
private fun DelayField(form: MockForm) = Column {
    FormTitle("Delay")
    val delay = form.delayNote()
    InputField(form.delay, {
        form.delay = it
    }, "Delay in milliseconds", Modifier.fillMaxWidth(), placeholder = "0", isError = delay?.isMistake == true, type = KeyboardType.Number) {
        Text("ms", Modifier.padding(end = 10.dp), InspectraTheme.colors.muted)
    }
    delay?.let { NoteText(it) }
    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Delays.forEach { (value, title) -> ChoiceChip(title, form.delay == value, { form.delay = value }) }
    }
}

@Composable
internal fun StatusField(status: String, onStatus: (String) -> Unit) = Column {
    FormTitle("Status")
    val note = statusNote(status)
    // A mistake needs more room than there is in the field.
    ComboField(
        status,
        onStatus,
        "Status",
        StatusOptions,
        placeholder = "200",
        isError = note.isMistake,
        type = KeyboardType.Number,
        meaning = note.text.takeUnless { note.isMistake },
        tone = note.tone,
    )
    if (note.isMistake) NoteText(note)
}

private val Delays = listOf("" to "None", "300" to "300", "1000" to "1,000", "3000" to "3,000", "10000" to "10,000")

@Composable
internal fun HeadersField(
    headers: String,
    onHeaders: (String) -> Unit,
    mistake: FieldNote?,
) = Column(Modifier.padding(top = 10.dp)) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    FoldTitle("Headers, ${headers.lines().count { it.isNotBlank() }}", isOpen, { isOpen = !isOpen })
    if (isOpen) {
        InputField(
            headers,
            onHeaders,
            "Headers, one a line",
            Modifier.fillMaxWidth(),
            placeholder = "One a line, such as X-Limit: 10",
            isError = mistake != null,
            singleLine = false,
            style = TypedCode,
        )
    }
    mistake?.let { NoteText(it) }
}

/** What someone types is larger than what they only read. */
internal val TypedCode: TextStyle @Composable get() = InspectraTheme.field.copy(fontFamily = InspectraTheme.code.fontFamily, lineHeight = InspectraTheme.field.fontSize * 1.5f)
