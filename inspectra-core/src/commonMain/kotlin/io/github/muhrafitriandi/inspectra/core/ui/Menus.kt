package io.github.muhrafitriandi.inspectra.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi

/** What a [MoreMenu] offers. Choosing closes the menu. */
@InternalInspectraApi
public class MenuAction(
    internal val icon: ImageVector,
    internal val text: String,
    internal val onClick: () -> Unit,
)

@InternalInspectraApi
@Composable
public fun MoreMenu(
    actions: List<MenuAction>,
    icon: ImageVector = ToolIcons.More,
    label: String = "More",
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconAction(icon, label, { isOpen = true })
        DropdownMenu(isOpen, { isOpen = false }) {
            actions.forEach { action ->
                DropdownMenuItem(
                    { Text(action.text, style = InspectraTheme.body) },
                    {
                        isOpen = false
                        action.onClick()
                    },
                    leadingIcon = { Icon(action.icon, contentDescription = null, Modifier.size(20.dp)) },
                )
            }
        }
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
    chosen: Set<String>,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
) {
    val colors = InspectraTheme.colors
    var isOpen by remember { mutableStateOf(false) }
    val isOn = chosen.isNotEmpty()
    val ink = if (isOn) colors.onInk else colors.ink
    val shape = RoundedCornerShape(10.dp)
    Box {
        Row(
            Modifier.clip(shape).background(if (isOn) colors.ink else Color.Transparent).border(1.dp, if (isOn) colors.ink else colors.line, shape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val names = chosen.take(2).joinToString() + if (chosen.size > 2) " +${chosen.size - 2}" else ""
            Row(
                Modifier
                    .clickable(role = Role.DropdownList) { isOpen = true }
                    .semantics { if (isOn) contentDescription = "$title: ${chosen.joinToString()}" }
                    .heightIn(min = 44.dp)
                    .padding(start = 12.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (isOn) names else title, color = ink, style = InspectraTheme.label)
                Icon(ToolIcons.Down, contentDescription = null, Modifier.size(16.dp), ink)
            }
            if (isOn) IconAction(ToolIcons.Close, "Clear the ${title.lowercase()} filter", onClear, tint = ink)
        }
        DropdownMenu(isOpen, { isOpen = false }) {
            options.forEach { option ->
                val isChosen = option.key in chosen
                Row(
                    Modifier
                        .widthIn(min = 220.dp)
                        .toggleable(isChosen, role = Role.Checkbox) { onToggle(option.key) }
                        .heightIn(min = 46.dp)
                        .padding(start = if (option.isPart) 40.dp else 14.dp, end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Tick(isChosen)
                    Text(option.key, style = InspectraTheme.body)
                    Text(option.name, Modifier.weight(1f), colors.muted, style = InspectraTheme.small)
                    Text("${option.count}", color = colors.muted, style = InspectraTheme.small)
                }
            }
        }
    }
}
