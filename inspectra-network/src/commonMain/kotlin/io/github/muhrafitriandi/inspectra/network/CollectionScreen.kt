package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ui.ActionBar
import io.github.muhrafitriandi.inspectra.core.ui.BarAction
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceRow
import io.github.muhrafitriandi.inspectra.core.ui.EmptyNote
import io.github.muhrafitriandi.inspectra.core.ui.GroupTitle
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.MenuAction
import io.github.muhrafitriandi.inspectra.core.ui.MoreMenu
import io.github.muhrafitriandi.inspectra.core.ui.NoteTag
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.SwitchRow
import io.github.muhrafitriandi.inspectra.core.ui.TextAction
import io.github.muhrafitriandi.inspectra.core.ui.ToolButton
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons

/** One collection: its calls by group. */
@Composable
internal fun CollectionScreen(workspace: Workspace, collection: CallCollection) = key(collection.id) {
    // Null while nobody selects.
    var selected by rememberSaveable { mutableStateOf<List<Long>?>(null) }
    var sheet by rememberSaveable { mutableStateOf<CollectionSheet?>(null) }
    val delete = workspace.rememberDelete()
    val chosen = selected
    ToolBackHandler { if (selected != null) selected = null else workspace.open(null) }
    Column(Modifier.fillMaxSize()) {
        if (chosen == null) {
            ScreenBar(collection.name, isFirst = true) {
                MoreMenu(
                    listOfNotNull(
                        MenuAction(ToolIcons.Edit, "Name, note and labels") { sheet = CollectionSheet.Edit },
                        MenuAction(ToolIcons.Select, "Select calls") { selected = emptyList() }.takeIf { collection.calls.isNotEmpty() },
                        MenuAction(ToolIcons.Trash, "Delete collection") {
                            workspace.open(null)
                            delete(collection)
                        },
                    ),
                )
            }
        } else {
            val ids = collection.calls.map { it.id }
            SelectionBar(chosen.size, onDone = { selected = null }) {
                TextAction(if (chosen.size == ids.size) "None" else "All", { selected = if (chosen.size == ids.size) emptyList() else ids })
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            if (chosen == null) item(key = "head") { Head(workspace, collection, onEdit = { sheet = CollectionSheet.Edit }) }
            collection.groups.forEach { group ->
                val calls = collection.calls.filter { it.group == group }
                if (group.isNotEmpty() || collection.groups.size > 1) {
                    item(key = "group $group") { GroupHead(group, calls.map { it.id }, chosen) { selected = it } }
                }
                items(calls, key = { it.id }) { saved ->
                    SavedRow(
                        saved,
                        showsServer = workspace.mocking != null,
                        isTicked = chosen?.contains(saved.id),
                        onHold = { if (chosen == null) selected = listOf(saved.id) },
                        onClick = { if (chosen == null) workspace.savedId = saved.id else selected = if (saved.id in chosen) chosen - saved.id else chosen + saved.id },
                    )
                }
            }
            if (collection.calls.isEmpty()) item { EmptyNote("No calls yet. Add recorded ones, or write the first one yourself.") }
        }
        if (chosen == null) {
            ActionBar {
                BarAction(ToolIcons.Plus, "Add", { sheet = CollectionSheet.Add })
                if (collection.calls.isNotEmpty()) {
                    BarAction(ToolIcons.Select, "Select", { selected = emptyList() })
                    BarAction(ToolIcons.Share, "Share", { workspace.share(ShareForm(collection)) })
                }
            }
        } else {
            SavedActions(workspace, collection, collection.calls.filter { it.id in chosen }, onSheet = { sheet = it }, onDone = { selected = null })
        }
    }
    val picked = collection.calls.filter { it.id in chosen.orEmpty() }

    fun close() {
        sheet = null
    }
    when (sheet) {
        CollectionSheet.Edit -> EditCollectionSheet(workspace, collection, ::close)

        CollectionSheet.Add -> AddSheet(workspace, collection, onRecorded = { sheet = CollectionSheet.Recorded }, ::close)

        CollectionSheet.Recorded -> RecordedSheet(workspace, collection, ::close)

        CollectionSheet.Group -> GroupSheet(workspace, collection, picked, ::close) {
            close()
            selected = null
        }

        CollectionSheet.Copy -> CopySheet(workspace, collection, picked, ::close) {
            close()
            selected = null
        }

        null -> Unit
    }
}

private enum class CollectionSheet { Edit, Add, Recorded, Group, Copy }

@Composable
private fun Head(
    workspace: Workspace,
    collection: CallCollection,
    onEdit: () -> Unit,
) = Column {
    val colors = InspectraTheme.colors
    Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(collection.note.ifEmpty { "No note yet." }, Modifier.weight(1f), if (collection.note.isEmpty()) colors.muted else colors.ink)
        TextAction("Edit", onEdit)
    }
    if (collection.labels.isNotEmpty()) {
        FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            collection.labels.forEach { NoteTag(it) }
        }
    }
    collection.source?.let { source ->
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(ToolIcons.File, contentDescription = null, Modifier.size(16.dp), colors.muted)
            val edited = collection.calls.count { it.original != null }
            val text = if (edited == 0) "This is your own copy: change what you like." else "$edited edited here. Share it to hand over your version."
            Text("From $source. $text", color = colors.muted, style = InspectraTheme.small)
        }
    }
    HorizontalDivider(Modifier.padding(top = 4.dp), color = colors.line)
    SwitchRow(
        "Collect while I use the app",
        "Adds each new endpoint and status once",
        collection.isCollecting,
        { workspace.collections.collectInto(if (it) collection.id else null) },
        Modifier.padding(horizontal = 16.dp),
    )
    HorizontalDivider(color = colors.line)
    if (workspace.mocking != null) PlayBackSwitch(workspace, collection)
}

