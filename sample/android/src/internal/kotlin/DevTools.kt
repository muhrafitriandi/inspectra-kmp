package io.github.muhrafitriandi.sample

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.muhrafitriandi.inspectra.Inspectra
import io.github.muhrafitriandi.inspectra.core.InspectraEnvironment
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import io.github.muhrafitriandi.inspectra.start

/** Internal builds (debug and uat): all of the app's Inspectra code is in this folder. */
fun startDevTools(application: Application) = Inspectra.start(
    application = application,
    environment = InspectraEnvironment(name = "UAT", color = Color(0xFFFF9800), isProduction = false),
    tools = listOf(AboutTool(application)),
)

/** The smallest tool there is, to show the contract. */
private class AboutTool(private val application: Application) : InspectraTool {
    override val id = "about"
    override val title = "About this app"
    override val risk = ToolRisk.Observe

    @Composable
    override fun Content() = Text("Package: ${application.packageName}")

    override fun clear() = Unit
}
