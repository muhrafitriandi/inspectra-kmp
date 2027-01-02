package io.github.muhrafitriandi.inspectra.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.Tone

/** What a [MoreMenu] offers. Choosing closes the menu. */
@InternalInspectraApi
public class MenuAction(
    internal val icon: ImageVector,
    internal val text: String,
    /** Takes something away. */
    internal val isDanger: Boolean = false,
    internal val onClick: () -> Unit,
)

/** Where a menu opens: next to what it belongs to. */
@InternalInspectraApi
public class MenuAnchor internal constructor() {
    internal var place: LayoutCoordinates? = null
}

@InternalInspectraApi
@Composable
public fun rememberMenuAnchor(): MenuAnchor = remember { MenuAnchor() }

@InternalInspectraApi
public fun Modifier.menuAnchor(anchor: MenuAnchor): Modifier = onGloballyPositioned { anchor.place = it }

/** @param after how many icons follow in the bar, without Close. The menu reaches to the end of them all. */
@InternalInspectraApi
@Composable
public fun MoreMenu(
    actions: List<MenuAction>,
    icon: ImageVector = ToolIcons.More,
    label: String = "More",
    after: Int = 0,
) {
    var isOpen by remember { mutableStateOf(false) }
    val anchor = rememberMenuAnchor()
    val reach = 40.dp * (if (LocalToolHost.current.isWide) after else after + 1)
    IconAction(icon, label, { isOpen = true }, Modifier.menuAnchor(anchor))
    if (isOpen) Menu(anchor, { isOpen = false }, gap = 6.dp, left = { it.right + reach.roundToPx() - 260.dp.roundToPx() }) { Actions(actions) { isOpen = false } }
}

/** What someone can do with the row at [anchor], after holding it. */
@InternalInspectraApi
@Composable
public fun HoldMenu(
    anchor: MenuAnchor,
    title: String,
    actions: List<MenuAction>,
    onDismiss: () -> Unit,
): Unit = Menu(anchor, onDismiss, gap = 4.dp, width = 250.dp, left = { it.left + 16.dp.roundToPx() }) {
    Text(
        title,
        Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 2.dp).semantics { heading() },
        InspectraTheme.colors.muted,
        style = InspectraTheme.small.copy(fontWeight = FontWeight.Bold),
    )
    Actions(actions, onDismiss)
}

/** Marks the row that a [HoldMenu] is about. */
@InternalInspectraApi
public fun Modifier.held(isHeld: Boolean): Modifier = if (isHeld) {
    background(InspectraColors.surface, RoundedCornerShape(10.dp)).border(2.dp, InspectraColors.ink, RoundedCornerShape(10.dp))
} else {
    this
}

@Composable
private fun Actions(actions: List<MenuAction>, onDismiss: () -> Unit) = actions.forEach { action ->
    val ink = if (action.isDanger) InspectraTheme.colors.of(Tone.Bad) else InspectraTheme.colors.ink
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button) {
                onDismiss()
                action.onClick()
            }.heightIn(min = 44.dp)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(action.icon, contentDescription = null, Modifier.size(20.dp), ink)
        Text(action.text, color = ink)
    }
}

/**
 * Not Material's: it would bring its own corners, colours and movement.
 *
 * @param left of the menu, from where its [anchor] is.
 */
@Composable
private fun Menu(
    anchor: MenuAnchor,
    onDismiss: () -> Unit,
    gap: Dp,
    width: Dp = 260.dp,
    left: Density.(IntRect) -> Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalToolHost.current
    Layer(onDismiss) { shown ->
        Column(
            Modifier
                .layout { measurable, constraints ->
                    val edge = 8.dp.roundToPx()
                    val around = anchor.place?.takeIf { it.isAttached }?.let { host.frame?.localBoundingBoxOf(it, clipBounds = false) }?.roundToIntRect() ?: IntRect.Zero
                    val below = constraints.maxHeight - edge - around.bottom - gap.roundToPx()
                    val above = around.top - gap.roundToPx() - edge
                    val menu = measurable.measure(Constraints(width.roundToPx(), width.roundToPx(), maxHeight = maxOf(below, above, 0)))
                    val top = if (menu.height <= below || below >= above) around.bottom + gap.roundToPx() else around.top - gap.roundToPx() - menu.height
                    layout(constraints.maxWidth, constraints.maxHeight) { menu.place(left(around).coerceAtMost(constraints.maxWidth - edge - menu.width).coerceAtLeast(edge), top) }
                }.graphicsLayer {
                    alpha = shown()
                    translationY = (shown() - 1) * 8.dp.toPx()
                }.shadow(15.dp, RoundedCornerShape(12.dp))
                .background(InspectraTheme.colors.background)
                .border(1.dp, InspectraTheme.colors.line, RoundedCornerShape(12.dp))
                .pointerInput(Unit) { detectTapGestures {} }
                .verticalScroll(rememberScrollState())
                .padding(6.dp),
            content = content,
        )
    }
}

