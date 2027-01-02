package io.github.muhrafitriandi.inspectra.network

import androidx.compose.ui.platform.ClipEntry
import kotlin.time.Instant

internal expect fun textClip(text: String): ClipEntry

/** On the device's clock. [pattern] as in Unicode, such as `HH:mm:ss`; both platforms read it the same way. */
internal expect fun localTime(instant: Instant, pattern: String): String

internal fun clockTime(instant: Instant): String = localTime(instant, "HH:mm:ss")
