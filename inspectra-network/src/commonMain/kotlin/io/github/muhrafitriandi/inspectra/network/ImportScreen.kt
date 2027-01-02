package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceChip
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceRow
import io.github.muhrafitriandi.inspectra.core.ui.GroupTitle
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.SwitchRow
import io.github.muhrafitriandi.inspectra.core.ui.ToolButton
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons

/** What is in a file, and where it should go. Nothing is taken before someone says so. */
@Composable
internal fun ImportScreen(workspace: Workspace, form: ImportForm) {
    val host = LocalToolHost.current
    val collections by workspace.collections.all.collectAsState()
    val target = collections?.firstOrNull { it.id == form.targetId }
    val mocking = workspace.mocking
    val mine by (mocking?.mocks ?: remember { NoMocks }).collectAsState()
    val file = form.file
    val calls = file.collection.calls
    val callMatches = remember(target, form) { if (target == null) calls.map { Match.New } else form.matches(target) }
    val mockMatches = remember(mine, form) { form.matches(mine.orEmpty()) }
    val newCalls = callMatches.count(form::takes)
    val newMocks = if (mocking == null) 0 else mockMatches.count(form::takes)

    fun leave() {
        workspace.importForm = null
    }

    fun take() {
        val undo = mutableListOf<() -> Unit>()
        val into = mutableListOf<String>()
        if (newCalls > 0) {
            val change = target?.let { workspace.collections.change(it.id, form::into) }
            val added = if (change == null) workspace.collections.add(file.collection) else null
            undo += { if (change != null) workspace.collections.undo(change) else added?.let { workspace.collections.delete(it.id) } }
            workspace.open(change?.before?.id ?: added?.id)
            into += change?.before?.name ?: added?.name.orEmpty()
        }
        if (newMocks > 0 && mocking != null) {
            val before = mocking.replaceAll(form::into)
            undo += { mocking.replaceAll { before } }
            into += "Mocking"
        }
        leave()
        host.message("Imported into ${into.joinToString(" and ")}") { undo.forEach { it() } }
    }
    ToolBackHandler(::leave)
    Column(Modifier.fillMaxSize()) {
        ScreenBar("Import")
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            item { FileHead(file) }
            if (calls.isNotEmpty()) {
                item {
                    GroupTitle("Where should the calls go?")
                    ChoiceRow("New collection", target == null, { form.targetId = null }, workspace.collections.freeName(file.collection.name))
                    collections.orEmpty().forEach { ChoiceRow("Add to ${it.name}", it.id == form.targetId, { form.targetId = it.id }, "Only what it doesn't have yet") }
                }
            }
            val different = (callMatches + mockMatches).count { it == Match.Different }
            if (different > 0) item { Conflicts(form, different) }
            if (calls.isNotEmpty()) item { GroupTitle(counted(calls.size, "call")) }
            itemsIndexed(calls) { index, saved ->
                EntryRow(
                    "${saved.call.method} ${saved.call.address.path}",
                    saved.call.code,
                    saved.call.tone,
                    callMatches[index].takeIf {
                        target !=
                            null
                    },
                )
            }
            if (file.mocks.isNotEmpty()) {
                item {
                    GroupTitle(counted(file.mocks.size, "mock"))
                    if (mocking == null) Text("Mocking isn't available in this app, so they stay out.", color = InspectraTheme.colors.muted, style = InspectraTheme.small)
                    if (mocking != null && file.mocks.any { it.isOn }) {
                        SwitchRow(
                            "Switch them on like in the file",
                            "Otherwise they come in switched off, and the app keeps talking to its server",
                            form.turnsOn,
                            { form.turnsOn = it },
                        )
                    }
                }
            }
            itemsIndexed(file.mocks) { index, mock ->
                val tone = if (mock.answer.failure != null) Tone.Bad else toneOf(mock.answer.status)
                EntryRow("${mock.method ?: "Any"} ${mock.url}", mock.answer.summary(), tone, mockMatches[index])
            }
        }
        HorizontalDivider(color = InspectraTheme.colors.line)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolButton("Cancel", ::leave, Modifier.weight(1f))
            val what = listOfNotNull(counted(newCalls, "call").takeIf { newCalls > 0 }, counted(newMocks, "mock").takeIf { newMocks > 0 })
            ToolButton(if (what.isEmpty()) "You have it all" else "Import ${what.joinToString(" and ")}", ::take, Modifier.weight(1.6f), isMain = true, isOn = what.isNotEmpty())
        }
    }
}

private val NoMocks = kotlinx.coroutines.flow.MutableStateFlow<List<Mock>?>(null)

@Composable
private fun FileHead(file: ImportFile) = Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    val colors = InspectraTheme.colors
    Icon(ToolIcons.File, contentDescription = null, Modifier.size(20.dp), colors.muted)
    Column {
        Text(file.name, style = InspectraTheme.strong)
        if (file.collection.note.isNotEmpty()) Text(file.collection.note)
        val hidden = if (file.hidden == 1) "1 value looked secret and is hidden now" else "${file.hidden} values looked secret and are hidden now"
        Text(if (file.hidden == 0) "Nothing in it looks secret" else hidden, color = if (file.hidden == 0) colors.muted else colors.of(Tone.Warning), style = InspectraTheme.small)
    }
}

@Composable
private fun Conflicts(form: ImportForm, count: Int) = Column {
    GroupTitle("$count ${if (count == 1) "is" else "are"} here already, with a different answer")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Conflict.entries.forEach { ChoiceChip(it.title, it == form.conflict, { form.conflict = it }) }
    }
}

@Composable
private fun EntryRow(
    title: String,
    answer: String,
    tone: Tone,
    match: Match?,
) = Column {
    val colors = InspectraTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(answer, color = colors.of(tone), style = InspectraTheme.small)
        }
        when (match) {
            Match.New -> Text("New", color = colors.of(Tone.Good), style = InspectraTheme.label)
            Match.Same -> Text("Here already", color = colors.muted, style = InspectraTheme.label)
            Match.Different -> Text("Different", color = colors.of(Tone.Warning), style = InspectraTheme.label)
            null -> Unit
        }
    }
    HorizontalDivider(color = colors.line)
}
