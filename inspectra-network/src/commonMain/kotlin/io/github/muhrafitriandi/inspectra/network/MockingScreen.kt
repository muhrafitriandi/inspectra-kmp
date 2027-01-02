package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ui.ActionBar
import io.github.muhrafitriandi.inspectra.core.ui.BarAction
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceChip
import io.github.muhrafitriandi.inspectra.core.ui.ComboField
import io.github.muhrafitriandi.inspectra.core.ui.ComboOption
import io.github.muhrafitriandi.inspectra.core.ui.EmptyNote
import io.github.muhrafitriandi.inspectra.core.ui.FoldTitle
import io.github.muhrafitriandi.inspectra.core.ui.GroupTitle
import io.github.muhrafitriandi.inspectra.core.ui.IconAction
import io.github.muhrafitriandi.inspectra.core.ui.InputField
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.ToolButton
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import io.github.muhrafitriandi.inspectra.core.ui.ToolSwitch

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
    when {
        LocalToolHost.current.isWide -> Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(320.dp).fillMaxHeight()) { list() }
            VerticalDivider(color = InspectraTheme.colors.line)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when {
                    form != null -> MockEditor(tool, form, onForm)
                    opened != null -> WorkspaceScreen(opened)
                    else -> EmptyNote("Pick a mock to change it here.")
                }
            }
        }

        form != null -> MockEditor(tool, form, onForm)

        opened != null -> WorkspaceScreen(opened)

        else -> list()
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
    var heldId by rememberSaveable { mutableStateOf<Long?>(null) }
    val playing by tool.playing.collectAsState()
    ScreenBar("Mocking", isFirst = true)
    if (workspace != null) PlayBackNote(workspace)
    LazyColumn(Modifier.weight(1f)) {
        if (mocks.isEmpty()) item { EmptyNote("No mocks yet. A mock answers a call instead of the server, so you can see what the app does then.") }
        items(mocks, key = { it.id }) { mock ->
            MockRow(
                mock,
                hits[mock.id] ?: 0,
                isOpen = mock.id == openId,
                onOpen = { onForm(MockForm(mock)) },
                onHold = { heldId = mock.id },
                onSwitch = {
                    tool.save(mock.copy(isOn = it))
                    host.message(if (it) "${mock.url} is answered by the mock" else "${mock.url} goes to the server again")
                },
            )
        }
        if (mocks.isNotEmpty()) {
            item {
                Text(
                    "If two mocks fit, the upper one answers. Hold one to copy, share or delete it.",
                    Modifier.padding(16.dp),
                    InspectraTheme.colors.muted,
                    style = InspectraTheme.small,
                )
            }
        }
        if (workspace != null && collections.isNotEmpty()) {
            item {
                GroupTitle("Play back a collection", Modifier.padding(horizontal = 16.dp))
                Text(
                    "All of its answers at once. Mocks go first, and calls that aren't in the collection go to the server. Tap one to see what's inside.",
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    InspectraTheme.colors.muted,
                    style = InspectraTheme.small,
                )
            }
            items(collections, key = { "collection ${it.id}" }) { CollectionRow(workspace, it, hasSwitch = true) }
        }
    }
    ActionBar {
        BarAction(ToolIcons.Plus, "New mock", { isNew = true })
        if (workspace != null) {
            if (mocks.isNotEmpty()) BarAction(ToolIcons.Share, "Share", { workspace.mocksForm = ShareMocksForm(mocks) })
            BarAction(ToolIcons.File, "Import", { workspace.import(host) })
        }
        if (mocks.any { it.isOn } || playing != null) {
            BarAction(ToolIcons.Pause, "All off", {
                tool.allOff()
                workspace?.playBack?.play(null)
                host.message("Everything goes to the server again")
            })
        }
    }
    if (isNew) {
        NewMockSheet(tool, onDismiss = { isNew = false }) {
            isNew = false
            onForm(it)
        }
    }
    mocks.firstOrNull { it.id == heldId }?.let { mock ->
        Sheet("${mock.method ?: "Any method"} ${mock.url}", onDismiss = { heldId = null }) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolButton("Duplicate", {
                    tool.duplicate(mock)
                    heldId = null
                    host.message("Copy made, switched off")
                }, Modifier.fillMaxWidth(), ToolIcons.Copy)
                if (workspace != null) {
                    ToolButton("Share", {
                        heldId = null
                        workspace.mocksForm = ShareMocksForm(mocks, listOf(mock))
                    }, Modifier.fillMaxWidth(), ToolIcons.Share)
                }
                ToolButton("Delete", {
                    heldId = null
                    if (openId == mock.id) onForm(null)
                    delete(tool, mock, host::message)
                }, Modifier.fillMaxWidth(), ToolIcons.Trash)
            }
        }
    }
}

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
    onHold: () -> Unit,
    onSwitch: (Boolean) -> Unit,
) {
    val colors = InspectraTheme.colors
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (isOpen) colors.surface else Color.Transparent)
                .combinedClickable(role = Role.Button, onLongClickLabel = "Copy or delete", onLongClick = onHold, onClick = onOpen)
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).alpha(if (mock.isOn) 1f else .6f)) {
                Text("${mock.method ?: "Any method"} ${mock.url}", maxLines = 2, overflow = TextOverflow.Ellipsis, style = InspectraTheme.strong)
                val tone = if (mock.answer.failure != null) Tone.Bad else toneOf(mock.answer.status)
                Text(mock.answer.summary(), color = colors.of(tone), style = InspectraTheme.small)
                if (hits > 0) Text("Used ${if (hits == 1) "once" else "$hits times"}", color = colors.muted, style = InspectraTheme.small)
            }
            ToolSwitch(mock.isOn, onSwitch, "Use the mock for ${mock.url}")
        }
        HorizontalDivider(color = colors.line)
    }
}

