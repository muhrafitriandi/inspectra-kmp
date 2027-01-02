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

    /** What is kept already, before it goes somewhere else or after it came from there. A text without names stays as it is. */
    fun again(call: NetworkCall): NetworkCall = call.copy(
        url = url(call.url),
        requestHeaders = headers(call.requestHeaders),
        requestBody = again(call.requestBody),
        responseHeaders = headers(call.responseHeaders),
        responseBody = call.responseBody?.let(::again),
    )

    fun again(mock: Mock): Mock = mock.copy(
        url = url(mock.url),
        answer = mock.answer.copy(headers = headers(mock.answer.headers), body = again(mock.answer.body)),
    )

    private fun again(body: NetworkBody) = body.copy(text = body.text?.let(::again))

    private fun again(text: String): String {
        val json = if (jsonOrNull(text) == null) null else redaction.json(text)
        return when {
            json == jsonOrNull(text)?.toString() -> text
            json != null -> prettyJson(json) ?: json
            Form.matches(text) -> redaction.query(text)
            else -> redaction.urlsIn(text)
        }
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

    private companion object {
        val Form = Regex("""[^=&\s]+=[^&\s]*(&[^=&\s]+=[^&\s]*)*""")
    }

    private fun List<Pair<String, String>>.valueOf(name: String) = firstOrNull { it.first.equals(name, ignoreCase = true) }?.second
}
