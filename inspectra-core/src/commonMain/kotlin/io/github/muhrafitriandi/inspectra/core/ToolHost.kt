package io.github.muhrafitriandi.inspectra.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What the panel offers to the screens inside it.
 *
 * @property close closes the panel.
 * @param leave goes from a tool back to the hub.
 */
@InternalInspectraApi
@Stable
public class ToolHost(
    public val close: () -> Unit,
    private val leave: () -> Unit,
) {
    /** The window has room for several panes: the hub stands beside the tool, which can show its list and its detail together. */
    public var isWide: Boolean by mutableStateOf(false)

    private val backHandlers = mutableStateListOf<() -> Unit>()
    internal val layers = mutableStateListOf<@Composable () -> Unit>()
    internal var message by mutableStateOf<Message?>(null)
        private set

    /** Whether [back] would stay inside the tool. */
    public val canGoBack: Boolean get() = backHandlers.isNotEmpty()

    /** To the tool's previous screen, or from its first one to the hub. */
    public fun back() {
        (backHandlers.lastOrNull() ?: leave)()
    }

    /** Says for a moment what has happened. With [undo], long enough to take it back. */
    public fun message(text: String, undo: (() -> Unit)? = null) {
        message = Message(text, undo)
    }

    internal fun clearMessage(shown: Message) {
        if (message === shown) message = null
    }

    internal fun onBack(handler: () -> Unit) {
        backHandlers += handler
    }

    internal fun offBack(handler: () -> Unit) {
        backHandlers -= handler
    }

    internal class Message(
        val text: String,
        val undo: (() -> Unit)?,
    )
}

@InternalInspectraApi
public val LocalToolHost: ProvidableCompositionLocal<ToolHost> = staticCompositionLocalOf { error("Only inside ToolFrame") }

/**
 * While this is part of the content, Back (the button and Android's gesture) calls [onBack] instead of leaving the tool. The last one
 * added goes first.
 */
@InternalInspectraApi
@Composable
public fun ToolBackHandler(onBack: () -> Unit) {
    val host = LocalToolHost.current
    val current by rememberUpdatedState(onBack)
    DisposableEffect(host) {
        val handler = { current() }
        host.onBack(handler)
        onDispose { host.offBack(handler) }
    }
}
