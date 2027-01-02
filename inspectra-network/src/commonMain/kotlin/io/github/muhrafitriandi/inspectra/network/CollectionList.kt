package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ui.ActionBar
import io.github.muhrafitriandi.inspectra.core.ui.BarAction
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceChip
import io.github.muhrafitriandi.inspectra.core.ui.EmptyNote
import io.github.muhrafitriandi.inspectra.core.ui.HoldMenu
import io.github.muhrafitriandi.inspectra.core.ui.InputField
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.Labelled
import io.github.muhrafitriandi.inspectra.core.ui.MainAction
import io.github.muhrafitriandi.inspectra.core.ui.MenuAction
import io.github.muhrafitriandi.inspectra.core.ui.ScrollingRow
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.TextAction
import io.github.muhrafitriandi.inspectra.core.ui.TickChip
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import io.github.muhrafitriandi.inspectra.core.ui.ToolSwitch
import io.github.muhrafitriandi.inspectra.core.ui.held
import io.github.muhrafitriandi.inspectra.core.ui.menuAnchor
import io.github.muhrafitriandi.inspectra.core.ui.rememberMenuAnchor
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

@Composable
internal fun CollectionList(workspace: Workspace, all: List<CallCollection>) = Column(Modifier.fillMaxSize()) {
    val host = LocalToolHost.current
    var label by rememberSaveable { mutableStateOf<String?>(null) }
    var isNew by rememberSaveable { mutableStateOf(false) }
    val labels = all.flatMap { it.labels }.distinct()
    val shown = if (label in labels) all.filter { label in it.labels } else all
    if (labels.isNotEmpty()) {
        ScrollingRow(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            ChoiceChip("All", label !in labels, { label = null })
            labels.forEach { ChoiceChip(it, it == label, { label = it }) }
        }
        HorizontalDivider(color = InspectraTheme.colors.line)
    }
    if (all.isEmpty()) {
        Box(Modifier.weight(1f)) { EmptyNote("No collections yet. Save calls from the list, or import a file.") }
    } else {
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.id }) { CollectionRow(workspace, it) }
            item { Text("Hold a collection to rename, share or delete it.", Modifier.padding(16.dp), InspectraTheme.colors.muted, style = InspectraTheme.note) }
        }
    }
    ActionBar {
        BarAction(ToolIcons.Plus, "New", { isNew = true })
        BarAction(ToolIcons.File, "Import", { workspace.import(host) })
    }
    if (isNew) NewCollectionSheet(workspace, onDismiss = { isNew = false })
}

/** @param hasSwitch in Mocking, where a collection is what the app gets, not what someone kept. */
@Composable
internal fun CollectionRow(
    workspace: Workspace,
    collection: CallCollection,
    hasSwitch: Boolean = false,
) {
    val playing by workspace.playBack.current.collectAsState()
    val isPlaying = playing?.id == collection.id && workspace.mocking != null
    val play = workspace.rememberPlay()
    val delete = workspace.rememberDelete()
    val colors = InspectraTheme.colors
    val anchor = rememberMenuAnchor()
    var isHeld by remember { mutableStateOf(false) }
    var isEdited by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .menuAnchor(anchor)
                .background(if (workspace.collectionId == collection.id) colors.surface else Color.Transparent)
                .held(isHeld)
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = "Rename, share or delete",
                    onLongClick = { isHeld = true },
                    onClick = { workspace.open(collection.id) },
                ).heightIn(min = if (hasSwitch) 64.dp else 61.dp)
                .padding(start = 16.dp, end = if (hasSwitch) 16.dp else 12.dp, top = if (hasSwitch) 10.dp else 8.dp, bottom = if (hasSwitch) 10.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(collection.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = if (hasSwitch) InspectraTheme.strong else InspectraTheme.rowTitle)
                val groups = collection.groups.filter { it.isNotEmpty() }
                val calls = counted(collection.calls.size, "call")
                Text(
                    when {
                        !hasSwitch -> listOfNotNull(calls, collection.source?.let { "from $it" }, collection.lastDay()).joinToString()
                        groups.isEmpty() -> calls
                        else -> "$calls: ${groups.inWords()}"
                    },
                    color = colors.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = InspectraTheme.small,
                )
                // In Mocking, the switch already says it.
                if (isPlaying && !hasSwitch) Text("Playing back", color = colors.of(Tone.Active), style = InspectraTheme.smallLabel)
                if (collection.isCollecting && !hasSwitch) Text("Collecting while you use the app", color = colors.of(Tone.Good), style = InspectraTheme.smallLabel)
            }
            Icon(ToolIcons.Forward, contentDescription = null, Modifier.size(18.dp), if (hasSwitch) colors.ink else colors.muted)
            if (hasSwitch) ToolSwitch(isPlaying, { play(collection, it) }, "Play back ${collection.name}")
        }
        HorizontalDivider(color = colors.line)
    }
    if (isHeld) {
        val actions = listOf(
            MenuAction(ToolIcons.Edit, "Name, note and labels") { isEdited = true },
            MenuAction(ToolIcons.Share, "Share") { workspace.share(ShareForm(collection)) },
            MenuAction(ToolIcons.Trash, "Delete collection", isDanger = true) { delete(collection) },
        )
        HoldMenu(anchor, collection.name, actions, onDismiss = { isHeld = false })
    }
    if (isEdited) EditCollectionSheet(workspace, collection, onDismiss = { isEdited = false })
}

