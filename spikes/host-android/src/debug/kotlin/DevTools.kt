package dev.host.android

import android.app.Application
import dev.inspectra.spike.AndroidOverlay

fun startDevTools(application: Application) = AndroidOverlay.install(application, environment = "UAT")
