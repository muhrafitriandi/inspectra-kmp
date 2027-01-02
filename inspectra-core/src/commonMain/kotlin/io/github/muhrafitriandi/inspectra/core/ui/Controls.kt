package io.github.muhrafitriandi.inspectra.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone

/**
 * The top of a screen. Back and Close are there by themselves.
 *
 * @param isFirst of its tool: on a wide window the hub beside it makes Back pointless.
 */
@InternalInspectraApi
@Composable
public fun ScreenBar(
    title: String,
    isFirst: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val host = LocalToolHost.current
    val hasBack = !(isFirst && host.isWide)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = if (hasBack) 4.dp else 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hasBack) IconAction(ToolIcons.Back, "Back", host::back)
        Text(
            title,
            Modifier.weight(1f).padding(start = if (hasBack) 4.dp else 0.dp).semantics { heading() },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = InspectraTheme.title,
        )
        actions()
        if (!host.isWide) IconAction(ToolIcons.Close, "Close Inspectra", host.close)
    }
}

@InternalInspectraApi
@Composable
public fun IconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Box(
        modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        Alignment.Center,
    ) { Icon(icon, contentDescription = null, Modifier.size(20.dp), tint) }
}

/** @param isMain the one action that the screen or the sheet is for. */
@InternalInspectraApi
@Composable
public fun ToolButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isMain: Boolean = false,
    isOn: Boolean = true,
) {
    val colors = InspectraTheme.colors
    val ink = if (isMain) colors.onInk else colors.ink
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .alpha(if (isOn) 1f else .4f)
            .background(if (isMain) colors.ink else colors.surface)
            .clickable(isOn, role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, Modifier.size(20.dp), ink) }
        Text(text, color = ink, style = InspectraTheme.strong)
    }
}

/** An action in plain text, such as "Clear all". */
@InternalInspectraApi
@Composable
public fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Info,
) {
    Box(
        modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 8.dp),
        Alignment.Center,
    ) { Text(text, color = InspectraTheme.colors.of(tone), style = InspectraTheme.label) }
}

/** The actions of a screen, where a thumb reaches them. */
@InternalInspectraApi
@Composable
public fun ActionBar(content: @Composable RowScope.() -> Unit) {
    Column {
        HorizontalDivider(color = InspectraTheme.colors.line)
        Row(Modifier.fillMaxWidth().padding(4.dp), content = content)
    }
}

@InternalInspectraApi
@Composable
public fun RowScope.BarAction(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp))
        Text(text, style = InspectraTheme.small)
    }
}

@InternalInspectraApi
@Composable
public fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
): Unit = InputField(
    query,
    onQuery,
    placeholder,
    modifier,
    placeholder = placeholder,
    leading = { Icon(ToolIcons.Search, contentDescription = null, Modifier.size(20.dp), InspectraTheme.colors.muted) },
) {
    trailing()
    if (query.isNotEmpty()) IconAction(ToolIcons.Close, "Clear the search", { onQuery("") })
}

/** @param label what a screen reader calls the field. What sighted people read stands above it, or in [placeholder]. */
@InternalInspectraApi
@Composable
public fun InputField(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    isError: Boolean = false,
    singleLine: Boolean = true,
    style: TextStyle = InspectraTheme.body,
    type: KeyboardType = KeyboardType.Ascii,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = InspectraTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val edge = when {
        isError -> colors.of(Tone.Bad)
        isFocused -> colors.of(Tone.Info)
        else -> Color.Transparent
    }
    BasicTextField(
        value,
        onValue,
        modifier.semantics { contentDescription = label },
        textStyle = style.copy(color = colors.ink),
        // The keyboard must not "correct" a URL or JSON.
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = type),
        singleLine = singleLine,
        cursorBrush = SolidColor(colors.ink),
        interactionSource = interaction,
    ) { field ->
        Row(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surface)
                .border(2.dp, edge, RoundedCornerShape(10.dp))
                .heightIn(min = 44.dp)
                .padding(start = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Box(Modifier.weight(1f).padding(vertical = 10.dp).padding(end = 8.dp)) {
                if (value.isEmpty()) Text(placeholder, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
                field()
            }
            trailing()
        }
    }
}

/** The name of a group of rows. */
@InternalInspectraApi
@Composable
public fun GroupTitle(text: String, modifier: Modifier = Modifier): Unit = Text(
    text,
    modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
    color = InspectraTheme.colors.muted,
    style = InspectraTheme.label,
)

/** One of several, of which exactly one counts. */
@InternalInspectraApi
@Composable
public fun ChoiceRow(
    text: String,
    isChosen: Boolean,
    onClick: () -> Unit,
    note: String? = null,
) {
    Row(
        Modifier.fillMaxWidth().selectable(isChosen, role = Role.RadioButton, onClick = onClick).heightIn(min = 52.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tick(isChosen, isRound = true)
        Column {
            Text(text)
            note?.let { Text(it, color = InspectraTheme.colors.muted, style = InspectraTheme.small) }
        }
    }
}

/** The mark of a box that is or isn't ticked. The row around it says so to a screen reader. */
@InternalInspectraApi
@Composable
public fun Tick(isOn: Boolean, isRound: Boolean = false) {
    val colors = InspectraTheme.colors
    val shape = if (isRound) CircleShape else RoundedCornerShape(6.dp)
    Box(
        Modifier.size(22.dp).clip(shape).background(if (isOn) colors.ink else Color.Transparent).border(2.dp, if (isOn) colors.ink else colors.muted, shape),
        Alignment.Center,
    ) { if (isOn) Icon(ToolIcons.Check, contentDescription = null, Modifier.size(14.dp), colors.onInk) }
}

/** A word on a filled ground, such as "mock". */
@InternalInspectraApi
@Composable
public fun Tag(text: String, tone: Tone): Unit = Text(
    text,
    Modifier.clip(RoundedCornerShape(4.dp)).background(InspectraTheme.colors.fillOf(tone)).padding(horizontal = 6.dp),
    color = Color.White,
    style = InspectraTheme.small,
)

/** A quiet [Tag], such as the label of a collection. */
@InternalInspectraApi
@Composable
public fun NoteTag(text: String): Unit = Text(
    text,
    Modifier.clip(RoundedCornerShape(6.dp)).background(InspectraTheme.colors.surface).padding(horizontal = 8.dp, vertical = 2.dp),
    style = InspectraTheme.label,
)

/** The parts of a tool, under its title. */
@InternalInspectraApi
@Composable
public fun ToolTabs(
    titles: List<String>,
    chosen: Int,
    onChoose: (Int) -> Unit,
) {
    val colors = InspectraTheme.colors
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).selectableGroup()) {
            titles.forEachIndexed { index, title ->
                val isChosen = index == chosen
                Box(
                    Modifier
                        .weight(1f)
                        .selectable(isChosen, role = Role.Tab) { onChoose(index) }
                        .drawBehind { if (isChosen) drawRect(colors.ink, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx())) }
                        .heightIn(min = 44.dp),
                    Alignment.Center,
                ) { Text(title, color = if (isChosen) colors.ink else colors.muted, maxLines = 1, style = InspectraTheme.label) }
            }
        }
        HorizontalDivider(color = colors.line)
    }
}

/** In place of a list that has nothing to show: why, and what to do about it. */
@InternalInspectraApi
@Composable
public fun EmptyNote(text: String, action: (@Composable () -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(text, color = InspectraTheme.colors.muted, textAlign = TextAlign.Center)
        action?.invoke()
    }
}
