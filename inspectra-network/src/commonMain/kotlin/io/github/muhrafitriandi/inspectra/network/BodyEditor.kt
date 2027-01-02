package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolHost
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceChip
import io.github.muhrafitriandi.inspectra.core.ui.GroupTitle
import io.github.muhrafitriandi.inspectra.core.ui.IconAction
import io.github.muhrafitriandi.inspectra.core.ui.InputField
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.ToolButton
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import io.github.muhrafitriandi.inspectra.core.ui.ToolSwitch

/**
 * The rows of an editor for [body]: as fields or as JSON.
 *
 * @param note what the app will get, when that isn't the text itself.
 * @param onField opens the [FieldSheet].
 */
internal fun LazyListScope.bodyEditor(
    body: BodyState,
    host: ToolHost,
    note: FieldNote?,
    onField: (FieldForm) -> Unit,
) {
    item(key = "body title") {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            GroupTitle("Body", Modifier.weight(1f))
            ChoiceChip("Fields", !body.isJson, { body.isJson = false })
            ChoiceChip("JSON", body.isJson, { body.isJson = true })
        }
    }
    note?.let { item(key = "body note") { NoteText(it) } }
    if (body.isJson) {
        jsonEditor(body)
        return
    }
    val empty = body.text.isBlank()
    if (body.rows.isEmpty()) {
        item(key = "no fields") {
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when {
                    empty -> Text("There is no body yet.", color = InspectraTheme.colors.muted)
                    body.isSingleValue -> Text("This body is a single value. Change it in JSON.", color = InspectraTheme.colors.muted)
                    else -> Text("It can't be shown as fields because of the mistake. Nothing is lost.", color = InspectraTheme.colors.muted)
                }
                if (empty) {
                    AddButton("Add field", null) { onField(body.newIn(emptyList())) }
                    AddButton("Start with a list", null) { host.changed(body, body.startList()) }
                } else {
                    ToolButton("Change it in JSON", { body.isJson = true })
                }
            }
        }
    }
    items(body.rows, key = { "${it::class.simpleName} ${it.path}" }, contentType = { it::class }) { row ->
        when (row) {
            is EditRow.Value -> ValueRow(row, body) { body.edit(row.path)?.let(onField) }

            is EditRow.Group -> GroupRow(row, onToggle = { body.toggle(row) }, onMore = { body.edit(row.path)?.let(onField) })

            is EditRow.Add -> Row(Modifier.padding(start = indent(row.depth))) {
                AddButton(if (row.isList) "Add item" else "Add field", row.path.lastOrNull()?.let { step -> step.toIntOrNull()?.let { "item ${it + 1}" } ?: step }) {
                    val added = if (row.isList) body.addLikeLast(row.path) else null
                    if (added == null) onField(body.newIn(row.path)) else host.changed(body, added)
                }
            }
        }
    }
}

/** Says what happened, with a way back. */
internal fun ToolHost.changed(body: BodyState, change: BodyState.Change?) {
    if (change == null) return
    message(change.message) { if (!body.undo(change)) message("The body has changed since, so nothing was undone") }
}

private fun LazyListScope.jsonEditor(body: BodyState) {
    if (body.text.length <= EDITABLE) {
        item(key = "json") {
            InputField(
                body.text,
                { body.text = it },
                "Body",
                Modifier.fillMaxWidth().padding(top = 6.dp),
                placeholder = "Empty. Type or paste JSON",
                singleLine = false,
                style = InspectraTheme.code,
                type = KeyboardType.Text,
            )
        }
        return
    }
    item(key = "json note") {
        // A text field lays out all of its text at once, which would freeze the app.
        Text("${body.text.length} characters are too many to type in. Change them in Fields.", Modifier.padding(vertical = 6.dp), InspectraTheme.colors.muted)
    }
    val lines = body.text.lineSequence().flatMap { it.chunked(LONG).ifEmpty { listOf("") } }.toList()
    items(lines.size, key = { "line $it" }, contentType = { "line" }) { Text(lines[it], style = InspectraTheme.code) }
}

@Composable
internal fun NoteText(note: FieldNote, modifier: Modifier = Modifier) = Text(
    note.text,
    modifier.padding(top = 4.dp),
    if (note.tone == Tone.Neutral) InspectraTheme.colors.muted else InspectraTheme.colors.of(note.tone),
    style = InspectraTheme.small,
)

private fun indent(depth: Int) = 14.dp * minOf(depth, 8)

@Composable
private fun AddButton(
    text: String,
    to: String?,
    onClick: () -> Unit,
) = Row(
    Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val ink = InspectraTheme.colors.of(Tone.Info)
    Icon(ToolIcons.Plus, contentDescription = null, Modifier.size(16.dp), ink)
    Text(text, color = ink, style = InspectraTheme.label)
    to?.let { Text("to $it", color = InspectraTheme.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = InspectraTheme.small) }
}

@Composable
private fun GroupRow(
    row: EditRow.Group,
    onToggle: () -> Unit,
    onMore: () -> Unit,
) {
    val colors = InspectraTheme.colors
    Row(Modifier.padding(start = indent(row.depth - 1), top = 4.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surface)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = if (row.isOpen) "Open" else "Closed" }
                .heightIn(min = 44.dp)
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(row.name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = InspectraTheme.label)
            Text(row.size, color = colors.muted, style = InspectraTheme.small)
            Icon(if (row.isOpen) ToolIcons.Up else ToolIcons.Down, contentDescription = null, Modifier.size(16.dp), colors.muted)
        }
        IconAction(ToolIcons.More, "Change or remove ${row.name}", onMore)
    }
}

