package io.github.muhrafitriandi.sample

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.muhrafitriandi.inspectra.Inspectra
import io.github.muhrafitriandi.inspectra.core.InspectraEnvironment
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import io.github.muhrafitriandi.inspectra.start
import platform.Foundation.NSBundle
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTimer

/** Internal builds: all of the app's Inspectra code is in this folder. */
fun startDevTools() {
    Inspectra.start(
        environment = InspectraEnvironment(name = "UAT", color = Color(0xFFFF9800), isProduction = false),
        tools = listOf(AboutTool()),
    )
    // An app's own way in, here on a timer for a test.
    if ("-open-later" in NSProcessInfo.processInfo.arguments) {
        NSTimer.scheduledTimerWithTimeInterval(12.0, repeats = false) { Inspectra.open() }
    }
}

/** The smallest tool there is, to show the contract. */
private class AboutTool : InspectraTool {
    override val id = "about"
    override val title = "About this app"
    override val risk = ToolRisk.Observe

    @Composable
    override fun Content() = Text("Bundle: ${NSBundle.mainBundle.bundleIdentifier}")

    override fun clear() = Unit
}
