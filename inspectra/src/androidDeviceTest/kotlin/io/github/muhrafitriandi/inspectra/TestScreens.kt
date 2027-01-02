package io.github.muhrafitriandi.inspectra

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.LocalToolHost
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import io.github.muhrafitriandi.inspectra.core.ToolStatus
import io.github.muhrafitriandi.inspectra.core.ui.ScreenBar
import io.github.muhrafitriandi.inspectra.core.ui.ToolIcons
import kotlinx.coroutines.flow.MutableStateFlow
import android.widget.Button as ViewButton

class ComposeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ComposeScreen() }
    }
}

/** A plain `Activity`, without Compose or androidx. */
class PlainActivity : Activity() {
    /** The flags of the last touch on the button: they say whether it came through another window. */
    var touchFlags = 0
        private set

    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val button = ViewButton(this).apply {
            text = "PAY"
            // Banking apps refuse touches that come through another window.
            filterTouchesWhenObscured = true
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) touchFlags = event.flags
                false
            }
            setOnClickListener { text = "PAID" }
        }
        val wrap = FrameLayout.LayoutParams.WRAP_CONTENT
        setContentView(FrameLayout(this).apply { addView(button, FrameLayout.LayoutParams(wrap, wrap, Gravity.CENTER)) })
    }
}

internal object TestTool : InspectraTool {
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
        val host = LocalToolHost.current
        var file by remember { mutableStateOf("") }
        Button({ host.pickFile { file = "${it.name}: ${it.text}" } }) { Text("Pick a file") }
        Text(file)
    }
}

@Composable
private fun ComposeScreen() = MaterialTheme {
    var taps by remember { mutableStateOf(0) }
    var text by remember { mutableStateOf("") }
    var dialog by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            Text("Taps: $taps")
            Button({ taps++ }) { Text("Tap screen") }
            OutlinedTextField(text, { text = it }, label = { Text("Name") })
            Text("Typed: $text")
            Button({ dialog = true }) { Text("Show dialog") }
        }
    }
    if (dialog) AlertDialog({ dialog = false }, { Button({ dialog = false }) { Text("Close dialog") } }, text = { Text("Test dialog") })
}