/** @property isPart of the option above it, such as 404 of 4xx. */
@InternalInspectraApi
public class FilterOption(
    public val key: String,
    public val name: String,
    public val count: Int,
    public val isPart: Boolean = false,
)

/** Two targets in one: the name opens the list, the cross takes the filter off. The list stays open, to tick several. */
@InternalInspectraApi
@Composable
public fun FilterMenu(
    title: String,
    options: List<FilterOption>,
    /** Without any filter. */
    all: Int,
    chosen: Set<String>,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
) {
    val colors = InspectraTheme.colors
    var isOpen by remember { mutableStateOf(false) }
    val anchor = rememberMenuAnchor()
    val isOn = chosen.isNotEmpty()
    val ink = if (isOn) colors.onInk else colors.ink
    val shape = RoundedCornerShape(10.dp)
    val height = Modifier.heightIn(min = if (isOn) 42.dp else 40.dp)
    Row(
        Modifier.menuAnchor(anchor).clip(shape).background(if (isOn) colors.ink else Color.Transparent).border(1.dp, if (isOn) colors.ink else colors.line, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val names = chosen.take(2).joinToString() + if (chosen.size > 2) " +${chosen.size - 2}" else ""
        Row(
            height
                .clickable(role = Role.DropdownList) { isOpen = true }
                .semantics { if (isOn) contentDescription = "$title: ${chosen.joinToString()}" }
                .padding(start = 13.dp, end = if (isOn) 8.dp else 9.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (isOn) names else title, color = ink, style = if (isOn) InspectraTheme.label else InspectraTheme.note)
            Arrow(isOpen, Modifier.size(16.dp), ink)
        }
        if (isOn) {
            Box(Modifier.size(1.dp, 42.dp).background(ink.copy(alpha = .3f)))
            Box(
                height.width(38.dp).clickable(role = Role.Button, onClick = onClear).semantics { contentDescription = "Clear the ${title.lowercase()} filter" },
                Alignment.Center,
            ) { Icon(ToolIcons.Close, contentDescription = null, Modifier.size(16.dp), ink) }
        }
    }
    if (!isOpen) return
    Menu(anchor, { isOpen = false }, gap = 4.dp, left = { it.left }) {
        OptionRow("All", "", all, !isOn, isRound = true, modifier = Modifier.selectable(!isOn, role = Role.RadioButton, onClick = onClear))
        options.forEach { option ->
            val isChosen = option.key in chosen
            OptionRow(
                option.key,
                option.name,
                option.count,
                isChosen,
                isPart = option.isPart,
                modifier = Modifier.toggleable(isChosen, role = Role.Checkbox) {
                    onToggle(option.key)
                },
            )
        }
    }
}

@Composable
private fun OptionRow(
    key: String,
    name: String,
    count: Int,
    isChosen: Boolean,
    modifier: Modifier,
    isPart: Boolean = false,
    isRound: Boolean = false,
) = Row(
    Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .then(modifier)
        .heightIn(min = 42.dp)
        .padding(start = if (isPart) 42.dp else 10.dp, end = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    ChoiceMark(isChosen, isRound)
    Text(key, Modifier.padding(start = 12.dp, end = 7.dp))
    Text(name, Modifier.weight(1f), InspectraTheme.colors.muted, style = InspectraTheme.small)
    Text("$count", Modifier.padding(start = 12.dp), InspectraTheme.colors.muted)
}
