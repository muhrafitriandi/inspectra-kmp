package dev.host.ios

import dev.inspectra.spike.IosOverlay

fun startDevTools() = IosOverlay.install(environment = "UAT")