/** Such as "500 Server error, after 3 seconds". */
internal fun MockAnswer.summary(): String {
    val answer = when (failure) {
        MockFailure.NoConnection -> "No connection"
        MockFailure.Timeout -> "Timeout"
        null -> listOfNotNull("$status", StatusNames[status]).joinToString(" ")
    }
    return if (delayMillis > 0) "$answer, after ${delayText(delayMillis)}" else answer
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
    ToolButton("Write one yourself", { onForm(blankForm(tool.newId())) }, Modifier.fillMaxWidth().padding(top = 8.dp), ToolIcons.Plus)
    if (calls.isNotEmpty()) GroupTitle("Or start from a recorded call")
    calls.forEach { call -> CallRow(Found(call), "", showHost = false, isOpen = false, inset = 0.dp, onClick = { onForm(call.toMockForm(tool.newId())) }) }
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

    fun leave() {
        onForm(null)
        // Nothing asks before leaving, so nothing typed may be lost by it.
        if (form.isChanged()) host.message("Not saved") { onForm(form) }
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
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            form.hint?.let { item { NoteText(FieldNote(it, Tone.Warning)) } }
            item(key = "call") { WhichCall(form, calls) }
            item(key = "answer") { WhatTheAppGets(form) }
            if (form.failure == null) {
                item(key = "headers") { HeadersField(form.headers, { form.headers = it }, form.headersNote()) }
                bodyEditor(form.body, host, form.bodyNote(), onField = { form.field = it })
            }
        }
        HorizontalDivider(color = InspectraTheme.colors.line)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolButton("Cancel", ::leave, Modifier.weight(1f))
            ToolButton(if (form.isNew) "Save and turn on" else "Save", {
                val mock = form.toMock()
                if (mock == null) {
                    host.message(form.problem().orEmpty())
                } else {
                    tool.save(mock)
                    onForm(null)
                    host.message(if (form.isNew) "The mock is on. Close Inspectra and use the app" else "Saved")
                }
            }, Modifier.weight(1.6f), isMain = true)
        }
    }
    form.field?.let { FieldSheet(form.body, it, onForm = { next -> form.field = next }) }
}

@Composable
private fun WhichCall(form: MockForm, calls: List<NetworkCall>) = Column {
    GroupTitle("Which call")
    val method = form.methodNote()
    ComboField(form.method, { form.method = it }, "Method", MethodOptions, placeholder = "Any method", isError = method?.isMistake == true)
    method?.let { NoteText(it) }
    val fits = remember(form.url, form.method, form.bodyContains, calls) { form.urlNote(calls) }
    InputField(
        form.url,
        { form.url = it },
        "Address",
        Modifier.fillMaxWidth().padding(top = 8.dp),
        placeholder = "/v2/orders, or /v2/orders/*",
        isError = fits.isMistake,
        type = KeyboardType.Uri,
    )
    NoteText(fits)
    var hasMore by rememberSaveable { mutableStateOf(form.bodyContains.isNotEmpty()) }
    FoldTitle("Only for some requests", hasMore, { hasMore = !hasMore })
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
private fun WhatTheAppGets(form: MockForm) = Column {
    GroupTitle("What the app gets")
    val (situations, current) = form.choices()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        situations.forEach { ChoiceChip(it.title, it == current, { form.choose(it) }) }
    }
    form.failure?.let { failure ->
        val text = if (failure ==
            MockFailure.NoConnection
        ) {
            "The app gets no answer, as if the phone had no connection."
        } else {
            "The app waits and then gives up, as with a server that hangs."
        }
        NoteText(FieldNote(text), Modifier.padding(top = 4.dp))
    }
    if (form.failure == null) {
        StatusField(form.status) { form.status = it }
    }
    GroupTitle("Delay in milliseconds")
    val delay = form.delayNote()
    InputField(form.delay, { form.delay = it }, "Delay in milliseconds", Modifier.fillMaxWidth(), placeholder = "0", isError = delay?.isMistake == true, type = KeyboardType.Number)
    delay?.let { NoteText(it) }
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Delays.forEach { (value, title) -> ChoiceChip(title, form.delay == value, { form.delay = value }) }
    }
}

@Composable
internal fun StatusField(status: String, onStatus: (String) -> Unit) = Column {
    GroupTitle("Status")
    val note = statusNote(status)
    ComboField(status, onStatus, "Status", StatusOptions, placeholder = "200", isError = note.isMistake, type = KeyboardType.Number)
    NoteText(note)
}

private val Delays = listOf("" to "None", "300" to "300", "1000" to "1,000", "3000" to "3,000", "10000" to "10,000")

@Composable
internal fun HeadersField(
    headers: String,
    onHeaders: (String) -> Unit,
    mistake: FieldNote?,
) = Column(Modifier.padding(top = 12.dp)) {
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
            style = InspectraTheme.code,
        )
    }
    mistake?.let { NoteText(it) }
}
