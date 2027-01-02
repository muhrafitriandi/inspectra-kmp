package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceChip
import io.github.muhrafitriandi.inspectra.core.ui.ComboField
import io.github.muhrafitriandi.inspectra.core.ui.GroupTitle
import io.github.muhrafitriandi.inspectra.core.ui.InputField
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.TextAction
import io.github.muhrafitriandi.inspectra.core.ui.ToolButton

/** Edits a saved call, or writes a new one. */
@Composable
internal fun CallEditor(workspace: Workspace, form: CallForm) = key(form) {
    val host = LocalToolHost.current
    val recorded by workspace.recorded.collectAsState()
    val all by workspace.collections.all.collectAsState()
    val collection = all?.firstOrNull { it.id == form.collectionId }

    fun leave() {
        workspace.callForm = null
        // Nothing asks before leaving, so nothing typed may be lost by it.
        if (form.isChanged()) host.message("Not saved") { workspace.callForm = form }
    }

    fun save() {
        val saved = form.toSaved() ?: return host.message(form.problem().orEmpty())
        val change = workspace.collections.change(form.collectionId) { now ->
            if (form.isNew) now.plusSaved(listOf(saved)) else now.mapCalls(listOf(saved.id)) { saved }
        }
        workspace.callForm = null
        // A copy of the open call stands in the list, not in the place of that call.
        if (form.isNew) workspace.savedId = null
        if (change == null) return host.message("The collection is gone, so nothing was saved")
        host.message(if (form.isNew) "Added to ${change.before.name}" else "Saved in ${change.before.name}") { workspace.collections.undo(change) }
    }
    ToolBackHandler(::leave)
    Column(Modifier.fillMaxSize()) {
        ScreenBar(if (form.isNew) "New saved call" else "Edit saved call")
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            form.newer(recorded)?.let { newer -> item(key = "newer") { Newer(newer) { form.take(newer) } } }
            item(key = "endpoint") { Endpoint(form) }
            item(key = "group") {
                GroupTitle("Group")
                GroupField(form.group, { form.group = it }, collection?.groups.orEmpty())
            }
            item(key = "side") {
                Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("Request", form.isRequest, { form.isRequest = true })
                    ChoiceChip("Response", !form.isRequest, { form.isRequest = false })
                }
            }
            if (!form.isRequest && !form.hasAnswer) {
                item(key = "no answer") {
                    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("This call got no answer.", color = InspectraTheme.colors.muted)
                        ToolButton("Write an answer", { form.hasAnswer = true })
                    }
                }
            } else {
                if (!form.isRequest) item(key = "status") { StatusField(form.status) { form.status = it } }
                val message = form.message
                item(key = "headers ${form.isRequest}") { HeadersField(message.headers, { message.headers = it }, message.headersNote()) }
                bodyEditor(message.body, host, message.bodyNote(), onField = { message.field = it })
            }
        }
        HorizontalDivider(color = InspectraTheme.colors.line)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolButton("Cancel", ::leave, Modifier.weight(1f))
            ToolButton(if (form.isNew) "Add" else "Save", ::save, Modifier.weight(1.6f), isMain = true)
        }
    }
    val message = form.message
    message.field?.let { field -> FieldSheet(message.body, field, onForm = { message.field = it }) }
}

@Composable
private fun Endpoint(form: CallForm) = Column {
    GroupTitle("Endpoint")
    val method = form.methodNote()
    ComboField(form.method, { form.method = it }, "Method", OneMethod, placeholder = "GET", isError = method?.isMistake == true)
    method?.let { NoteText(it) }
    val url = form.urlNote()
    InputField(
        form.url,
        { form.url = it },
        "Address",
        Modifier.fillMaxWidth().padding(top = 8.dp),
        placeholder = "https://api.example.com/v2/orders?status=open",
        isError = url != null,
        type = KeyboardType.Uri,
    )
    url?.let { NoteText(it) }
}

@Composable
private fun Newer(call: NetworkCall, onTake: () -> Unit) = Row(
    Modifier.padding(
        top = 8.dp,
    ).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(InspectraTheme.colors.surface).padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text("Recorded again at ${clockTime(call.startedAt)}", style = InspectraTheme.strong)
        Text("Answered ${listOfNotNull(call.code, call.codeName).joinToString(" ")}", color = InspectraTheme.colors.of(call.tone), style = InspectraTheme.small)
    }
    TextAction("Use it", onTake, tone = Tone.Info)
}
