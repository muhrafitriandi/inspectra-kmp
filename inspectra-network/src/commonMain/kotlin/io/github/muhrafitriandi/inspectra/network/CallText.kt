package io.github.muhrafitriandi.inspectra.network

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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

/** Whether each word of [query] is in the method, the URL, the status or the reason of a failure. */
internal fun NetworkCall.matches(query: String): Boolean {
    val text = listOfNotNull(method, url, status, (outcome as? Outcome.Failed)?.reason).joinToString("\n")
    return query.split(' ').all { text.contains(it, ignoreCase = true) }
}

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

/** [text] in lines that are short enough to draw, and with JSON spread out. */
internal fun readableLines(text: String): List<String> = (prettyJson(text) ?: text).lines().flatMap { if (it.length > LINE) it.chunked(LINE) else listOf(it) }

/** Null when [text] isn't a JSON object or array. */
internal fun prettyJson(text: String): String? = try {
    Json.parseToJsonElement(text).takeIf { it !is JsonPrimitive }?.spread()
} catch (_: SerializationException) {
    null
}

/** Not with Json's own pretty printing: that reads numbers as doubles, so 1.50 becomes 1.5 and long ones lose digits. */
private fun JsonElement.spread(indent: String = ""): String {
    val inner = "$indent  "
    fun block(
        open: String,
        close: String,
        items: List<String>,
    ) = if (items.isEmpty()) open + close else items.joinToString(",\n", "$open\n", "\n$indent$close") { inner + it }
    return when (this) {
        is JsonObject -> block("{", "}", entries.map { (name, value) -> "${JsonPrimitive(name)}: ${value.spread(inner)}" })
        is JsonArray -> block("[", "]", map { it.spread(inner) })
        is JsonPrimitive -> toString()
    }
}

private const val LINE = 2_000
