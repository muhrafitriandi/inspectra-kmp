package io.github.muhrafitriandi.inspectra.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.ToolBackHandler
import io.github.muhrafitriandi.inspectra.core.ToolHost
import kotlinx.coroutines.delay

/** The theme, the edges of the screen, and what comes on top of [content]: sheets, menus and messages. */
@InternalInspectraApi
@Composable
public fun ToolFrame(host: ToolHost, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalToolHost provides host) {
        InspectraTheme {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(InspectraTheme.colors.background)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .onGloballyPositioned { host.frame = it },
            ) {
                val isCovered = host.layers.any { !it.isLeaving }
                // A screen reader must not wander behind a sheet.
                Box(Modifier.fillMaxSize().then(if (isCovered) Modifier.clearAndSetSemantics {} else Modifier)) { content() }
                host.layers.forEach { layer -> key(layer) { LayerFrame(host, layer) } }
                Message(host, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

/** Puts [content] over the whole panel, from the place in the code where it is needed, until that place is gone. */
@Composable
internal fun Layer(onDismiss: () -> Unit, content: @Composable BoxScope.(shown: () -> Float) -> Unit) {
    val host = LocalToolHost.current
    val focus = LocalFocusManager.current
    val currentDismiss by rememberUpdatedState(onDismiss)
    val currentContent by rememberUpdatedState(content)
    ToolBackHandler { currentDismiss() }
    DisposableEffect(host) {
        // Otherwise the keyboard of the screen below stays up and covers the layer.
        focus.clearFocus()
        val layer = ToolHost.Layer({ currentDismiss() }) { currentContent(it) }
        host.layers += layer
        onDispose { layer.isLeaving = true }
    }
}

@Composable
private fun LayerFrame(host: ToolHost, layer: ToolHost.Layer) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(layer.isLeaving) {
        if (layer.isLeaving) {
            shown.animateTo(0f, InspectraMotion.quick())
            host.layers -= layer
        } else {
            shown.animateTo(1f, InspectraMotion.enter())
        }
    }
    Box(Modifier.fillMaxSize().then(if (layer.isLeaving) Modifier.clearAndSetSemantics {} else Modifier)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = shown.value }
                .background(InspectraTheme.colors.veil)
                .pointerInput(layer) { detectTapGestures { layer.onDismiss() } },
        )
        layer.content(this) { shown.value }
        // What is on its way out takes no more taps.
        if (layer.isLeaving) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} })
    }
}

/**
 * A sheet over the whole panel.
 *
 * Not Material's: that one is still experimental, and an app with a newer Material than ours could crash on it.
 *
 * @param hasClose for a sheet that fills most of the screen, which leaves little beside it to tap.
 * @param footer stays in sight while the content scrolls.
 */
@InternalInspectraApi
@Composable
public fun Sheet(
    title: String,
    onDismiss: () -> Unit,
    hasClose: Boolean = false,
    gap: Dp = 12.dp,
    footer: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
): Unit = Layer(onDismiss) { shown ->
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        val padding = Modifier.padding(horizontal = 16.dp)
        Column(
            Modifier
                .heightIn(max = maxHeight * .92f)
                .then(if (LocalToolHost.current.isWide) Modifier.width(460.dp) else Modifier.fillMaxWidth())
                .graphicsLayer {
                    translationY = (1 - shown()) * .4f * size.height
                    alpha = shown()
                }.clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(InspectraTheme.colors.background)
                // A tap beside a button doesn't close it.
                .pointerInput(Unit) { detectTapGestures {} }
                .semantics { paneTitle = title },
        ) {
            if (hasClose) {
                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f).semantics { heading() }, style = InspectraTheme.sheetTitle)
                    IconAction(ToolIcons.Close, "Close", onDismiss)
                }
            } else {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp, bottom = 16.dp).size(36.dp, 4.dp).background(InspectraTheme.colors.line, CircleShape))
                Text(title, padding.semantics { heading() }, style = InspectraTheme.sheetTitle)
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).then(padding).padding(top = gap, bottom = if (footer == null) 16.dp else gap),
                Arrangement.spacedBy(gap),
                content = content,
            )
            footer?.let {
                Row(padding.padding(top = 8.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = it)
            }
        }
    }
}

@Composable
private fun BoxScope.Message(host: ToolHost, modifier: Modifier) {
    val message = host.message
    // Stays readable while it leaves.
    var last by remember { mutableStateOf(message) }
    if (message != null) last = message
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        delay(if (message.undo == null) 2_500 else 5_000)
        host.clearMessage(message)
    }
    AnimatedVisibility(
        message != null,
        modifier,
        enter = fadeIn(InspectraMotion.enter()) + slideInVertically(InspectraMotion.enter()) { it / 4 },
        exit = fadeOut(InspectraMotion.quick()) + slideOutVertically(InspectraMotion.quick()) { it / 4 },
    ) {
        val shown = last ?: return@AnimatedVisibility
        Row(
            Modifier
                .padding(start = 12.dp, end = 12.dp, bottom = 76.dp)
                .background(InspectraTheme.colors.message, RoundedCornerShape(10.dp))
                .heightIn(min = 44.dp)
                .padding(horizontal = 14.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val style = InspectraTheme.note.copy(lineHeight = InspectraTheme.note.fontSize * 1.3f)
            Text(shown.text, Modifier.weight(1f, fill = false).padding(vertical = 10.dp), Color.White, style = style)
            shown.undo?.let { undo ->
                Box(
                    Modifier
                        .heightIn(min = 44.dp)
                        .clickable(role = Role.Button) {
                            host.clearMessage(shown)
                            undo()
                        }.padding(horizontal = 4.dp),
                    Alignment.Center,
                ) { Text("Undo", color = InspectraTheme.colors.undo, style = style.copy(fontWeight = FontWeight.Bold)) }
            }
        }
    }
}
