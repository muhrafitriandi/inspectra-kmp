package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.muhrafitriandi.inspectra.core.Redaction

/**
 * A mock while someone edits it. The tool holds it, not the screen: a body can be too large for Android's saved state, and it has
 * to survive a rotation.
 */
internal class MockForm(
    private val mock: Mock,
    val isNew: Boolean = false,
    /** Something about the call it was made from. */
    val hint: String? = null,
) {
    var url by mutableStateOf(mock.url)
    var method by mutableStateOf(mock.method.orEmpty())
    var bodyContains by mutableStateOf(mock.bodyContains)
    var failure by mutableStateOf(mock.answer.failure)
    var status by mutableStateOf(mock.answer.status.toString())
    var headers by mutableStateOf(mock.answer.headers.joinToString("\n") { (name, value) -> "$name: $value" })
    var body by mutableStateOf(mock.answer.body)
    var delay by mutableStateOf(mock.answer.delayMillis.toString())

    /** Mistakes show after the first try to save, not while typing. */
    var showErrors by mutableStateOf(false)

    val id: Long get() = mock.id

    val urlError: String?
        get() = if (url.trim().startsWith("http") || url.trim().startsWith("*")) null else "Start with https:// or *"

    val statusError: String?
        get() = if (failure != null || statusValue() != null) null else "A number from 200 to 599"

    val headersError: String?
        get() = if (failure != null || headerValues() != null) null else "One \"Name: value\" a line, without special characters"

    val delayError: String?
        get() = if (delayValue() != null) null else "A number up to $MAX_DELAY_MILLIS"

    /** Null when something is wrong. */
    fun toMock(): Mock? {
        if (listOfNotNull(urlError, statusError, headersError, delayError).isNotEmpty()) return null
        // What a failure doesn't use stays as far as it makes sense, for when it becomes a response again.
        val answer = MockAnswer(
            failure = failure,
            status = statusValue() ?: mock.answer.status,
            headers = headerValues() ?: mock.answer.headers,
            body = body,
            delayMillis = delayValue() ?: 0,
        )
        return mock.copy(method = method.trim().uppercase().ifEmpty { null }, url = url.trim(), bodyContains = bodyContains, answer = answer)
    }

    private fun statusValue() = status.trim().toIntOrNull()?.takeIf { it in 200..599 }

    private fun delayValue() = if (delay.isBlank()) 0 else delay.trim().toLongOrNull()?.takeIf { it in 0..MAX_DELAY_MILLIS }

    /** Null when a line isn't a header. An HTTP client would fail on it, in the app's own call. */
    private fun headerValues(): List<Pair<String, String>>? = headers.lines().filter { it.isNotBlank() }.map { line ->
        val match = Header.matchEntire(line.trim()) ?: return null
        match.groupValues[1] to match.groupValues[2]
    }

    private companion object {
        const val MAX_DELAY_MILLIS = 600_000L
        val Header = Regex("""([!#$%&'*+.^_`|~0-9A-Za-z-]+):[ \t]*([\t -~]*)""")
    }
}

/** A form for a mock that answers as this call did. */
internal fun NetworkCall.toMockForm(id: Long): MockForm {
    val mock = toMock(id)
    val hint = when {
        mock.answer.failure != null -> null
        responseBody?.note != null -> "The body of this call wasn't kept (${responseBody.note}), so the mock starts without one."
        Redaction.MASK in mock.answer.body -> "Masked values are still masked in this body. Replace them if the app needs them."
        else -> null
    }
    return MockForm(mock, isNew = true, hint)
}
