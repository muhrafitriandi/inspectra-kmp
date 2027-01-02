package io.github.muhrafitriandi.inspectra

import android.content.ActivityNotFoundException
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The panel has an activity of its own, so the app's screens stay as they are underneath. */
internal class PanelActivity : ComponentActivity() {
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch { Inspectra.session?.picked(withContext(Dispatchers.IO) { read(uri) }) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val session = Inspectra.session
        // An old shortcut, opened in a build that doesn't start Inspectra.
        if (session == null) return finish()
        enableEdgeToEdge()
        setContent { Panel(session, onClose = ::finish, onShare = ::share, onPickFile = ::pickFile, onBack = { enabled, back -> BackHandler(enabled, back) }) }
    }

    private fun pickFile(): Unit = try {
        // Not by type: no app knows what an .inspectra.json or a .har file is.
        picker.launch(arrayOf("*/*"))
    } catch (e: ActivityNotFoundException) {
        Log.w("Inspectra", "This device has no file picker", e)
        Unit
    }
}
