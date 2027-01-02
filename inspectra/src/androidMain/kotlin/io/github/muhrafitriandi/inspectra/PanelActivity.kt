package io.github.muhrafitriandi.inspectra

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/** The panel has an activity of its own, so the app's screens stay as they are underneath. */
internal class PanelActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val session = Inspectra.session
        // An old shortcut, opened in a build that doesn't start Inspectra.
        if (session == null) return finish()
        enableEdgeToEdge()
        setContent { Panel(session, onClose = ::finish, onShare = ::share, onBack = { enabled, back -> BackHandler(enabled, back) }) }
    }
}
