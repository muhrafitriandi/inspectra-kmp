package io.github.muhrafitriandi.inspectra.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.Tone

/** One of a few short choices that stand side by side. */
@InternalInspectraApi
@Composable
public fun ChoiceChip(
    text: String,
    isChosen: Boolean,
    onClick: () -> Unit,
) {
    val colors = InspectraTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .clip(shape)
            .background(if (isChosen) colors.ink else colors.background)
            .border(1.dp, if (isChosen) colors.ink else colors.line, shape)
            .selectable(isChosen, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(text, color = if (isChosen) colors.onInk else colors.ink, style = InspectraTheme.label) }
}

/** One of several, of which any number can be on. */
@InternalInspectraApi
@Composable
public fun TickChip(
    text: String,
    isOn: Boolean,
    onToggle: () -> Unit,
) {
    val colors = InspectraTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .clip(shape)
            .background(if (isOn) colors.surface else colors.background)
            .border(1.dp, colors.line, shape)
            .toggleable(isOn, role = Role.Checkbox, onValueChange = { onToggle() })
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isOn) Icon(ToolIcons.Check, contentDescription = null, Modifier.size(14.dp))
        Text(text, color = if (isOn) colors.ink else colors.muted, style = InspectraTheme.label)
    }
}

@InternalInspectraApi
@Composable
public fun ToolSwitch(
    isOn: Boolean,
    onSwitch: (Boolean) -> Unit,
    label: String,
) {
    val colors = InspectraTheme.colors
    Switch(
        isOn,
        onSwitch,
        Modifier.semantics { contentDescription = label },
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.background,
            checkedTrackColor = colors.of(Tone.Active),
            uncheckedThumbColor = colors.muted,
            uncheckedTrackColor = colors.surface,
            uncheckedBorderColor = colors.muted,
        ),
    )
}

/** A setting: what it does stands under its name. */
@InternalInspectraApi
@Composable
public fun SwitchRow(
    title: String,
    note: String,
    isOn: Boolean,
    onSwitch: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = InspectraTheme.strong)
            Text(note, color = InspectraTheme.colors.muted, style = InspectraTheme.small)
        }
        ToolSwitch(isOn, onSwitch, title)
    }
}

/** A part that is closed until someone needs it. */
@InternalInspectraApi
@Composable
public fun FoldTitle(
    title: String,
    isOpen: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics {
                heading()
                stateDescription = if (isOpen) "Open" else "Closed"
            }.heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), InspectraTheme.colors.muted, style = InspectraTheme.label)
        Icon(if (isOpen) ToolIcons.Up else ToolIcons.Down, contentDescription = null, Modifier.size(18.dp), InspectraTheme.colors.muted)
    }
}

/** A usual value of a [ComboField]. */
@InternalInspectraApi
public class ComboOption(
    public val value: String,
    public val note: String,
    /** When it isn't the value itself, such as "Any" for an empty one. */
    public val title: String = value,
)

/** A field to type in that also offers the usual values. They never limit what someone can type. */
@InternalInspectraApi
@Composable
public fun ComboField(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    options: List<ComboOption>,
    placeholder: String = "",
    isError: Boolean = false,
    type: KeyboardType = KeyboardType.Ascii,
) {
    val colors = InspectraTheme.colors
    val focus = LocalFocusManager.current
    var isOpen by remember { mutableStateOf(false) }
    // All of them until someone types, or only the chosen one would show.
    var isTyped by remember { mutableStateOf(false) }

    fun close() {
        isOpen = false
        isTyped = false
    }
    val requester = remember { BringIntoViewRequester() }
    // At the end of the window, the list would open out of sight.
    LaunchedEffect(isOpen) {
        if (!isOpen) return@LaunchedEffect
        // Its size is known once it is drawn.
        withFrameNanos { }
        requester.bringIntoView()
    }
    // Losing the focus doesn't close it: a mouse takes the focus away when it is pressed, and the option would be gone before the click.
    Column(Modifier.bringIntoViewRequester(requester), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        InputField(
            value,
            {
                onValue(it)
                isTyped = true
                isOpen = true
            },
            label,
            Modifier.fillMaxWidth().onFocusChanged {
                if (it.isFocused) {
                    isOpen = true
                    isTyped = false
                }
            },
            placeholder = placeholder,
            isError = isError,
            type = type,
        ) {
            IconAction(if (isOpen) ToolIcons.Up else ToolIcons.Down, if (isOpen) "Hide the usual values" else "Show the usual values", { if (isOpen) close() else isOpen = true })
        }
        val query = value.trim()
        val shown = if (isTyped) options.filter { it.title.startsWith(query, ignoreCase = true) || it.note.contains(query, ignoreCase = true) } else options
        if (isOpen && shown.isNotEmpty()) {
            val state = rememberLazyListState(initialFirstVisibleItemIndex = maxOf(0, shown.indexOfFirst { it.value == query } - 1))
            val shape = RoundedCornerShape(10.dp)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 232.dp).clip(shape).border(1.dp, colors.line, shape), state) {
                items(shown, key = { it.value }) { option ->
                    val isChosen = option.value == query
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(isChosen, role = Role.RadioButton) {
                                onValue(option.value)
                                close()
                                focus.clearFocus()
                            }.heightIn(min = 46.dp)
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(option.title, style = InspectraTheme.strong)
                        Text(option.note, Modifier.weight(1f), colors.muted, style = InspectraTheme.small)
                        if (isChosen) Icon(ToolIcons.Check, contentDescription = null, Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
