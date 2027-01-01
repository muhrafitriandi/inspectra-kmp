package io.github.muhrafitriandi.inspectra

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.LocalToolBack
import io.github.muhrafitriandi.inspectra.core.ToolBack
import io.github.muhrafitriandi.inspectra.core.ToolRisk

/** The toolbox: the list of tools, or the one that is open. [onBack] handles the platform's back gesture while a tool is open. */
@Composable
internal fun Panel(
    session: Session,
    onClose: () -> Unit,
    onBack: @Composable (enabled: Boolean, back: () -> Unit) -> Unit = { _, _ -> },
) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val open = session.tools.firstOrNull { it.id == openId && session.isAvailable(it) }
    val toolBack = remember { ToolBack() }
    val back = { if (!toolBack.handle()) openId = null }
    onBack(open != null, back)
    MaterialTheme(if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))) {
                Header(session, title = open?.title, onBack = back, onClose = onClose)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (open != null) {
                        CompositionLocalProvider(LocalToolBack provides toolBack) { open.Content() }
                    } else {
                        ToolList(session, onOpen = { openId = it.id })
                    }
                }
                if (open == null) ListActions(session, onClose)
            }
        }
    }
}

@Composable
private fun Header(
    session: Session,
    title: String?,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    val environment = session.environment
    Column(
        Modifier
            .background(environment.color)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .padding(horizontal = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (title != null) TextButton(onBack) { Text("Back", color = environment.textColor) }
            Text(
                title ?: "Inspectra",
                Modifier.weight(1f).padding(8.dp).semantics { heading() },
                color = environment.textColor,
                style = MaterialTheme.typography.titleLarge,
            )
            TextButton(onClose) { Text("Close", color = environment.textColor) }
        }
        Text(
            if (environment.isProduction) "${environment.name} · production data" else environment.name,
            Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
            color = environment.textColor,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun ToolList(session: Session, onOpen: (InspectraTool) -> Unit) {
    if (session.tools.isEmpty()) {
        Text("No tools yet. Pass them to Inspectra.start.", Modifier.padding(16.dp))
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(session.tools, key = { it.id }) { tool ->
            val available = session.isAvailable(tool)
            Column(Modifier.fillMaxWidth().clickable(enabled = available) { onOpen(tool) }.padding(16.dp)) {
                Text(tool.title, style = MaterialTheme.typography.titleMedium)
                Text(if (available) tool.risk.description else "Off in production", style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun ListActions(session: Session, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        if (session.tools.isNotEmpty()) TextButton({ session.tools.forEach { it.clear() } }) { Text("Clear all") }
        if (session.showButton) {
            TextButton(
                {
                    session.showButton = false
                    onClose()
                },
            ) { Text("Hide button until restart") }
        }
    }
}

private val ToolRisk.description: String
    get() = when (this) {
        ToolRisk.Observe -> "Only looks"
        ToolRisk.Simulate -> "Changes what the app experiences"
        ToolRisk.Modify -> "Changes the app's data"
    }
