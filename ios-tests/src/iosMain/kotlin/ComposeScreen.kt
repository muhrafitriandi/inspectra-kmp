package io.github.muhrafitriandi.inspectra.test

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

@Composable
internal fun ComposeScreen() = MaterialTheme {
    var taps by remember { mutableStateOf(0) }
    var text by remember { mutableStateOf("") }
    var dialog by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            Text("Taps: $taps")
            Button({ taps++ }) { Text("Tap screen") }
            OutlinedTextField(text, { text = it }, Modifier.testTag("test.field"), label = { Text("Name") })
            Text("Typed: $text")
            Button({ dialog = true }) { Text("Show dialog") }
        }
    }
    if (dialog) AlertDialog({ dialog = false }, { Button({ dialog = false }) { Text("Close dialog") } }, text = { Text("Test dialog") })
}
