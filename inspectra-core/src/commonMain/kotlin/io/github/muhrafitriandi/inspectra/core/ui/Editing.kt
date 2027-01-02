package io.github.muhrafitriandi.inspectra.core.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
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
    /** How many there are of it. */
    count: Int? = null,
    minHeight: Dp = CHIP,
    inset: Dp = 13.dp,
    isOn: Boolean = true,
): Unit = Chip(text, isChosen, Modifier.selectable(isChosen, isOn, role = Role.RadioButton, onClick = onClick), minHeight, count, inset = inset, isDimmed = !isOn)

/** One of several, of which any number can be on. */
@InternalInspectraApi
@Composable
public fun TickChip(
    text: String,
    isOn: Boolean,
    onToggle: () -> Unit,
): Unit = Chip(text, isOn, Modifier.toggleable(isOn, role = Role.Checkbox, onValueChange = { onToggle() }), CHIP_IN_SHEET, icon = ToolIcons.CheckInChip.takeIf { isOn })

private val CHIP = 40.dp

/** A sheet has less room. */
@InternalInspectraApi
public val CHIP_IN_SHEET: Dp = 38.dp

@Composable
private fun Chip(
    text: String,
    isOn: Boolean,
    action: Modifier,
    minHeight: Dp,
    count: Int? = null,
    icon: ImageVector? = null,
    inset: Dp = 13.dp,
    isDimmed: Boolean = false,
) {
    val colors = InspectraTheme.colors
    val ground by animateColorAsState(if (isOn) colors.ink else colors.background, InspectraMotion.quick())
    val ink = if (isOn) colors.onInk else colors.ink
    Row(
        Modifier
            .alpha(if (isDimmed) OFF else 1f)
            .clip(RoundedCornerShape(20.dp))
            .background(ground)
            .border(1.dp, if (isOn) colors.ink else colors.line, RoundedCornerShape(20.dp))
            .then(action)
            .heightIn(min = minHeight)
            .padding(horizontal = inset),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, Modifier.size(15.dp), ink) }
        Text(text, color = ink, style = InspectraTheme.note)
        count?.let { Text("$it", color = if (isOn) ink else colors.muted, style = InspectraTheme.note) }
    }
}

/** Two or three ways to look at the same thing, or to do it. */
@InternalInspectraApi
@Composable
public fun Segments(
    titles: List<String>,
    chosen: Int,
    onChoose: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Each as wide as its text, instead of all of the width. */
    isCompact: Boolean = false,
) {
    val colors = InspectraTheme.colors
    val ground = modifier.background(colors.surface, RoundedCornerShape(10.dp)).padding(3.dp).selectableGroup()
    val parts = @Composable {
        titles.forEachIndexed { index, title ->
            val isChosen = index == chosen
            val fill by animateColorAsState(if (isChosen) colors.background else colors.surface, InspectraMotion.quick())
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(fill)
                    .selectable(isChosen, role = Role.RadioButton) { onChoose(index) }
                    .heightIn(min = 38.dp)
                    .padding(horizontal = 10.dp),
                Alignment.Center,
            ) { Text(title, color = if (isChosen) colors.ink else colors.muted, maxLines = 1, style = if (isChosen) InspectraTheme.label else InspectraTheme.note) }
        }
    }
    if (isCompact) Row(ground) { parts() } else FairRow(ground.fillMaxWidth(), parts)
}

/** [Segments] for a small place: next to the title of what they change. */
@InternalInspectraApi
@Composable
public fun SmallSegments(
    titles: List<String>,
    chosen: Int,
    onChoose: (Int) -> Unit,
) {
    val colors = InspectraTheme.colors
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        titles.forEachIndexed { index, title ->
            val isChosen = index == chosen
            val fill by animateColorAsState(if (isChosen) colors.surface else colors.background, InspectraMotion.quick())
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(fill)
                    .selectable(isChosen, role = Role.RadioButton) { onChoose(index) }
                    .heightIn(min = 36.dp)
                    .padding(horizontal = 10.dp),
                Alignment.Center,
            ) { Text(title, color = if (isChosen) colors.ink else colors.muted, maxLines = 1, style = if (isChosen) InspectraTheme.label else InspectraTheme.note) }
        }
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
    val place by animateFloatAsState(if (isOn) 1f else 0f, InspectraMotion.quick())
    Box(
        Modifier
            .size(52.dp, 44.dp)
            .toggleable(isOn, remember { MutableInteractionSource() }, indication = null, role = Role.Switch, onValueChange = onSwitch)
            .semantics { contentDescription = label }
            .drawBehind {
                val track = Size(50.dp.toPx(), 30.dp.toPx())
                val top = (size.height - track.height) / 2
                drawRoundRect(lerp(colors.muted, colors.of(Tone.Good), place), Offset(0f, top), track, CornerRadius(track.height / 2))
                drawCircle(lerp(Color.White, colors.background, place), 12.dp.toPx(), Offset((15 + 20 * place).dp.toPx(), size.height / 2))
            },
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
    Column(Modifier.fillMaxWidth()) {
        Row(modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = InspectraTheme.strong)
                Text(note, color = InspectraTheme.colors.muted, style = InspectraTheme.small)
            }
            ToolSwitch(isOn, onSwitch, title)
        }
        HorizontalDivider(color = InspectraTheme.colors.line)
    }
}

/** A part that is closed until someone needs it. */
@InternalInspectraApi
@Composable
public fun FoldTitle(
    title: String,
    isOpen: Boolean,
    onToggle: () -> Unit,
    minHeight: Dp = 40.dp,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics {
                heading()
                stateDescription = if (isOpen) "Open" else "Closed"
            }.heightIn(min = minHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = InspectraTheme.label)
        Arrow(isOpen)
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
    /** What the value means, in the field after it. */
    meaning: String? = null,
    tone: Tone = Tone.Neutral,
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
    Column(Modifier.bringIntoViewRequester(requester), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
            meaning?.let {
                Text(
                    it,
                    Modifier.widthIn(max = 200.dp),
                    colors.of(tone),
                    textAlign = TextAlign.End,
                    style = InspectraTheme.note.copy(
                        lineHeight =
                        InspectraTheme.note.fontSize * 1.2f,
                    ),
                )
            }
            Box(
                Modifier
                    .size(40.dp, 44.dp)
                    .clickable(role = Role.Button) { if (isOpen) close() else isOpen = true }
                    .semantics { contentDescription = if (isOpen) "Hide the usual values" else "Show the usual values" },
                Alignment.Center,
            ) { Arrow(isOpen, Modifier.size(18.dp)) }
        }
        val query = value.trim()
        val shown = if (isTyped) options.filter { it.title.startsWith(query, ignoreCase = true) || it.note.contains(query, ignoreCase = true) } else options
        if (isOpen && shown.isNotEmpty()) {
            val state = rememberLazyListState(initialFirstVisibleItemIndex = maxOf(0, shown.indexOfFirst { it.value == query } - 1))
            val shape = RoundedCornerShape(12.dp)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 264.dp).clip(shape).border(1.dp, colors.line, shape), state, PaddingValues(4.dp)) {
                items(shown, key = { it.value }) { option ->
                    val isChosen = option.value == query
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .selectable(isChosen, role = Role.RadioButton) {
                                onValue(option.value)
                                close()
                                focus.clearFocus()
                            }.heightIn(min = 44.dp)
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(option.title, Modifier.widthIn(min = 44.dp), style = InspectraTheme.strong)
                        Text(option.note, Modifier.weight(1f), colors.muted, style = InspectraTheme.note)
                        if (isChosen) Icon(ToolIcons.Check, contentDescription = null, Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