/** When its newest call was made. Null without one that says so. */
private fun CallCollection.lastDay(): String? {
    val last = calls.map { it.call }.filter { it.hasTime }.maxOfOrNull { it.startedAt } ?: return null
    val now = Clock.System.now()

    fun isOn(daysAgo: Int) = localTime(last, DAY) == localTime(now - daysAgo.days, DAY)
    return when {
        isOn(0) -> "today"
        isOn(1) -> "yesterday"
        else -> (2..6).firstOrNull(::isOn)?.let { "$it days ago" } ?: localTime(last, "d MMM")
    }
}

private const val DAY = "yyyy-MM-dd"

@Composable
private fun NewCollectionSheet(workspace: Workspace, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Sheet("New collection", onDismiss, footer = {
        MainAction("Create", {
            onDismiss()
            workspace.collections.add(CallCollection(0, name.trim().ifEmpty { "My calls" }))?.let { workspace.open(it.id) }
        })
    }) {
        InputField(name, { name = it }, "Name", Modifier.fillMaxWidth(), placeholder = "Name, for example Sprint 11", type = KeyboardType.Text)
        Text("Turn on collecting afterwards, and it fills itself while you use the app.", color = InspectraTheme.colors.muted, style = InspectraTheme.note)
    }
}

@Composable
internal fun EditCollectionSheet(
    workspace: Workspace,
    collection: CallCollection,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(collection.name) }
    var note by rememberSaveable { mutableStateOf(collection.note) }
    var labels by rememberSaveable { mutableStateOf(collection.labels) }
    var newLabel by rememberSaveable { mutableStateOf("") }
    val known = (collection.labels + labels + workspace.collections.all.value.orEmpty().flatMap { it.labels }).distinct()

    fun addLabel() {
        val label = newLabel.trim()
        if (label.isNotEmpty() && label !in labels) labels = labels + label
        newLabel = ""
    }
    Sheet("Name, note and labels", onDismiss, footer = {
        MainAction("Done", {
            addLabel()
            workspace.collections.change(collection.id) { it.copy(name = name.trim().ifEmpty { it.name }, note = note.trim(), labels = labels) }
            onDismiss()
        })
    }) {
        InputField(name, { name = it }, "Name", Modifier.fillMaxWidth(), placeholder = "Name", type = KeyboardType.Text)
        Labelled("Note") {
            InputField(
                note,
                { note = it },
                "Note",
                Modifier.fillMaxWidth(),
                placeholder = "What is this collection for?",
                singleLine = false,
                minLines = 2,
                style = InspectraTheme.field.copy(lineHeight = InspectraTheme.field.fontSize * 1.5f),
                type = KeyboardType.Text,
            )
        }
        Labelled("Labels: sprint, feature, module, anything") {
            if (known.isNotEmpty()) {
                FlowRow(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    known.forEach { label -> TickChip(label, label in labels, { labels = if (label in labels) labels - label else labels + label }) }
                }
            }
            InputField(newLabel, { newLabel = it }, "New label", Modifier.fillMaxWidth(), placeholder = "Another label", type = KeyboardType.Text) {
                TextAction("Add", ::addLabel, Modifier.padding(end = 4.dp))
            }
        }
    }
}
