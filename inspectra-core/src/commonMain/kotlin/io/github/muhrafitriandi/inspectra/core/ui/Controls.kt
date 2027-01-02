package io.github.muhrafitriandi.inspectra.core.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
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
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = if (hasBack) 6.dp else 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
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

/** Narrower than a finger needs, because several stand side by side. The touch area reaches over the edge. */
@InternalInspectraApi
@Composable
public fun IconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 20.dp,
) {
    Box(
        modifier.size(40.dp, 44.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        Alignment.Center,
    ) { Icon(icon, contentDescription = null, Modifier.size(size), tint) }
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
): Unit = ButtonFace(text, onClick, modifier, icon, isMain, isOn, InspectraTheme.action, if (isMain) InspectraTheme.colors.onInk else InspectraTheme.colors.ink)

/** In the footer of a [Sheet]: what it is for, over all the width that is left. */
@InternalInspectraApi
@Composable
public fun RowScope.MainAction(
    text: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    isOn: Boolean = true,
): Unit = ButtonFace(text, onClick, Modifier.weight(1f), icon, isMain = true, isOn, InspectraTheme.label, InspectraTheme.colors.onInk)

/** In the footer of a [Sheet], before its [MainAction]: what else it can do. */
@InternalInspectraApi
@Composable
public fun OtherAction(
    text: String,
    onClick: () -> Unit,
    /** Takes something away. */
    isDanger: Boolean = false,
    isOn: Boolean = true,
): Unit = ButtonFace(text, onClick, Modifier, null, isMain = false, isOn, InspectraTheme.label, if (isDanger) InspectraTheme.colors.of(Tone.Bad) else InspectraTheme.colors.ink)

@Composable
private fun ButtonFace(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    icon: ImageVector?,
    isMain: Boolean,
    isOn: Boolean,
    style: TextStyle,
    ink: Color,
) = Row(
    modifier
        .alpha(if (isOn) 1f else OFF)
        .clip(RoundedCornerShape(10.dp))
        .background(if (isMain) InspectraTheme.colors.ink else InspectraTheme.colors.surface)
        .clickable(isOn, role = Role.Button, onClick = onClick)
        .heightIn(min = 44.dp)
        .padding(horizontal = 16.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
) {
    icon?.let { Icon(it, contentDescription = null, Modifier.size(20.dp), ink) }
    Text(text, color = ink, textAlign = TextAlign.Center, style = style.copy(lineHeight = style.fontSize * 1.2f))
}

/** How much is left of something that can't be used now. */
internal const val OFF = .45f

/** An action in plain text, such as "Clear all". */
@InternalInspectraApi
@Composable
public fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 4.dp),
        Alignment.Center,
    ) { Text(text, color = InspectraTheme.colors.of(Tone.Info), style = InspectraTheme.label) }
}

/** The actions of a screen, where a thumb reaches them. */
@InternalInspectraApi
@Composable
public fun ActionBar(content: @Composable RowScope.() -> Unit) {
    Column {
        HorizontalDivider(color = InspectraTheme.colors.line)
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), content = content)
    }
}

/** @param isMain the one that the screen is for. */
@InternalInspectraApi
@Composable
public fun RowScope.BarAction(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    isMain: Boolean = false,
    /** Not now. It can still be tapped, to say why. */
    isOn: Boolean = true,
) {
    Column(
        Modifier.weight(1f).alpha(if (isOn) 1f else .4f).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp))
        val style = InspectraTheme.small.copy(lineHeight = InspectraTheme.small.fontSize * 1.2f)
        Text(text, textAlign = TextAlign.Center, style = if (isMain) style.copy(fontWeight = FontWeight.Bold) else style)
    }
}

/** At the end of a form: leave it, or take what is in it. */
@InternalInspectraApi
@Composable
public fun FormBar(
    action: String,
    onCancel: () -> Unit,
    onAction: () -> Unit,
    isOn: Boolean = true,
) {
    Column {
        HorizontalDivider(color = InspectraTheme.colors.line)
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val height = Modifier.heightIn(min = 46.dp)
            ToolButton("Cancel", onCancel, height.weight(1f))
            ToolButton(action, onAction, height.weight(1.75f), isMain = true, isOn = isOn)
        }
    }
}

