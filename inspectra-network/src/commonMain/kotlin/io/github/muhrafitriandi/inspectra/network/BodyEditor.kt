package io.github.muhrafitriandi.inspectra.network

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone
import io.github.muhrafitriandi.inspectra.core.ToolHost
import io.github.muhrafitriandi.inspectra.core.ui.Arrow
import io.github.muhrafitriandi.inspectra.core.ui.CHIP_IN_SHEET
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceChip
import io.github.muhrafitriandi.inspectra.core.ui.IconAction
import io.github.muhrafitriandi.inspectra.core.ui.InputField
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.Labelled
import io.github.muhrafitriandi.inspectra.core.ui.MainAction
import io.github.muhrafitriandi.inspectra.core.ui.OtherAction
import io.github.muhrafitriandi.inspectra.core.ui.Segments
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.SmallSegments
import io.github.muhrafitriandi.inspectra.core.ui.ToolButton
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import io.github.muhrafitriandi.inspectra.core.ui.ToolSwitch
import io.github.muhrafitriandi.inspectra.core.ui.WhyNote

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
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Body", Modifier.weight(1f).semantics { heading() }, InspectraTheme.colors.muted, style = InspectraTheme.label.copy(fontWeight = FontWeight.Bold))
            SmallSegments(listOf("Fields", "JSON"), if (body.isJson) 1 else 0) { body.isJson = it == 1 }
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
            Column(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
                when {
                    empty -> Text("There is no body yet.", color = InspectraTheme.colors.muted)
                    body.isSingleValue -> Text("This body is a single value. Change it in JSON.", color = InspectraTheme.colors.muted)
                    else -> WhyNote("It can't be shown as fields because of the mistake. Nothing is lost.", Tone.Bad)
                }
                if (empty) {
                    AddButton("Add field", null) { onField(body.newIn(emptyList())) }
                    AddButton("Start with a list", null) { host.changed(body, body.startList()) }
                } else {
                    ToolButton(if (body.isSingleValue) "Change it in JSON" else "Fix it in JSON", { body.isJson = true })
                }
            }
        }
    } else {
        item(key = "fields start") { HorizontalDivider(Modifier.padding(top = 10.dp), color = InspectraTheme.colors.line) }
    }
    items(body.rows, key = { "${it::class.simpleName} ${it.path}" }, contentType = { it::class }) { row ->
        when (row) {
            is EditRow.Value -> ValueRow(row, body) { body.edit(row.path)?.let(onField) }

            is EditRow.Group -> GroupRow(row, onToggle = { body.toggle(row) }, onMore = { body.edit(row.path)?.let(onField) })

            is EditRow.Add -> InGroup(row.depth, endsGroup = row.depth > 0) {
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
                Modifier.fillMaxWidth().padding(top = 10.dp),
                minLines = 5,
                placeholder = "Empty. Type or paste JSON",
                singleLine = false,
                style = TypedCode,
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
    modifier.padding(top = 6.dp),
    if (note.tone == Tone.Neutral) InspectraTheme.colors.muted else InspectraTheme.colors.of(note.tone),
    style = InspectraTheme.note,
)

/** Everything inside an object or a list stands beside a line, one for each level. */
@Composable
private fun InGroup(
    depth: Int,
    /** The last row of its group: a line under it closes that. */
    endsGroup: Boolean = false,
    content: @Composable () -> Unit,
) {
    val line = InspectraTheme.colors.line
    val levels = minOf(depth, 8)
    Box(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                repeat(levels) { drawRect(line, Offset((14 * it).dp.toPx(), 0f), Size(2.dp.toPx(), size.height)) }
                if (endsGroup) drawRect(line, Offset((14 * (levels - 1)).dp.toPx(), size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
            }.padding(start = 14.dp * levels),
    ) { content() }
}

@Composable
private fun AddButton(
    text: String,
    to: String?,
    onClick: () -> Unit,
) = Row(
    Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 44.dp).padding(end = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val ink = InspectraTheme.colors.of(Tone.Info)
    Icon(ToolIcons.Plus, contentDescription = null, Modifier.size(18.dp), ink)
    Text(text, color = ink, style = InspectraTheme.label)
    to?.let { Text("to $it", color = InspectraTheme.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = InspectraTheme.small) }
}

@Composable
private fun GroupRow(
    row: EditRow.Group,
    onToggle: () -> Unit,
    onMore: () -> Unit,
) = InGroup(row.depth - 1, endsGroup = false) {
    val colors = InspectraTheme.colors
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .clickable(role = Role.Button, onClick = onToggle)
                    .semantics { stateDescription = if (row.isOpen) "Open" else "Closed" }
                    .heightIn(min = 48.dp)
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Text(row.name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = InspectraTheme.strong)
                    Text(row.size, color = colors.muted, style = InspectraTheme.small)
                }
                Arrow(row.isOpen)
            }
            IconAction(ToolIcons.More, "Change or remove ${row.name}", onMore, tint = colors.muted)
        }
        if (!row.isOpen) HorizontalDivider(color = colors.line)
    }
}

