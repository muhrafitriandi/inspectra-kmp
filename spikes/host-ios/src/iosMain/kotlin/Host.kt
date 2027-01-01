package dev.host.ios

import androidx.compose.ui.window.ComposeUIViewController
import dev.host.shared.App

fun hostViewController() = ComposeUIViewController(configure = { enforceStrictPlistSanityCheck = false }) { App() }
