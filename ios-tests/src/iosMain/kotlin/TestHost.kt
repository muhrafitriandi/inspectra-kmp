package io.github.muhrafitriandi.inspectra.test

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.window.ComposeUIViewController
import io.github.muhrafitriandi.inspectra.Inspectra
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.ToolRisk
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
    override val risk = ToolRisk.Observe
    override val buttonNote = MutableStateFlow<String?>(null)

    @Composable
    override fun Content() = Column {
        Text("Tool content")
        Button({ buttonNote.value = "MOCK" }) { Text("Simulate") }
    }

    override fun clear() = Unit
}
