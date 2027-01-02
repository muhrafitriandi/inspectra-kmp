package io.github.muhrafitriandi.inspectra.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * For a tool with screens of its own: while this is part of the tool's content, Back in the panel (the button and Android's
 * gesture) calls [onBack] instead of leaving the tool. The last one added goes first.
 */
@InternalInspectraApi
@Composable
public fun ToolBackHandler(onBack: () -> Unit) {
    val back = LocalToolBack.current ?: return
    val current by rememberUpdatedState(onBack)
    DisposableEffect(back) {
        val handler = { current() }
        back.handlers += handler
        onDispose { back.handlers -= handler }
    }
}

/** The panel's side of [ToolBackHandler]. */
@InternalInspectraApi
public class ToolBack {
    internal val handlers = mutableListOf<() -> Unit>()

    /** Whether the tool had a screen of its own to go back from. */
    public fun handle(): Boolean {
        val last = handlers.lastOrNull() ?: return false
        last()
        return true
    }
}

@InternalInspectraApi
public val LocalToolBack: ProvidableCompositionLocal<ToolBack?> = staticCompositionLocalOf { null }
