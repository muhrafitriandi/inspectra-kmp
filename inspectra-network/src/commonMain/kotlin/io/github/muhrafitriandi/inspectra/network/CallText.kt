package io.github.muhrafitriandi.inspectra.network

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The call as a command for a terminal. Masked values stay masked, so fill those in before running it. */
internal fun NetworkCall.toCurl(): String {
    val options = listOfNotNull(
        // Otherwise curl reads brackets in a URL as a range.
        "--globoff".takeIf { url.any { it in "[]{}" } },
        when {
            method == "HEAD" -> "--head"
            method != "GET" || requestBody.text != null -> "-X $method"
            else -> null
        },
    )
    val sent = requestHeaders
        // curl works these out itself.
        .filterNot { (name, _) -> name.lowercase() in setOf("content-length", "host") }
        .map { (name, value) -> "-H ${"$name: $value".quoted()}" }
    val body = requestBody.text?.let { "--data-raw ${it.quoted()}" }
    val command = (listOf((listOf("curl") + options + url.quoted()).joinToString(" ")) + sent + listOfNotNull(body)).joinToString(" \\\n  ")
    return requestBody.note?.let { "# The body is missing: $it\n$command" } ?: command
}

/** In single quotes a shell reads everything as it is, except a single quote. */
private fun String.quoted() = "'" + replace("'", "'\\''") + "'"

internal fun sizeText(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${oneDecimal(bytes, 1024)} KB"
    else -> "${oneDecimal(bytes, 1024 * 1024)} MB"
}

internal fun durationText(duration: Duration): String {
    val milliseconds = duration.inWholeMilliseconds
    return if (duration < 1.seconds) "$milliseconds ms" else "${oneDecimal(milliseconds, 1000)} s"
}

private fun oneDecimal(value: Long, unit: Long) = "${value / unit}.${value % unit * 10 / unit}"

/** Such as "get-v1-orders-422", for the name of a file. */
internal fun String.slug(): String = lowercase().map {
    if (it in 'a'..'z' ||
        it in '0'..'9'
    ) {
        it
    } else {
        '-'
    }
}.joinToString("").split('-').filter { it.isNotEmpty() }.joinToString("-").take(60).ifEmpty { "inspectra" }