@Composable
private fun PlayBackSwitch(workspace: Workspace, collection: CallCollection) {
    val colors = InspectraTheme.colors
    val playing by workspace.playBack.current.collectAsState()
    val play = workspace.rememberPlay()
    SwitchRow(
        "Play back",
        "The app gets these answers instead of the server's",
        playing?.id == collection.id,
        { play(collection, it) },
        Modifier.padding(horizontal = 16.dp),
    )
    val missing = collection.calls.count { it.whyNotPlayed != null }
    if (missing > 0) {
        val text = "${if (missing == 1) "1 call goes" else "$missing calls go"} to the server meanwhile, because the answer isn't complete. Open it to see why."
        Text(text, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), colors.muted, style = InspectraTheme.small)
    }
    HorizontalDivider(color = colors.line)
}

@Composable
private fun GroupHead(
    group: String,
    ids: List<Long>,
    selected: List<Long>?,
    onSelect: (List<Long>) -> Unit,
) = Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    GroupTitle(group.ifEmpty { "Not grouped" }, Modifier.weight(1f))
    if (selected != null) {
        val isAll = selected.containsAll(ids)
        TextAction(if (isAll) "None of these" else "All of these", { onSelect(if (isAll) selected - ids.toSet() else (selected + ids).distinct()) })
    }
}

@Composable
internal fun SavedRow(
    saved: SavedCall,
    showsServer: Boolean,
    isTicked: Boolean?,
    onHold: (() -> Unit)?,
    onClick: () -> Unit,
) = CallRow(
    Found(saved.call),
    "",
    showHost = false,
    isOpen = false,
    isTicked = isTicked,
    time = listOf(
        if (saved.isHandmade) "Written by hand" else saved.call.savedTime(),
        if (showsServer && saved.whyNotPlayed != null) "the server answers" else "",
    ).filter { it.isNotEmpty() }.joinToString(),
    tag = if (saved.original != null) "edited" else null,
    onHold = onHold,
    onClick = onClick,
)

/** Empty when the file didn't say when it was. */
private fun NetworkCall.savedTime() = if (hasTime) localTime(startedAt, "d MMM, HH:mm") else ""