@InternalInspectraApi
@Composable
public fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    ground: Color = InspectraTheme.colors.surface,
    trailing: @Composable RowScope.() -> Unit = {},
): Unit = InputField(
    query,
    onQuery,
    placeholder,
    modifier,
    placeholder = placeholder,
    ground = ground,
    leading = { Icon(ToolIcons.Search, contentDescription = null, Modifier.size(18.dp), InspectraTheme.colors.muted) },
) {
    trailing()
    if (query.isNotEmpty()) IconAction(ToolIcons.Close, "Clear the search", { onQuery("") }, size = 18.dp)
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
    /** Of a field for several lines, before someone types. */
    minLines: Int = 1,
    style: TextStyle = InspectraTheme.field,
    ground: Color = InspectraTheme.colors.surface,
    type: KeyboardType = KeyboardType.Ascii,
    /** In a row that says by itself that its value can change: no ground, and close to its edge. */
    isPlain: Boolean = false,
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
    val corner = if (isPlain) 6.dp else 10.dp
    BasicTextField(
        value,
        onValue,
        modifier.semantics { contentDescription = label },
        textStyle = style.copy(color = colors.ink),
        // The keyboard must not "correct" a URL or JSON.
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = type),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        cursorBrush = SolidColor(colors.ink),
        interactionSource = interaction,
    ) { field ->
        Row(
            Modifier
                .background(if (isPlain) Color.Transparent else ground, RoundedCornerShape(corner))
                // Around the field, so that it covers nothing in it.
                .drawBehind { drawFrame(edge, corner.toPx()) }
                .heightIn(min = 44.dp)
                .padding(
                    start = when {
                        isPlain -> 6.dp
                        leading == null -> 12.dp
                        else -> 10.dp
                    },
                    end = 2.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Box(Modifier.weight(1f).padding(start = if (leading == null) 0.dp else 2.dp, end = 2.dp).padding(vertical = if (singleLine) 8.dp else 11.dp)) {
                if (value.isEmpty()) Text(placeholder, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
                field()
            }
            trailing()
        }
    }
}

private fun DrawScope.drawFrame(color: Color, corner: Float) {
    val width = 2.dp.toPx()
    drawRoundRect(
        color,
        Offset(-width / 2, -width / 2),
        Size(size.width + width, size.height + width),
        CornerRadius(corner + width / 2),
        Stroke(width),
    )
}

/** The name of a group of rows. */
@InternalInspectraApi
@Composable
public fun GroupTitle(
    text: String,
    modifier: Modifier = Modifier,
    top: Dp = 18.dp,
): Unit = Text(
    text,
    modifier.padding(top = top, bottom = 4.dp).semantics { heading() },
    color = InspectraTheme.colors.muted,
    style = InspectraTheme.label,
)

/** What a control, or a few, are for. */
@InternalInspectraApi
@Composable
public fun Labelled(
    title: String,
    modifier: Modifier = Modifier,
    gap: Dp = 8.dp,
    content: @Composable ColumnScope.() -> Unit,
): Unit = Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
    Text(title, Modifier.semantics { heading() }, InspectraTheme.colors.muted, style = InspectraTheme.label.copy(fontWeight = FontWeight.Bold))
    content()
}

/** A way to go on, and what it leads to. */
@InternalInspectraApi
@Composable
public fun GoalRow(
    title: String,
    note: String,
    /** Something follows, instead of it just being done. */
    leadsOn: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(note, color = InspectraTheme.colors.muted, style = InspectraTheme.small)
        }
        if (leadsOn) Icon(ToolIcons.Forward, contentDescription = null, Modifier.size(20.dp))
    }
}

/** Something to trust: what happens to the data. */
@InternalInspectraApi
@Composable
public fun SafeNote(text: String, icon: ImageVector = ToolIcons.Lock): Unit =
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, Modifier.size(16.dp), InspectraTheme.colors.muted)
        Text(text, color = InspectraTheme.colors.muted, style = InspectraTheme.small)
    }

