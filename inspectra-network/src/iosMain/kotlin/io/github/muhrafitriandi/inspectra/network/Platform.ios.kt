package io.github.muhrafitriandi.inspectra.network

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.dateWithTimeIntervalSince1970
import kotlin.time.Instant

@OptIn(ExperimentalComposeUiApi::class)
internal actual fun textClip(text: String): ClipEntry = ClipEntry.withPlainText(text)

private val format = NSDateFormatter().apply {
    // Otherwise a device set to a 12-hour clock changes the format.
    locale = NSLocale(localeIdentifier = "en_US_POSIX")
    dateFormat = "HH:mm:ss"
}

internal actual fun clockTime(instant: Instant): String = format.stringFromDate(NSDate.dateWithTimeIntervalSince1970(instant.toEpochMilliseconds() / 1000.0))
