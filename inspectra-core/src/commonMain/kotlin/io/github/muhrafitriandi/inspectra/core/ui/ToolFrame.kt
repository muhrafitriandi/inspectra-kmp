package io.github.muhrafitriandi.inspectra.core.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ToolHost
import kotlinx.coroutines.delay

/** The theme, the edges of the screen, and what comes on top of [content]: sheets and messages. */
@InternalInspectraApi
@Composable
public fun ToolFrame(host: ToolHost, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalToolHost provides host) {
        InspectraTheme {
            val colors = InspectraTheme.colors
            CompositionLocalProvider(LocalContentColor provides colors.ink) {
                Box(Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
                    // A screen reader must not wander behind a sheet.
                    Box(Modifier.fillMaxSize().then(if (host.layers.isEmpty()) Modifier else Modifier.clearAndSetSemantics {})) { content() }
                    host.layers.forEach { it() }
                    Message(host, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
}

/**
 * A sheet over the whole panel, from the place in the code where it is needed.
 *
 * Not Material's: that one is still experimental, and an app with a newer Material than ours could crash on it.
 *
 * @param footer stays in sight while the content scrolls.
 */
@InternalInspectraApi
@Composable
public fun Sheet(
    title: String,
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalToolHost.current
    val focus = LocalFocusManager.current
    val currentTitle by rememberUpdatedState(title)
    val currentDismiss by rememberUpdatedState(onDismiss)
    val currentFooter by rememberUpdatedState(footer)
    val currentContent by rememberUpdatedState(content)
    ToolBackHandler { currentDismiss() }
    DisposableEffect(host) {
        // Otherwise the keyboard of the screen below stays up and covers the sheet.
        focus.clearFocus()
        val layer = @Composable { SheetLayer(currentTitle, currentDismiss, currentFooter, currentContent) }
        host.layers += layer
        onDispose { host.layers -= layer }
    }
}

@Composable
private fun SheetLayer(
    title: String,
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    var isIn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { isIn = true }
    val shown by animateFloatAsState(if (isIn) 1f else 0f)
    val dismiss by rememberUpdatedState(onDismiss)
    val colors = InspectraTheme.colors
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = shown }
                .background(Color.Black.copy(alpha = .5f))
                .pointerInput(Unit) { detectTapGestures { dismiss() } },
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(top = 24.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .graphicsLayer { translationY = (1 - shown) * size.height }
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .background(colors.background)
                // A tap beside a button doesn't close it.
                .pointerInput(Unit) { detectTapGestures {} }
                .semantics { paneTitle = title },
        ) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() }, style = InspectraTheme.title)
                IconAction(ToolIcons.Close, "Close", onDismiss)
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp), content = content)
            footer?.let { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) { it() } }
        }
    }
}

@Composable
private fun Message(host: ToolHost, modifier: Modifier) {
    val message = host.message ?: return
    LaunchedEffect(message) {
        delay(if (message.undo == null) 2_500 else 5_000)
        host.clearMessage(message)
    }
    Row(
        modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 76.dp)
            .widthIn(max = 480.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF2A3037))
            .heightIn(min = 44.dp)
            .padding(horizontal = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message.text, Modifier.weight(1f, fill = false).padding(vertical = 10.dp), color = Color.White, style = InspectraTheme.body)
        message.undo?.let { undo ->
            TextButton(
                {
                    host.clearMessage(message)
                    undo()
                },
            ) { Text("Undo", color = Color(0xFFFFD27A), style = InspectraTheme.strong) }
        }
    }
}
