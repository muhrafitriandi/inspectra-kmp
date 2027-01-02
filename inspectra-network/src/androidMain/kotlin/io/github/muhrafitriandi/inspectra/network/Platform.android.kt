package io.github.muhrafitriandi.inspectra.network

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.toClipEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Instant

internal actual fun textClip(text: String): ClipEntry = ClipData.newPlainText("Inspectra", text).toClipEntry()

// English, as the rest of Inspectra, and always with a 24-hour clock.
internal actual fun localTime(instant: Instant, pattern: String): String = SimpleDateFormat(pattern, Locale.ENGLISH).format(Date(instant.toEpochMilliseconds()))