@Composable
private fun ValueRow(
    row: EditRow.Value,
    body: BodyState,
    onMore: () -> Unit,
) {
    val host = LocalToolHost.current
    // What stands in the field: half a number isn't one yet, so the body waits for the rest.
    var typed by remember(row.path) { mutableStateOf(row.text) }
    var isFocused by remember { mutableStateOf(false) }
    val isWrong = row.type == FieldType.Number && !isJsonNumber(typed.trim())
    // The body changed in another way, such as with Undo.
    LaunchedEffect(row.text) { if (typed.trim() != row.text) typed = row.text }
    Row(Modifier.padding(start = indent(row.depth - 1), top = 4.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(.38f).padding(end = 8.dp)) {
            Text(row.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = InspectraTheme.code.copy(fontWeight = FontWeight.SemiBold))
            Text(row.type.title.lowercase(), color = InspectraTheme.colors.muted, style = InspectraTheme.small)
        }
        Row(Modifier.weight(.62f), verticalAlignment = Alignment.CenterVertically) {
            when {
                row.type == FieldType.YesNo -> {
                    Text(row.text, Modifier.weight(1f), style = InspectraTheme.code)
                    ToolSwitch(row.text == "true", { body.set(row.path, FieldType.YesNo.valueOf("$it")!!) }, row.name)
                }

                row.type == FieldType.Null -> Text("null", Modifier.weight(1f), InspectraTheme.colors.muted, style = InspectraTheme.code)

                row.text.length > EDITABLE_LINE -> Text("${row.text.take(200)}…", Modifier.weight(1f), maxLines = 3, style = InspectraTheme.code)

                else -> InputField(
                    typed,
                    { text ->
                        typed = text
                        row.type.valueOf(text)?.let { body.set(row.path, it) }
                    },
                    row.name,
                    Modifier.weight(1f).onFocusChanged {
                        // A number never turns into a text by itself: a typo would change what the app gets.
                        if (isFocused && !it.isFocused && isWrong) {
                            host.message(
                                if (typed.isBlank()) "A number can't be empty. To change the type, tap the dots" else "\"$typed\" isn't a number. To change the type, tap the dots",
                            )
                            typed = row.text
                        }
                        isFocused = it.isFocused
                    },
                    placeholder = if (row.type == FieldType.Number) "number" else "empty text",
                    isError = isWrong,
                    singleLine = '\n' !in row.text,
                    style = InspectraTheme.code,
                    type = if (row.type == FieldType.Number) KeyboardType.Decimal else KeyboardType.Text,
                )
            }
        }
        IconAction(ToolIcons.More, "Change or remove ${row.name}", onMore)
    }
}

/** Adds or changes one field or item. */
@Composable
internal fun FieldSheet(
    body: BodyState,
    form: FieldForm,
    onForm: (FieldForm?) -> Unit,
) {
    val host = LocalToolHost.current
    val isNew = form.key == null

    fun save(next: FieldForm?) {
        if (!form.canSave) return
        host.changed(body, body.apply(form))
        onForm(next)
    }
    val title = when {
        !isNew -> if (form.isItem) "Item ${form.key.toInt() + 1}" else form.key
        form.isItem -> "Add item"
        else -> "Add field"
    }
    Sheet(
        title,
        onDismiss = { onForm(null) },
        footer = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolButton(if (isNew) "Add" else "Done", { save(null) }, isMain = true, isOn = form.canSave)
                if (!isNew) {
                    ToolButton("Remove", {
                        host.changed(body, body.remove(form))
                        onForm(null)
                    }, icon = ToolIcons.Trash)
                } else if (!form.isItem) {
                    // The name of the one just added must not count as free.
                    ToolButton("Add, then another", {
                        save(null)
                        onForm(body.newIn(form.path))
                    }, isOn = form.canSave)
                }
            }
        },
    ) {
        val where = form.path.joinToString(" › ") { step -> step.toIntOrNull()?.let { "item ${it + 1}" } ?: step }
        Text("In ${where.ifEmpty { "the body" }}", color = InspectraTheme.colors.muted, style = InspectraTheme.small)
        if (!form.isItem) {
            val focus = remember(form) { FocusRequester() }
            GroupTitle("Name")
            InputField(form.name, { form.name = it }, "Name", Modifier.fillMaxWidth().focusRequester(focus), placeholder = "For example age", type = KeyboardType.Text)
            if (isNew) LaunchedEffect(focus) { focus.requestFocus() }
        }
        if (form.type == FieldType.Text || form.type == FieldType.Number) {
            GroupTitle("Value")
            InputField(form.typed, form::type, "Value", Modifier.fillMaxWidth(), singleLine = '\n' !in form.typed, type = KeyboardType.Text)
        }
        if (form.type == FieldType.YesNo) {
            GroupTitle("Value")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("true", form.typed == "true", { form.chooseYes(true) })
                ChoiceChip("false", form.typed != "true", { form.chooseYes(false) })
            }
        }
        GroupTitle("Type")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldType.entries.forEach { type -> ChoiceChip(type.title, form.type == type, { form.choose(type) }) }
        }
        form.warning()?.let { NoteText(FieldNote(it, Tone.Warning)) }
        form.problem()?.let { NoteText(FieldNote(it)) }
        val preview = form.value()?.let { value -> if (value.children().isEmpty()) value.toString().take(200) else sizeOf(value) }
        Text(preview.orEmpty(), Modifier.padding(top = 10.dp), InspectraTheme.colors.muted, maxLines = 3, style = InspectraTheme.code)
    }
}

/** In characters. */
private const val EDITABLE = 20_000
private const val EDITABLE_LINE = 5_000
