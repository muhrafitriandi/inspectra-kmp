package io.github.muhrafitriandi.inspectra.core

import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.layout.LayoutCoordinates

/**
 * What the panel offers to the screens inside it.
 *
 * @property close closes the panel.
 * @param leave goes from a tool back to the hub.
 * @param onShare opens the system's share sheet.
 * @param onPickFile opens the system's file picker.
 * @property about the app and the phone, for a report: names and what they are.
 */
@InternalInspectraApi
@Stable
public class ToolHost(
    public val close: () -> Unit,
    private val leave: () -> Unit,
    private val onShare: (SharedContent) -> Unit = {},
    public val about: List<Pair<String, String>> = emptyList(),
    private val onPickFile: ((PickedFile) -> Unit) -> Unit = {},
) {
    /** The window has room for several panes: the hub stands beside the tool, which can show its list and its detail together. */
    public var isWide: Boolean by mutableStateOf(false)

    private val backHandlers = mutableStateListOf<() -> Unit>()
    internal val layers = mutableStateListOf<Layer>()

    /** Of the whole panel, without the edges of the screen. */
    internal var frame: LayoutCoordinates? = null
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

    /** Nothing leaves the phone by itself: the system asks where it should go. */
    public fun share(content: SharedContent): Unit = onShare(content)

    /**
     * @param onFile not called when the person chose nothing. Must not refer to a screen: Android can create the panel again while
     * the file picker covers it.
     */
    public fun pickFile(onFile: (PickedFile) -> Unit): Unit = onPickFile(onFile)

    internal fun clearMessage(shown: Message) {
        if (message === shown) message = null
    }

    internal fun onBack(handler: () -> Unit) {
        backHandlers += handler
    }

    internal fun offBack(handler: () -> Unit) {
        backHandlers -= handler
    }

    /** What lies over the panel, such as a sheet. It stays for the moment that it takes to leave. */
    internal class Layer(
        val onDismiss: () -> Unit,
        val content: @Composable BoxScope.(shown: () -> Float) -> Unit,
    ) {
        var isLeaving by mutableStateOf(false)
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

/** @property text a message. Not together with [files]: many apps take only one of the two. */
@InternalInspectraApi
public class SharedContent(
    public val files: List<SharedFile> = emptyList(),
    public val text: String? = null,
)

/** @property name with its extension, and without a `/`. */
@InternalInspectraApi
public class SharedFile(
    public val name: String,
    public val text: String,
)

/** @property text null when the file is no text, or larger than [MAX_SIZE]. */
@InternalInspectraApi
public class PickedFile(
    public val name: String,
    public val text: String?,
) {
    public companion object {
        /** In bytes. */
        public const val MAX_SIZE: Int = 20_000_000
    }
}
