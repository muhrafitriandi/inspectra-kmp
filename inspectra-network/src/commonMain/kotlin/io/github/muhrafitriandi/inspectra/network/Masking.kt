package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Redaction

/** Turns what went over the network into what may be kept. */
internal class Masking(private val redaction: Redaction) {
    fun url(url: String): String = redaction.url(url)

    fun headers(headers: List<Pair<String, String>>): List<Pair<String, String>> = headers.map { (name, value) ->
        name to when {
            redaction.isSensitive(name) -> Redaction.MASK

            // These hold one URL, which can be relative.
            name.lowercase() in setOf("location", "content-location", "referer") -> redaction.url(value)

            else -> redaction.urlsIn(value)
        }
    }

    /** Messages of network errors often name the URL, and can quote a header. */
    fun reason(cause: Throwable, headers: List<Pair<String, String>>): String {
        // `Bearer abc`, and `abc` alone.
        val secrets = headers.filter { (name, _) -> redaction.isSensitive(name) }.flatMap { (_, value) -> listOf(value, value.substringAfter(' ')) }
        val message = cause.message?.let { text ->
            secrets.filter { it.isNotBlank() }.sortedByDescending { it.length }.fold(redaction.urlsIn(text)) { all, secret -> all.replace(secret, Redaction.MASK) }
        }
        return listOfNotNull(cause::class.simpleName, message).joinToString(": ")
    }

    fun body(
        headers: List<Pair<String, String>>,
        bytes: ByteArray?,
        size: Long?,
        limit: Int,
    ): NetworkBody {
        fun hidden(note: String) = NetworkBody(null, size, note)
        if (size == 0L) return NetworkBody(null, 0, null)
        if (size != null && size > limit) return hidden("Too large to keep")
        if (bytes == null) return hidden("Sent as a stream, so it can't be shown")

        val type = headers.valueOf("content-type")?.substringBefore(';')?.trim()?.lowercase()
        val text = try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            val encoding = headers.valueOf("content-encoding")
            return hidden(if (encoding != null) "Compressed with $encoding" else "${type ?: "This"} isn't text")
        }
        if (type == "application/x-www-form-urlencoded") return NetworkBody(redaction.query(text), size, null)
        redaction.json(text)?.let { return NetworkBody(it, size, null) }
        val isJson = type != null && type.endsWith("json")
        return hidden(if (isJson) "Not valid JSON, so it can't be masked" else "${type ?: "Text without a type"} can't be masked, so it isn't shown")
    }

    private fun List<Pair<String, String>>.valueOf(name: String) = firstOrNull { it.first.equals(name, ignoreCase = true) }?.second
}
