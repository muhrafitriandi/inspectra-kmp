package io.github.muhrafitriandi.inspectra.network

import androidx.compose.ui.platform.ClipEntry
import kotlin.time.Instant

internal expect fun textClip(text: String): ClipEntry

/** Hours, minutes and seconds on the device's clock. */
internal expect fun clockTime(instant: Instant): String
