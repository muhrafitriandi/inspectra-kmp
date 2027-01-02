package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.Redaction
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * Answers a call instead of the server.
 *
 * @property method null for every method.
 * @property url without a query, or with the parameters that matter. A `*` stands for any text. With a `/` in front it is a path, and
 * fits every server.
 * @property bodyContains empty for every body.
 */
@Serializable
internal data class Mock(
    val id: Long,
    val isOn: Boolean = true,
    val method: String? = null,
    val url: String,
    val bodyContains: String = "",
    val answer: MockAnswer = MockAnswer(),
)

/**
 * @property failure when set, the app gets no response, and the rest except the delay doesn't count.
 * @property playedFrom the collection that it comes from. Null for a mock.
 */
@Serializable
@InternalInspectraApi
public data class MockAnswer(
    val failure: MockFailure? = null,
    val status: Int = 200,
    val headers: List<Pair<String, String>> = listOf("Content-Type" to "application/json"),
    val body: String = "",
    val delayMillis: Long = 0,
    @Transient val playedFrom: String? = null,
)

@InternalInspectraApi
public enum class MockFailure { NoConnection, Timeout }

internal fun Mock.matches(
    method: String,
    url: String,
    body: ByteArray?,
): Boolean = (this.method == null || this.method.equals(method, ignoreCase = true)) &&
    urlMatches(this.url, url) &&
    (bodyContains.isEmpty() || body?.decodeToString()?.contains(bodyContains) == true)

private fun urlMatches(pattern: String, url: String): Boolean {
    val address = url.substringBefore('#')
    val parameters = address.substringAfter('?', "").split('&')
    val wanted = pattern.substringAfter('?', "").split('&').filter { it.isNotEmpty() }
    val target = if (pattern.startsWith('/')) Address(url).path else address.substringBefore('?').withoutUser()
    return textMatches(pattern.substringBefore('?'), target) &&
        wanted.all { parameter -> parameters.any { textMatches(parameter, it) } }
}

/** Not a regular expression: dots and question marks in a URL mean themselves. */
private fun textMatches(pattern: String, text: String): Boolean {
    val parts = pattern.split('*')
    if (parts.size == 1) return pattern.equals(text, ignoreCase = true)
    if (text.length < parts.first().length + parts.last().length) return false
    if (!text.startsWith(parts.first(), ignoreCase = true) || !text.endsWith(parts.last(), ignoreCase = true)) return false
    // Between those two, each part may take the first place it finds: that leaves the most room for the next.
    val end = text.length - parts.last().length
    var position = parts.first().length
    for (part in parts.subList(1, parts.size - 1)) {
        val found = text.indexOf(part, position, ignoreCase = true)
        if (found < 0 || found + part.length > end) return false
        position = found + part.length
    }
    return true
}

private fun String.withoutUser(): String {
    val start = indexOf("://").let { if (it < 0) return this else it + 3 }
    val end = indexOf('/', start).let { if (it < 0) length else it }
    val at = substring(start, end).lastIndexOf('@')
    return if (at < 0) this else removeRange(start, start + at + 1)
}

/** A mock that answers as the server did this time. What was masked is missing, or still masked in the body. */
internal fun NetworkCall.toMock(id: Long): Mock {
    val reason = (outcome as? Outcome.Failed)?.reason
    val failure = when {
        reason == null -> null
        reason.contains("timeout", ignoreCase = true) -> MockFailure.Timeout
        else -> MockFailure.NoConnection
    }
    val headers = responseHeaders.filterNot { (name, value) -> Redaction.MASK in value || name.lowercase() in OfTheOriginalBody + ForCaches }
    val body = responseBody?.text?.let { prettyJson(it) ?: it }.orEmpty()
    return Mock(id, method = method, url = address.path, answer = MockAnswer(failure, status ?: 200, headers, body))
}

/** They describe the body as it was sent, which isn't the one that a mock answers with. */
private val OfTheOriginalBody: Set<String> = setOf("content-length", "content-encoding", "transfer-encoding")

/** With these, the app's cache could keep the mock and go on answering with it after it is switched off. */
private val ForCaches = setOf("date", "etag", "last-modified", "expires", "cache-control", "age")

/** Without what could contradict the body, which is always sent as UTF-8. */
internal fun MockAnswer.withHonestHeaders(): MockAnswer = copy(
    headers = headers.filterNot { (name, _) -> name.lowercase() in OfTheOriginalBody }.map { (name, value) ->
        name to if (name.equals("Content-Type", ignoreCase = true)) value.replace(OtherCharset, "") else value
    },
)

private val OtherCharset = Regex("""\s*;\s*charset=(?!"?utf-8)[^;]*""", RegexOption.IGNORE_CASE)
