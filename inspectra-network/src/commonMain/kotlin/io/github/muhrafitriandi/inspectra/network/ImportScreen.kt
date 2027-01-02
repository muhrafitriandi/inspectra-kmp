package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceRow
import io.github.muhrafitriandi.inspectra.core.ui.FormBar
import io.github.muhrafitriandi.inspectra.core.ui.GroupTitle
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.Segments
import io.github.muhrafitriandi.inspectra.core.ui.SwitchRow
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
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { FileHead(file) }
            if (calls.isNotEmpty()) {
                item {
                    Title("Where should it go?")
                    Column(Modifier.padding(horizontal = 12.dp)) {
                        val all = if (calls.size == 1) "its one call" else "all ${calls.size} calls"
                        ChoiceRow("New collection", target == null, { form.targetId = null }, "${workspace.collections.freeName(file.collection.name)}, $all")
                        collections.orEmpty().forEach { ChoiceRow("Add to ${it.name}", it.id == form.targetId, { form.targetId = it.id }, "Only what it doesn't have yet") }
                    }
                }
            }
            val different = callMatches.count { it == Match.Different }
            val differentMocks = mockMatches.count { it == Match.Different }
            if (different + differentMocks > 0) {
                item {
                    val what = listOfNotNull(counted(different, "call").takeIf { different > 0 }, counted(differentMocks, "mock").takeIf { differentMocks > 0 })
                    Title("${what.inWords()} ${if (different + differentMocks == 1) "is" else "are"} in both, with a different answer")
                    Segments(Conflict.entries.map { it.title }, form.conflict.ordinal, { form.conflict = Conflict.entries[it] }, Modifier.padding(horizontal = 16.dp))
                }
            }
            if (file.mocks.isNotEmpty()) {
                item {
                    val inset = Modifier.padding(horizontal = 16.dp)
                    if (mocking ==
                        null
                    ) {
                        Text(
                            "Mocking isn't available in this app, so the mocks stay out.",
                            inset.padding(top = 12.dp),
                            InspectraTheme.colors.muted,
                            style = InspectraTheme.note,
                        )
                    }
                    if (mocking != null && file.mocks.any { it.isOn }) {
                        SwitchRow(
                            "Switch them on like in the file",
                            "Otherwise they come in switched off, and the app keeps talking to its server",
                            form.turnsOn,
                            { form.turnsOn = it },
                            inset,
                        )
                    }
                }
            }
            if (calls.isNotEmpty()) item { Title(if (file.mocks.isEmpty()) "In this file" else counted(calls.size, "call")) }
            itemsIndexed(calls) { index, saved ->
                val call = saved.call
                val name = buildAnnotatedString {
                    append("${call.method} ")
                    append(pathText(call.address))
                }
                EntryRow(name, null, callMatches[index].takeIf { target != null }, call.code, call.tone)
            }
            if (file.mocks.isNotEmpty()) item { Title(if (calls.isEmpty()) "In this file" else counted(file.mocks.size, "mock")) }
            itemsIndexed(file.mocks) { index, mock -> EntryRow(AnnotatedString("${mock.method ?: "Any method"} ${mock.url}"), mock.answer.summary(), mockMatches[index]) }
        }
        val what = listOfNotNull(counted(newCalls, "call").takeIf { newCalls > 0 }, counted(newMocks, "mock").takeIf { newMocks > 0 })
        FormBar(if (what.isEmpty()) "You have it all" else "Import ${what.joinToString(" and ")}", ::leave, ::take, isOn = what.isNotEmpty())
    }
}

@Composable
private fun Title(text: String) = GroupTitle(text, Modifier.padding(horizontal = 16.dp))

private val NoMocks = kotlinx.coroutines.flow.MutableStateFlow<List<Mock>?>(null)

@Composable
private fun FileHead(file: ImportFile) = Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
    val colors = InspectraTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(ToolIcons.File, contentDescription = null, Modifier.size(20.dp))
        Column {
            Text(file.name, style = InspectraTheme.strong)
            val note = file.collection.note
            Text(note.ifEmpty { "Nothing is taken over before you say so" }, color = colors.muted, style = InspectraTheme.small)
        }
    }
    val isClean = file.hidden == 0
    val hidden = if (file.hidden == 1) "1 value looked secret and is hidden now." else "${file.hidden} values looked secret and are hidden now."
    Text(
        if (isClean) "Nothing in it looks secret." else hidden,
        Modifier.fillMaxWidth().background(colors.tintOf(if (isClean) Tone.Good else Tone.Warning), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        style = InspectraTheme.note,
    )
}

/** @param answer stands at the end when there is no [match] to tell. */
@Composable
private fun EntryRow(
    title: AnnotatedString,
    note: String?,
    match: Match?,
    answer: String = "",
    tone: Tone = Tone.Neutral,
) = Column(Modifier.padding(horizontal = 16.dp)) {
    val colors = InspectraTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (note == null) 41.dp else 53.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = InspectraTheme.note)
            note?.let { Text(it, color = colors.muted, style = InspectraTheme.small) }
        }
        val (end, color) = when (match) {
            Match.New -> "New" to colors.of(Tone.Good)
            Match.Same -> "Already here" to colors.muted
            Match.Different -> "Differs" to colors.of(Tone.Warning)
            null -> answer to colors.of(tone)
        }
        Text(end, color = color, style = InspectraTheme.small.copy(fontWeight = FontWeight.Bold))
    }
    HorizontalDivider(color = colors.line)
}
