package io.github.muhrafitriandi.sample

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

fun sampleViewController(): UIViewController = ComposeUIViewController(configure = { enforceStrictPlistSanityCheck = false }) { SampleApp() }
