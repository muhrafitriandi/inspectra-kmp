package io.github.muhrafitriandi.inspectra.network

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.toClipEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Instant

internal actual fun textClip(text: String): ClipEntry = ClipData.newPlainText("Inspectra", text).toClipEntry()

internal actual fun clockTime(instant: Instant): String = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date(instant.toEpochMilliseconds()))
