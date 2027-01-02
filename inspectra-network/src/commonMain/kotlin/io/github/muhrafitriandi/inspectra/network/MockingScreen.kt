package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.TextAction

@Composable
internal fun MockList(
    mocks: List<Mock>,
    onNew: () -> Unit,
    onOpen: (Mock) -> Unit,
    onSwitch: (Mock) -> Unit,
    onAllOff: () -> Unit,
) = Column(Modifier.fillMaxSize()) {
    ScreenBar("Mocking", isFirst = true) { if (mocks.any { it.isOn }) TextAction("All off", onAllOff) }
    LazyColumn(Modifier.fillMaxSize()) {
        item { Button(onNew, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Text("New mock") } }
        item {
            val text = if (mocks.isEmpty()) {
                "No mocks yet. Write one here, or open a call in Network and choose \"Mock\"."
            } else {
                "The first one from the top that is on and fits answers the call."
            }
            Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }
        items(mocks, key = { it.id }) { mock ->
            MockRow(mock, onOpen = { onOpen(mock) }, onSwitch = { onSwitch(mock) })
            HorizontalDivider()
        }
    }
}

@Composable
private fun MockRow(
    mock: Mock,
    onOpen: () -> Unit,
    onSwitch: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(mock.summary(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text(mock.url, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        }
        Switch(mock.isOn, { onSwitch() }, Modifier.semantics { contentDescription = "Use the mock for ${mock.url}" })
    }
}

/** Such as "POST · 500 · after 250 ms". */
private fun Mock.summary(): String {
    val answer = answer.failure?.label ?: answer.status.toString()
    val delay = this.answer.delayMillis.takeIf { it > 0 }?.let { "after $it ms" }
    return listOfNotNull(method ?: "Any method", answer, delay).joinToString(" · ")
}

private val MockFailure.label: String
    get() = when (this) {
        MockFailure.NoConnection -> "No connection"
        MockFailure.Timeout -> "Timeout"
    }

@Composable
internal fun MockEditor(
    form: MockForm,
    onSave: (Mock) -> Unit,
    onDelete: () -> Unit,
) = Column(Modifier.fillMaxSize()) {
    ScreenBar(if (form.isNew) "New mock" else "Mock")
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ form.toMock()?.let(onSave) ?: run { form.showErrors = true } }) { Text("Save") }
            if (!form.isNew) TextButton(onDelete) { Text("Delete") }
        }
        form.hint?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Field("URL", form.url, { form.url = it }, form.urlError.takeIf { form.showErrors } ?: "* stands for any text", form.showErrors && form.urlError != null)
        Field("Method", form.method, { form.method = it }, "Empty for any")
        Field("Request body contains", form.bodyContains, { form.bodyContains = it }, "Empty for any", type = KeyboardType.Text)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(form.failure == null, { form.failure = null }, { Text("Response") })
            MockFailure.entries.forEach { failure -> FilterChip(form.failure == failure, { form.failure = failure }, { Text(failure.label) }) }
        }
        NumberField("Delay in ms", form.delay, { form.delay = it }, form.delayError.takeIf { form.showErrors })
        if (form.failure == null) Response(form)
    }
}

@Composable
private fun Response(form: MockForm) {
    NumberField("Status", form.status, { form.status = it }, form.statusError.takeIf { form.showErrors })
    val headersError = form.headersError.takeIf { form.showErrors }
    Field("Headers", form.headers, { form.headers = it }, headersError ?: "One a line, such as X-Limit: 10", headersError != null, singleLine = false)
    if (form.body.length <= EDITABLE) {
        Field("Body", form.body, { form.body = it }, singleLine = false, type = KeyboardType.Text)
    } else {
        // A text field lays out all of its text at once, which would freeze the app.
        Text("The body has ${form.body.length} characters: too many to edit here. The mock sends it as it is.", style = MaterialTheme.typography.bodyMedium)
        TextButton({ form.body = "" }) { Text("Write another body") }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    error: String?,
) = Field(label, value, onValue, error, isError = error != null, type = KeyboardType.Number)

@Composable
private fun Field(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    note: String? = null,
    isError: Boolean = false,
    singleLine: Boolean = true,
    type: KeyboardType = KeyboardType.Ascii,
) = OutlinedTextField(
    value,
    onValue,
    Modifier.fillMaxWidth(),
    label = { Text(label) },
    supportingText = note?.let { { Text(it) } },
    isError = isError,
    singleLine = singleLine,
    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
    // The keyboard must not "correct" a URL or JSON.
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = type),
)

/** In characters. */
private const val EDITABLE = 20_000