@Composable
private fun SavedActions(
    workspace: Workspace,
    collection: CallCollection,
    picked: List<SavedCall>,
    onSheet: (CollectionSheet) -> Unit,
    onDone: () -> Unit,
) {
    val host = LocalToolHost.current
    val changed = workspace.rememberChanged()

    fun act(action: () -> Unit): () -> Unit = { if (picked.isEmpty()) host.message("Pick at least one call") else action() }
    ActionBar {
        BarAction(ToolIcons.Group, "Group", act { onSheet(CollectionSheet.Group) })
        if (workspace.collections.all.value.orEmpty().size > 1) BarAction(ToolIcons.Copy, "Copy to", act { onSheet(CollectionSheet.Copy) })
        workspace.mocking?.let { mocking ->
            BarAction(
                ToolIcons.Mock,
                "Mock",
                act {
                    val made = mocking.mock(picked.map { it.call })
                    onDone()
                    host.message("${counted(made.size, "mock")} on") { made.forEach { mocking.delete(it.id) } }
                },
            )
        }
        BarAction(ToolIcons.Share, "Share", act { workspace.share(ShareForm(collection.copy(calls = picked))) })
        BarAction(
            ToolIcons.Trash,
            "Remove",
            act {
                onDone()
                val change = workspace.collections.change(collection.id) { all -> all.minusCalls(picked.map { it.id }) }
                changed("${counted(picked.size, "call")} removed", change)
            },
        )
    }
}

@Composable
private fun AddSheet(
    workspace: Workspace,
    collection: CallCollection,
    onRecorded: () -> Unit,
    onDismiss: () -> Unit,
) {
    val host = LocalToolHost.current
    Sheet("Add to ${collection.name}", onDismiss) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolButton("Recorded calls", onRecorded, Modifier.fillMaxWidth(), ToolIcons.Network)
            ToolButton("Write one yourself", {
                onDismiss()
                workspace.callForm = newCallForm(collection, workspace.recorded.value)
            }, Modifier.fillMaxWidth(), ToolIcons.Edit)
            ToolButton("Calls from a file", {
                onDismiss()
                workspace.import(host, collection.id)
            }, Modifier.fillMaxWidth(), ToolIcons.File)
        }
    }
}

/** What it doesn't have yet, one of each kind. */
@Composable
private fun RecordedSheet(
    workspace: Workspace,
    collection: CallCollection,
    onDismiss: () -> Unit,
) {
    val recorded by workspace.recorded.collectAsState()
    val changed = workspace.rememberChanged()
    val calls = remember(recorded, collection) { collection.missing(recorded.filterNot { it.isMocked }).take(50) }
    var ticked by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    val picked = calls.filter { it.id in ticked }
    Sheet("Recorded calls", onDismiss, footer = {
        ToolButton(if (picked.isEmpty()) "Add" else "Add ${counted(picked.size, "call")}", {
            onDismiss()
            changed(
                "${counted(picked.size, "call")} added to ${collection.name}",
                workspace.collections.change(collection.id) {
                    it.plus(picked.sortedBy { call -> call.startedAt })
                },
            )
        }, Modifier.fillMaxWidth(), isMain = true, isOn = picked.isNotEmpty())
    }) {
        if (calls.isEmpty()) Box(Modifier.fillMaxWidth()) { EmptyNote("${collection.name} has every kind of call that was recorded.") }
        calls.forEach { call ->
            CallRow(
                Found(call),
                "",
                showHost = false,
                isOpen = false,
                inset = 0.dp,
                isTicked = call.id in ticked,
                onClick = { ticked = if (call.id in ticked) ticked - call.id else ticked + call.id },
            )
        }
    }
}

@Composable
private fun GroupSheet(
    workspace: Workspace,
    collection: CallCollection,
    picked: List<SavedCall>,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    var group by rememberSaveable { mutableStateOf(picked.firstOrNull()?.group.orEmpty()) }
    val changed = workspace.rememberChanged()
    Sheet("Group for ${counted(picked.size, "call")}", onDismiss, footer = {
        ToolButton("Move", {
            val name = group.trim()
            val ids = picked.map { it.id }
            onDone()
            changed(
                "${counted(ids.size, "call")} moved to ${name.ifEmpty { "no group" }}",
                workspace.collections.change(collection.id) { all -> all.mapCalls(ids) { it.copy(group = name) } },
            )
        }, Modifier.fillMaxWidth(), isMain = true)
    }) { Column(Modifier.padding(top = 8.dp)) { GroupField(group, { group = it }, collection.groups) } }
}