@Composable
private fun ValueRow(
    row: EditRow.Value,
    body: BodyState,
    onMore: () -> Unit,
) {
    val host = LocalToolHost.current
    val colors = InspectraTheme.colors
    // What stands in the field: half a number isn't one yet, so the body waits for the rest.
    var typed by remember(row.path) { mutableStateOf(row.text) }
    var isFocused by remember { mutableStateOf(false) }
    val isWrong = row.type == FieldType.Number && !isJsonNumber(typed.trim())
    // The body changed in another way, such as with Undo.
    LaunchedEffect(row.text) { if (typed.trim() != row.text) typed = row.text }
    InGroup(row.depth - 1) {
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 47.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(.4f).padding(vertical = 4.dp)) {
                    Text(row.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = InspectraTheme.note)
                    Text(row.type.title.lowercase(), color = colors.muted, style = InspectraTheme.tiny)
                }
                Row(Modifier.weight(.6f), verticalAlignment = Alignment.CenterVertically) {
                    val style = InspectraTheme.field.copy(fontWeight = FontWeight.Medium)
                    val inset = Modifier.weight(1f).padding(horizontal = 6.dp)
                    when {
                        row.type == FieldType.YesNo -> {
                            Text(row.text, inset, style = style)
                            ToolSwitch(row.text == "true", { body.set(row.path, FieldType.YesNo.valueOf("$it")!!) }, row.name)
                        }

                        row.type == FieldType.Null -> Text("null", inset, colors.muted, style = style)

                        row.text.length > EDITABLE_LINE -> Text("${row.text.take(200)}…", inset, maxLines = 3, style = style)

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
                                    val problem = if (typed.isBlank()) "A number can't be empty" else "\"$typed\" isn't a number"
                                    host.message("$problem. To change the type, tap the dots")
                                    typed = row.text
                                }
                                isFocused = it.isFocused
                            },
                            placeholder = if (row.type == FieldType.Number) "number" else "empty text",
                            isError = isWrong,
                            singleLine = '\n' !in row.text,
                            style = style,
                            type = if (row.type == FieldType.Number) KeyboardType.Decimal else KeyboardType.Text,
                            isPlain = true,
                        )
                    }
                }
                IconAction(ToolIcons.More, "Change or remove ${row.name}", onMore, tint = colors.muted)
            }
            HorizontalDivider(color = colors.line)
        }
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
            if (!isNew) {
                OtherAction("Remove", {
                    host.changed(body, body.remove(form))
                    onForm(null)
                }, isDanger = true)
            } else if (!form.isItem) {
                // The name of the one just added must not count as free.
                OtherAction("Add, then another", {
                    save(null)
                    onForm(body.newIn(form.path))
                }, isOn = form.canSave)
            }
            MainAction(if (isNew) "Add" else "Done", { save(null) }, isOn = form.canSave)
        },
    ) {
        val colors = InspectraTheme.colors
        val where = form.path.joinToString(" › ") { step -> step.toIntOrNull()?.let { "item ${it + 1}" } ?: step }
        Text("In ${where.ifEmpty { "the body" }}", color = colors.muted, style = InspectraTheme.note)
        if (!form.isItem) {
            val focus = remember(form) { FocusRequester() }
            Labelled("Name") {
                InputField(form.name, { form.name = it }, "Name", Modifier.fillMaxWidth().focusRequester(focus), placeholder = "For example age", type = KeyboardType.Text)
            }
            if (isNew) LaunchedEffect(focus) { focus.requestFocus() }
        }
        if (form.type == FieldType.Text || form.type == FieldType.Number) {
            Labelled("Value") { InputField(form.typed, form::type, "Value", Modifier.fillMaxWidth(), singleLine = '\n' !in form.typed, type = KeyboardType.Text) }
        }
        if (form.type == FieldType.YesNo) {
            Labelled("Value") { Segments(listOf("true", "false"), if (form.typed == "true") 0 else 1, { form.chooseYes(it == 0) }) }
        }
        Labelled("Type") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FieldType.entries.forEach { type -> ChoiceChip(type.title, form.type == type, { form.choose(type) }, minHeight = CHIP_IN_SHEET) }
            }
        }
        form.warning()?.let { Text(it, color = colors.of(Tone.Warning), style = InspectraTheme.note) }
        form.problem()?.let { Text(it, color = colors.muted, style = InspectraTheme.note) }
        val preview = form.value()?.let { value -> if (value.children().isEmpty()) value.toString().take(200) else sizeOf(value) }
        if (!preview.isNullOrEmpty()) Text(preview, color = colors.muted, maxLines = 3, overflow = TextOverflow.Ellipsis, style = InspectraTheme.code)
    }
}

/** In characters. */
private const val EDITABLE = 20_000
private const val EDITABLE_LINE = 5_000
