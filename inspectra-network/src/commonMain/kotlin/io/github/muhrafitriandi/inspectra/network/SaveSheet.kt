package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.ui.CHIP_IN_SHEET
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceChip
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceRow
import io.github.muhrafitriandi.inspectra.core.ui.InputField
import io.github.muhrafitriandi.inspectra.core.ui.Labelled
import io.github.muhrafitriandi.inspectra.core.ui.MainAction
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.SwitchRow

/** @property calls the finished ones that were picked, the newest first. */
internal class SaveForm(
    val calls: List<NetworkCall>,
    targetId: Long?,
    group: String = "",
) {
    /** Null for a new collection. */
    var targetId by mutableStateOf(targetId)
    var name by mutableStateOf("")
    var group by mutableStateOf(group)
    var isOneOfEach by mutableStateOf(calls.size > 1)

    /** In the order in which the app made them. */
    fun toSave(target: CallCollection?): List<NetworkCall> = (if (isOneOfEach) target.missing(calls) else calls).sortedBy { it.startedAt }
}

@Composable
internal fun SaveSheet(workspace: Workspace, form: SaveForm) {
    val host = LocalToolHost.current
    val collections = workspace.collections
    val all by collections.all.collectAsState()
    val target = all?.firstOrNull { it.id == form.targetId }
    val calls = form.toSave(target)

    fun save() {
        val count = counted(calls.size, "call")
        val already = form.calls.size - calls.size
        val rest = if (already > 0) ", $already ${if (already == 1) "was" else "were"} there already" else ""
        if (target == null) {
            val added = collections.add(CallCollection(0, form.name.trim().ifEmpty { "My calls" }).plus(calls, form.group.trim())) ?: return
            workspace.saved(added.id)
            host.message("$count saved in ${added.name}") { collections.delete(added.id) }
        } else {
            workspace.saved(target.id)
            if (calls.isEmpty()) return host.message(if (already == 1) "${target.name} has it already" else "${target.name} has them already")
            val change = collections.change(target.id) { it.plus(calls, form.group.trim()) } ?: return
            host.message("$count saved in ${target.name}$rest") { collections.undo(change) }
        }
    }
    Sheet("Save ${counted(form.calls.size, "call")}", onDismiss = { workspace.saveForm = null }, footer = {
        MainAction("Save", ::save)
    }) {
        Column {
            all.orEmpty().forEach { ChoiceRow(it.name, it.id == form.targetId, { form.targetId = it.id }, counted(it.calls.size, "call")) }
            ChoiceRow("New collection", target == null, { form.targetId = null })
        }
        if (target == null) {
            InputField(
                form.name,
                { form.name = it },
                "Name of the collection",
                Modifier.fillMaxWidth(),
                placeholder = "Name, for example Sprint 11",
                type = KeyboardType.Text,
            )
        }
        Labelled("Group") { GroupField(form.group, { form.group = it }, emptyList(), "For example Checkout") }
        if (form.calls.size > 1) SwitchRow("One example per endpoint and status", "${form.calls.size} selected, ${calls.size} saved", form.isOneOfEach, { form.isOneOfEach = it })
    }
}

/** Any text, or one of the [groups] that are there. */
@Composable
internal fun GroupField(
    group: String,
    onGroup: (String) -> Unit,
    groups: List<String>,
    placeholder: String,
) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    InputField(group, onGroup, "Group", Modifier.fillMaxWidth(), placeholder = placeholder, type = KeyboardType.Text)
    val named = groups.filter { it.isNotEmpty() }
    if (named.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            named.forEach { ChoiceChip(it, it == group, { onGroup(if (it == group) "" else it) }, minHeight = CHIP_IN_SHEET) }
        }
    }
}