@Composable
internal fun CopySheet(
    workspace: Workspace,
    from: CallCollection,
    picked: List<SavedCall>,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    val changed = workspace.rememberChanged()
    val all by workspace.collections.all.collectAsState()
    Sheet("Copy ${counted(picked.size, "call")} to", onDismiss) {
        all.orEmpty().filter { it.id != from.id }.forEach { target ->
            ChoiceRow(target.name, isChosen = false, {
                onDone()
                changed("${counted(picked.size, "call")} copied to ${target.name}", workspace.collections.change(target.id) { it.plusSaved(picked) })
            }, counted(target.calls.size, "call"))
        }
    }
}

private fun SavedCall.playFact(): String? {
    val reason = whyNotPlayed
    return when {
        reason != null -> "The server answers: $reason"
        call.unsure != null -> "Played anyway, although ${call.unsure}"
        else -> null
    }
}

/** A saved call looks like a recorded one, and can be changed. */
@Composable
internal fun SavedCallScreen(
    workspace: Workspace,
    collection: CallCollection,
    saved: SavedCall,
) {
    val changed = workspace.rememberChanged()
    var isCopied by rememberSaveable { mutableStateOf(false) }
    ToolBackHandler { workspace.savedId = null }

    fun edit(form: CallForm) {
        workspace.callForm = form
    }
    val original = saved.original
    val menu = listOfNotNull(
        MenuAction(ToolIcons.Plus, "Duplicate and edit") { edit(CallForm(collection.id, null, saved.call, saved.group)) },
        MenuAction(ToolIcons.Save, "Copy to another collection") { isCopied = true }.takeIf { workspace.collections.all.value.orEmpty().size > 1 },
        original?.let { MenuAction(ToolIcons.Compare, "Compare with before my changes") { workspace.compareForm = CompareForm(it, saved.call) } },
        original?.let {
            MenuAction(ToolIcons.Undo, "Undo my changes") {
                changed(
                    "As it was before your changes",
                    workspace.collections.change(collection.id) { all ->
                        all.mapCalls(listOf(saved.id)) { it.copy(call = original, original = null) }
                    },
                )
            }
        },
        if (workspace.mocking == null || saved.call.unsure == null) {
            null
        } else {
            MenuAction(ToolIcons.Play, if (saved.isPlayedAnyway) "Let the server answer" else "Play back anyway") {
                changed(
                    if (saved.isPlayedAnyway) "The server answers this call" else "Played back as it is",
                    workspace.collections.change(collection.id) { all -> all.mapCalls(listOf(saved.id)) { it.copy(isPlayedAnyway = !saved.isPlayedAnyway) } },
                )
            }
        },
        MenuAction(ToolIcons.Trash, "Remove from collection") {
            workspace.savedId = null
            changed("Removed from ${collection.name}", workspace.collections.change(collection.id) { all -> all.minusCalls(listOf(saved.id)) })
        },
    )
    val facts = listOfNotNull(
        "Saved in" to collection.name,
        saved.group.takeIf { it.isNotEmpty() }?.let { "Group" to it },
        if (saved.isHandmade) "Source" to "Written by hand" else null,
        if (original != null) "Changed" to "Edited after it was saved" else null,
        if (workspace.mocking == null) null else saved.playFact()?.let { "Play back" to it },
    )
    CallDetails(saved.call, workspace, facts, saved.call.compareActions(workspace) + menu, isSaved = true) {
        BarAction(ToolIcons.Edit, "Edit", { edit(CallForm(collection.id, saved, saved.call, saved.group)) })
        BarAction(ToolIcons.Share, "Share", { workspace.share(ShareForm(listOf(saved.call), saved.call.label)) })
        if (workspace.mocking != null) BarAction(ToolIcons.Mock, "Mock", { workspace.mock(saved.call) })
    }
    if (isCopied) CopySheet(workspace, collection, listOf(saved), onDismiss = { isCopied = false }) { isCopied = false }
}