/** What happened and why, on a tint of its tone. */
@InternalInspectraApi
@Composable
public fun WhyNote(
    text: String,
    tone: Tone,
    modifier: Modifier = Modifier,
): Unit = Text(
    text,
    modifier.fillMaxWidth().background(InspectraTheme.colors.tintOf(tone, .11f), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
    color = InspectraTheme.colors.of(tone),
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
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().selectable(isChosen, role = Role.RadioButton, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChoiceMark(isChosen, isRound = true)
        Column {
            Text(text)
            note?.let { Text(it, color = InspectraTheme.colors.muted, style = InspectraTheme.small) }
        }
    }
}

/** The mark of a choice. The row around it says so to a screen reader. */
@InternalInspectraApi
@Composable
public fun ChoiceMark(isOn: Boolean, isRound: Boolean = false) {
    val colors = InspectraTheme.colors
    Box(Modifier.size(20.dp).border(2.dp, colors.muted, if (isRound) CircleShape else RoundedCornerShape(5.dp)), Alignment.Center) {
        if (isOn) Icon(ToolIcons.CheckInBox, contentDescription = null, Modifier.size(14.dp))
    }
}

/** The mark of a row that is or isn't picked. The row around it says so to a screen reader. */
@InternalInspectraApi
@Composable
public fun Tick(isOn: Boolean) {
    val colors = InspectraTheme.colors
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.size(22.dp).background(if (isOn) colors.ink else Color.Transparent, shape).border(2.dp, if (isOn) colors.ink else colors.muted, shape),
        Alignment.Center,
    ) { if (isOn) Icon(ToolIcons.CheckInTick, contentDescription = null, Modifier.size(16.dp), colors.onInk) }
}

/** A word on a filled ground, such as "mock". */
@InternalInspectraApi
@Composable
public fun Tag(text: String, tone: Tone): Unit = Text(
    text,
    Modifier.background(InspectraTheme.colors.of(tone), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
    color = InspectraTheme.colors.background,
    maxLines = 1,
    style = InspectraTheme.smallLabel.copy(lineHeight = InspectraTheme.small.fontSize * 1.2f),
)

/** A quiet [Tag], such as the label of a collection. */
@InternalInspectraApi
@Composable
public fun NoteTag(text: String): Unit = Text(
    text,
    Modifier.background(InspectraTheme.colors.surface, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
    style = InspectraTheme.smallLabel,
)

/** Side by side over the whole width, each with the same room around it: a longer one is wider. */
@Composable
internal fun FairRow(modifier: Modifier = Modifier, content: @Composable () -> Unit): Unit = Layout(content, modifier) { measurables, constraints ->
    val widths = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
    val room = (constraints.maxWidth - widths.sum()) / maxOf(1, measurables.size)
    val parts = measurables.zip(widths) { part, width -> part.measure(Constraints.fixedWidth(maxOf(0, width + room))) }
    layout(constraints.maxWidth, parts.maxOfOrNull { it.height } ?: 0) {
        var x = 0
        parts.forEach {
            it.placeRelative(x, 0)
            x += it.width
        }
    }
}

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
        FairRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp).selectableGroup()) {
            titles.forEachIndexed { index, title ->
                val isChosen = index == chosen
                val line by animateFloatAsState(if (isChosen) 1f else 0f, InspectraMotion.quick())
                Box(
                    Modifier
                        .selectable(isChosen, role = Role.Tab) { onChoose(index) }
                        .drawBehind { drawRect(colors.ink, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx()), alpha = line) }
                        .heightIn(min = 42.dp)
                        .padding(bottom = 3.dp),
                    Alignment.Center,
                ) { Text(title, color = if (isChosen) colors.ink else colors.muted, maxLines = 1, style = if (isChosen) InspectraTheme.action else InspectraTheme.body) }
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
        Text(text, textAlign = TextAlign.Center)
        action?.invoke()
    }
}

/** Says with its direction whether something is open, and turns when that changes. */
@InternalInspectraApi
@Composable
public fun Arrow(
    isOpen: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = InspectraTheme.colors.muted,
) {
    val turn by animateFloatAsState(if (isOpen) 180f else 0f, InspectraMotion.quick())
    Icon(ToolIcons.Down, contentDescription = null, modifier.size(20.dp).graphicsLayer { rotationZ = turn }, tint)
}

/** Chips and other short things, in one line that scrolls when it is too long. */
@InternalInspectraApi
@Composable
public fun ScrollingRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit): Unit = Row(
    Modifier.horizontalScroll(rememberScrollState()).then(modifier),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    content = content,
)

/** Text on a ground of its own, such as the start of a file. A long one scrolls by itself. */
@InternalInspectraApi
@Composable
public fun CodeBox(
    text: String,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 300.dp,
): Unit = Text(
    text,
    modifier
        .fillMaxWidth()
        .background(InspectraTheme.colors.surface, RoundedCornerShape(10.dp))
        .heightIn(max = maxHeight)
        .verticalScroll(rememberScrollState())
        .padding(12.dp),
    style = InspectraTheme.code,
)
