package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ui.ComboField
import io.github.muhrafitriandi.inspectra.core.ui.FormBar
import io.github.muhrafitriandi.inspectra.core.ui.InputField
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.Segments
import io.github.muhrafitriandi.inspectra.core.ui.ToolButton
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import io.github.muhrafitriandi.inspectra.core.ui.WhyNote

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
        FormRows {
            form.newer(recorded)?.let { newer -> item(key = "newer") { Newer(newer) { form.take(newer) } } }
            item(key = "endpoint") { Endpoint(form) }
            item(key = "group") {
                FormTitle("Group")
                GroupField(form.group, { form.group = it }, collection?.groups.orEmpty(), "For example Checkout")
            }
            item(key = "side") { Segments(listOf("Request", "Response"), if (form.isRequest) 0 else 1, { form.isRequest = it == 0 }, Modifier.padding(top = 10.dp)) }
            if (!form.isRequest && !form.hasAnswer) {
                item(key = "no answer") {
                    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        WhyNote("This call got no answer when it was saved.", Tone.Bad)
                        ToolButton("Write an answer", { form.hasAnswer = true })
                    }
                }
            } else {
                if (!form.isRequest) item(key = "status") { StatusField(form.status) { form.status = it } }
                val message = form.message
                bodyEditor(message.body, host, message.bodyNote(), onField = { message.field = it })
                item(key = "headers ${form.isRequest}") { HeadersField(message.headers, { message.headers = it }, message.headersNote()) }
            }
        }
        FormBar(if (form.isNew) "Add to ${collection?.name ?: "the collection"}" else "Save", ::leave, ::save)
    }
    val message = form.message
    message.field?.let { field -> FieldSheet(message.body, field, onForm = { message.field = it }) }
}

@Composable
private fun Endpoint(form: CallForm) = Column {
    FormTitle("Endpoint", isFirst = true)
    val method = form.methodNote()
    ComboField(form.method, { form.method = it }, "Method", OneMethod, placeholder = "GET", isError = method?.isMistake == true)
    method?.let { NoteText(it) }
    val url = form.urlNote()
    InputField(
        form.url,
        { form.url = it },
        "Address",
        Modifier.fillMaxWidth().padding(top = 10.dp),
        placeholder = "https://api.example.com/v2/orders?status=open",
        isError = url != null,
        type = KeyboardType.Uri,
    )
    url?.let { NoteText(it) }
}

@Composable
private fun Newer(call: NetworkCall, onTake: () -> Unit) = Row(
    Modifier.padding(top = 10.dp).fillMaxWidth().background(InspectraTheme.colors.surface, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(ToolIcons.Again, contentDescription = null, Modifier.size(20.dp))
    Column(Modifier.weight(1f)) {
        Text("Recorded again at ${clockTime(call.startedAt)}", style = InspectraTheme.strong)
        val answer = listOfNotNull(call.code, call.codeName).joinToString(" ")
        Text("Answered $answer. Use it in place of this one.", color = InspectraTheme.colors.muted, style = InspectraTheme.small)
    }
    ToolButton("Use it", onTake)
}
