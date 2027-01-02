package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import io.github.muhrafitriandi.inspectra.core.ui.GroupTitle
import io.github.muhrafitriandi.inspectra.core.ui.InputField
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.TextAction
import io.github.muhrafitriandi.inspectra.core.ui.TickChip
import io.github.muhrafitriandi.inspectra.core.ui.ToolButton
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import io.github.muhrafitriandi.inspectra.core.ui.ToolSwitch

@Composable
internal fun CollectionList(workspace: Workspace, all: List<CallCollection>) = Column(Modifier.fillMaxSize()) {
    val host = LocalToolHost.current
    var label by rememberSaveable { mutableStateOf<String?>(null) }
    var isNew by rememberSaveable { mutableStateOf(false) }
    val labels = all.flatMap { it.labels }.distinct().sorted()
    val shown = if (label in labels) all.filter { label in it.labels } else all
    if (labels.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
            item { Text("Hold a collection to rename, share or delete it.", Modifier.padding(16.dp), InspectraTheme.colors.muted, style = InspectraTheme.small) }
        }
    }
    ActionBar {
        BarAction(ToolIcons.Plus, "New", { isNew = true })
        BarAction(ToolIcons.File, "Import", { workspace.import(host) })
    }
    if (isNew) NewCollectionSheet(workspace, onDismiss = { isNew = false })
}

@Composable
internal fun CollectionRow(
    workspace: Workspace,
    collection: CallCollection,
    hasSwitch: Boolean = false,
) {
    val playing by workspace.playBack.current.collectAsState()
    val isPlaying = playing?.id == collection.id && workspace.mocking != null
    val play = workspace.rememberPlay()
    val colors = InspectraTheme.colors
    var isHeld by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (workspace.collectionId == collection.id) colors.surface else Color.Transparent)
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = "Rename, share or delete",
                    onLongClick = { isHeld = true },
                    onClick = { workspace.open(collection.id) },
                ).heightIn(min = 62.dp)
                .padding(start = 16.dp, end = if (hasSwitch) 12.dp else 16.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(collection.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = InspectraTheme.strong)
                val groups = collection.groups.filter { it.isNotEmpty() }
                val inside = if (groups.isEmpty()) "" else ": ${groups.joinToString()}"
                Text("${counted(collection.calls.size, "call")}$inside", color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis, style = InspectraTheme.small)
                if (collection.isCollecting) Text("Collecting while you use the app", color = colors.of(Tone.Good), style = InspectraTheme.label)
                if (isPlaying) Text("Playing back", color = colors.of(Tone.Active), style = InspectraTheme.label)
            }
            Icon(ToolIcons.Forward, contentDescription = null, Modifier.size(18.dp), colors.muted)
            if (hasSwitch) ToolSwitch(isPlaying, { play(collection, it) }, "Play back ${collection.name}")
        }
        HorizontalDivider(color = colors.line)
    }
    if (isHeld) HoldSheet(workspace, collection, onDismiss = { isHeld = false })
}

@Composable
private fun HoldSheet(
    workspace: Workspace,
    collection: CallCollection,
    onDismiss: () -> Unit,
) {
    var isEdited by rememberSaveable { mutableStateOf(false) }
    val delete = workspace.rememberDelete()
    if (isEdited) return EditCollectionSheet(workspace, collection, onDismiss)
    Sheet(collection.name, onDismiss) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolButton("Name, note and labels", { isEdited = true }, Modifier.fillMaxWidth(), ToolIcons.Edit)
            ToolButton("Share", {
                onDismiss()
                workspace.share(ShareForm(collection))
            }, Modifier.fillMaxWidth(), ToolIcons.Share)
            ToolButton("Delete", {
                onDismiss()
                delete(collection)
            }, Modifier.fillMaxWidth(), ToolIcons.Trash)
        }
    }
}

@Composable
private fun NewCollectionSheet(workspace: Workspace, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Sheet("New collection", onDismiss, footer = {
        ToolButton("Create", {
            onDismiss()
            workspace.collections.add(CallCollection(0, name.trim().ifEmpty { "My calls" }))?.let { workspace.open(it.id) }
        }, Modifier.fillMaxWidth(), isMain = true)
    }) {
        GroupTitle("Name")
        InputField(name, { name = it }, "Name", Modifier.fillMaxWidth(), placeholder = "Such as Sprint 10, or Checkout", type = KeyboardType.Text)
        Text(
            "Turn on collecting afterwards, and it fills itself while you use the app.",
            Modifier.padding(top = 8.dp),
            InspectraTheme.colors.muted,
            style = InspectraTheme.small,
        )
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
        ToolButton("Save", {
            addLabel()
            workspace.collections.change(collection.id) { it.copy(name = name.trim().ifEmpty { it.name }, note = note.trim(), labels = labels) }
            onDismiss()
        }, Modifier.fillMaxWidth(), isMain = true)
    }) {
        GroupTitle("Name")
        InputField(name, { name = it }, "Name", Modifier.fillMaxWidth(), type = KeyboardType.Text)
        GroupTitle("Note")
        InputField(note, { note = it }, "Note", Modifier.fillMaxWidth(), placeholder = "What is this collection for?", singleLine = false, type = KeyboardType.Text)
        GroupTitle("Labels: a sprint, a feature, anything")
        if (known.isNotEmpty()) {
            FlowRow(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                known.forEach { label -> TickChip(label, label in labels, { labels = if (label in labels) labels - label else labels + label }) }
            }
        }
        InputField(newLabel, { newLabel = it }, "New label", Modifier.fillMaxWidth(), placeholder = "Another label", type = KeyboardType.Text) {
            TextAction("Add", ::addLabel)
        }
    }
}
