package io.github.muhrafitriandi.inspectra

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.SharedContent
import io.github.muhrafitriandi.inspectra.core.ToolHost
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import io.github.muhrafitriandi.inspectra.core.ui.ChoiceRow
import io.github.muhrafitriandi.inspectra.core.ui.EmptyNote
import io.github.muhrafitriandi.inspectra.core.ui.GroupTitle
import io.github.muhrafitriandi.inspectra.core.ui.IconAction
import io.github.muhrafitriandi.inspectra.core.ui.InspectraTheme
import io.github.muhrafitriandi.inspectra.core.ui.SearchField
import io.github.muhrafitriandi.inspectra.core.ui.Sheet
import io.github.muhrafitriandi.inspectra.core.ui.ToolButton
import io.github.muhrafitriandi.inspectra.core.ui.ToolFrame
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import kotlinx.coroutines.launch

/**
 * The toolbox: the hub, or the tool that is open. Side by side when the window is wide enough.
 *
 * [onShare] opens the system's share sheet.
 * [onPickFile] opens the system's file picker, and tells the session about the file.
 * [onBack] handles the platform's back gesture while there is something to go back to inside the panel.
 */
@Composable
internal fun Panel(
    session: Session,
    onClose: () -> Unit,
    onShare: suspend (SharedContent) -> Unit = {},
    onPickFile: () -> Unit = {},
    onBack: @Composable (enabled: Boolean, back: () -> Unit) -> Unit = { _, _ -> },
) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val close by rememberUpdatedState(onClose)
    val share by rememberUpdatedState(onShare)
    val pickFile by rememberUpdatedState(onPickFile)
    val scope = rememberCoroutineScope()
    val host = remember {
        ToolHost(
            close = { close() },
            leave = { openId = null },
            onShare = { scope.launch { share(it) } },
            about = listOf("App" to session.app, "Phone" to session.phone),
            onPickFile = {
                session.onPicked = it
                pickFile()
            },
        )
    }
    BoxWithConstraints {
        val isWide = maxWidth >= 680.dp
        SideEffect { host.isWide = isWide }
        val open = session.tools.firstOrNull { it.id == openId } ?: session.tools.firstOrNull().takeIf { isWide }
        onBack(host.canGoBack || (open != null && !isWide), host::back)
        ToolFrame(host) {
            Row(Modifier.fillMaxSize()) {
                if (isWide || open == null) {
                    Box(if (isWide) Modifier.width(240.dp).fillMaxHeight().background(InspectraTheme.colors.surface) else Modifier.weight(1f)) {
                        Hub(session, open, onOpen = { openId = it.id })
                    }
                }
                if (isWide) VerticalDivider(color = InspectraTheme.colors.line)
                // Another tool starts at its first screen.
                open?.let { Box(Modifier.weight(1f).fillMaxHeight()) { key(it.id) { it.Content() } } }
            }
        }
    }
}

@Composable
private fun Hub(
    session: Session,
    open: InspectraTool?,
    onOpen: (InspectraTool) -> Unit,
) {
    val host = LocalToolHost.current
    var query by rememberSaveable { mutableStateOf("") }
    var hasSettings by rememberSaveable { mutableStateOf(false) }
    val found = session.tools.filter { it.title.contains(query.trim(), ignoreCase = true) }
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Inspectra", Modifier.semantics { heading() }, style = InspectraTheme.title.copy(fontSize = if (host.isWide) 18.sp else 22.sp), maxLines = 1)
                Text(session.app, color = InspectraTheme.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis, style = InspectraTheme.small)
            }
            IconAction(ToolIcons.Settings, "Settings", { hasSettings = true })
            IconAction(ToolIcons.Close, "Close Inspectra", host.close)
        }
        if (session.tools.size > SEARCHABLE) SearchField(query, { query = it }, "Find an inspector", Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            tools("Look", found.filter { it.risk == ToolRisk.Observe }, open, onOpen)
            tools("Change what the app gets", found.filter { it.risk == ToolRisk.Simulate }, open, onOpen)
            tools("Change the app's data", found.filter { it.risk == ToolRisk.Modify }, open, onOpen)
            if (found.isEmpty()) item { EmptyNote("No inspector has this name.") }
        }
    }
    if (hasSettings) Settings(session, onDismiss = { hasSettings = false })
}

private fun LazyListScope.tools(
    title: String,
    tools: List<InspectraTool>,
    open: InspectraTool?,
    onOpen: (InspectraTool) -> Unit,
) {
    if (tools.isEmpty()) return
    item { GroupTitle(title, Modifier.padding(horizontal = 16.dp)) }
    items(tools, key = { it.id }) { ToolRow(it, isOpen = it === open, onOpen = { onOpen(it) }) }
}

@Composable
private fun ToolRow(
    tool: InspectraTool,
    isOpen: Boolean,
    onOpen: () -> Unit,
) {
    val colors = InspectraTheme.colors
    val status = tool.status?.collectAsState()?.value
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (isOpen) colors.background else Color.Transparent)
            .selectable(isOpen, role = Role.Button, onClick = onOpen)
            .heightIn(min = 62.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(tool.icon, contentDescription = null, Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(tool.title, style = InspectraTheme.strong.copy(fontSize = 16.sp))
            status?.let { Text(it.text, color = colors.of(it.tone), style = InspectraTheme.small) }
        }
        if (!LocalToolHost.current.isWide) Icon(ToolIcons.Forward, contentDescription = null, Modifier.size(18.dp), colors.muted)
    }
}

@Composable
private fun Settings(session: Session, onDismiss: () -> Unit) {
    val host = LocalToolHost.current
    val button = session.button
    val choice by button.choice.collectAsState()

    @Composable
    fun Choice(
        value: ButtonChoice,
        text: String,
        note: String,
    ) = ChoiceRow(
        text,
        choice == value,
        {
            button.choose(value)
            // Nobody hides the button to go on looking at the panel.
            if (value != ButtonChoice.Shown) host.close()
        },
        note,
    )
    Sheet("Settings", onDismiss) {
        GroupTitle("Floating button")
        Choice(ButtonChoice.Shown, "Show it", "Drag it to the bottom to hide it")
        Choice(ButtonChoice.HiddenForSeconds, "Hide for 10 seconds", "For a screenshot or a recording")
        Choice(ButtonChoice.HiddenUntilReopened, "Hide until the app is opened again", "Close the app and open it: the button is back")
        if (button.canBeOff) Choice(ButtonChoice.Off, "Hide until I turn it on", "Stays off after a relaunch. Hold the app's icon to open Inspectra")
        GroupTitle("Data on this phone")
        ToolButton(
            "Clear what was recorded",
            {
                session.clearRecorded()
                onDismiss()
                host.message("Cleared")
            },
            Modifier.fillMaxWidth().padding(top = 4.dp),
            ToolIcons.Trash,
        )
    }
}

/** With this many tools the list still fits on a screen. */
private const val SEARCHABLE = 8
