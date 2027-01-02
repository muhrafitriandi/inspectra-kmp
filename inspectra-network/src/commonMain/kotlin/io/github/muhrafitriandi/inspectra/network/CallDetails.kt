package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CallDetails(call: NetworkCall, onMock: (() -> Unit)?) {
    var showRequest by rememberSaveable { mutableStateOf(false) }
    val headers = if (showRequest) call.requestHeaders else call.responseHeaders
    val body = if (showRequest) call.requestBody else call.responseBody
    // A large body takes a moment to spread out.
    val lines by produceState(emptyList<String>(), body?.text) {
        value = emptyList()
        value = withContext(Dispatchers.Default) { body?.text?.let(::readableLines).orEmpty() }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item { Overview(call) }
        item {
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!showRequest, { showRequest = false }, { Text("Response") })
                FilterChip(showRequest, { showRequest = true }, { Text("Request") })
            }
        }
        item {
            FlowRow(Modifier.padding(horizontal = 4.dp)) {
                if (onMock != null && call.outcome != Outcome.InProgress) TextButton(onMock) { Text("Mock this call") }
                CopyButton("Copy as cURL", call.toCurl())
                body?.text?.let { CopyButton("Copy body", it) }
            }
        }
        item { Title("Headers") }
        if (headers.isEmpty()) item { Note("None") }
        items(headers) { (name, value) -> Code("$name: $value") }
        item { Title("Body") }
        when {
            body == null -> item { Note("No response") }
            body.note != null -> item { Note(listOfNotNull(body.note, body.size?.let(::sizeText)).joinToString(" · ")) }
            body.text == null -> item { Note("Empty") }
            else -> items(lines) { Code(it) }
        }
    }
}

@Composable
private fun Overview(call: NetworkCall) {
    Column(Modifier.padding(16.dp)) {
        Text(call.summary(), color = call.color(), style = MaterialTheme.typography.titleMedium)
        Text(call.url, style = MaterialTheme.typography.bodyLarge)
        Text("Started at ${clockTime(call.startedAt)}", style = MaterialTheme.typography.bodySmall)
        (call.outcome as? Outcome.Failed)?.let { Text(it.reason, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun CopyButton(label: String, text: String) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember(text) { mutableStateOf(false) }
    TextButton(
        {
            scope.launch {
                clipboard.setClipEntry(textClip(text))
                copied = true
            }
        },
    ) { Text(if (copied) "Copied" else label) }
}

@Composable
private fun Title(text: String) = Text(
    text,
    Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    style = MaterialTheme.typography.titleSmall,
)

@Composable
private fun Note(text: String) = Text(text, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun Code(text: String) = Text(text, Modifier.fillMaxWidth().padding(horizontal = 16.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
