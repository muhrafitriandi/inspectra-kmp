package io.github.muhrafitriandi.inspectra.test

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.window.ComposeUIViewController
import io.github.muhrafitriandi.inspectra.Inspectra
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.SharedContent
import io.github.muhrafitriandi.inspectra.core.SharedFile
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import io.github.muhrafitriandi.inspectra.core.ToolStatus
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import io.github.muhrafitriandi.inspectra.start
import kotlinx.coroutines.flow.MutableStateFlow
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTimer
import platform.UIKit.UIViewController

/** What an app does when it starts. */
fun startInspectra() {
    Inspectra.start(listOf(TestTool))
    // Without a tap on the button, for a test.
    if ("-open-later" in NSProcessInfo.processInfo.arguments) {
        NSTimer.scheduledTimerWithTimeInterval(12.0, repeats = false) { Inspectra.open() }
    }
}

fun composeViewController(): UIViewController = ComposeUIViewController(configure = { enforceStrictPlistSanityCheck = false }) { ComposeScreen() }

private object TestTool : InspectraTool {
    override val id = "test"
    override val title = "Test tool"
    override val icon = ToolIcons.Network
    override val risk = ToolRisk.Observe
    override val buttonNote = MutableStateFlow<String?>(null)
    override val status = MutableStateFlow<ToolStatus?>(null)

    @Composable
    override fun Content() = Column {
        ScreenBar(title, isFirst = true)
        Text("Tool content")
        Button({
            buttonNote.value = "MOCK"
            status.value = ToolStatus("3 calls", problems = 2)
        }) { Text("Simulate") }
        val host = LocalToolHost.current
        Button({ host.share(SharedContent(listOf(SharedFile("inspectra-test.md", "Hello")))) }) { Text("Share a file") }
        Button({ host.pickFile {} }) { Text("Pick a file") }
    }
}
