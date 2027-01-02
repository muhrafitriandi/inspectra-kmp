package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.core.Tone

/** What a field says about its value. A mistake keeps the mock from being saved. */
internal data class FieldNote(
    val text: String,
    val tone: Tone = Tone.Neutral,
    val isMistake: Boolean = false,
)

/**
 * A mock while someone edits it. The tool holds it, not the screen: a body can be too large for Android's saved state, and it has
 * to survive a rotation.
 *
 * @property recorded the answer of the call it is made from.
 */
internal class MockForm(
    private val mock: Mock,
    val isNew: Boolean = false,
    val recorded: MockAnswer? = null,
    /** Something about the call it was made from. */
    val hint: String? = null,
) {
    var url by mutableStateOf(mock.url)
    var method by mutableStateOf(mock.method.orEmpty())
    var bodyContains by mutableStateOf(mock.bodyContains)
    var failure by mutableStateOf(mock.answer.failure)
    var status by mutableStateOf(mock.answer.status.toString())
    var headers by mutableStateOf(mock.answer.headers.toHeaderText())
    val body = BodyState(mock.answer.body)
    var delay by mutableStateOf(mock.answer.delayMillis.takeIf { it > 0 }?.toString().orEmpty())

    /** The field that is being added or changed. */
    var field by mutableStateOf<FieldForm?>(null)

    val id: Long get() = mock.id

    private val wantedMethod get() = method.trim().uppercase()

    fun methodNote(): FieldNote? = methodNote(wantedMethod)

    /** @param calls what was recorded, to try the mock on. */
    fun urlNote(calls: List<NetworkCall>): FieldNote {
        val pattern = url.trim()
        if (listOf("/", "*", "http://", "https://").none { pattern.startsWith(it, ignoreCase = true) }) return FieldNote("Start with /, https:// or *", Tone.Bad, isMistake = true)
        if (pattern.any { it.isWhitespace() }) return FieldNote("An address has no spaces", Tone.Bad, isMistake = true)
        val draft = mock.copy(method = wantedMethod.ifEmpty { null }, url = pattern, bodyContains = bodyContains)
        val fitting = calls.filter { draft.matches(it.method, it.url, it.requestBody.text?.encodeToByteArray()) }
        if (fitting.isEmpty()) return FieldNote("Fits none of the recorded calls. It can still fit a later one.")
        val names = fitting.map { "${it.method} ${it.address.path}" }.distinct()
        return FieldNote("Fits ${fitting.size} of the recorded calls: ${names.take(2).joinToString()}${if (names.size > 2) "…" else ""}", Tone.Good)
    }

    fun statusNote(): FieldNote = statusNote(status)

    fun delayNote(): FieldNote? {
        val value = delayValue() ?: return FieldNote("A number from 0 to 600,000", Tone.Bad, isMistake = true)
        val late = if (value >= 15_000) ". The app may give up first, if its own timeout is shorter" else ""
        return when {
            value == 0L -> FieldNote("Answers at once")
            value < 1_000 -> null
            else -> FieldNote("${delayText(value)}$late")
        }
    }

    fun headersNote(): FieldNote? = headersNote(headers)

    /** About what the app gets, which isn't always what stands here. */
    fun bodyNote(): FieldNote? {
        val value = status.trim().toIntOrNull()
        val text = body.text
        return when {
            wantedMethod == "HEAD" -> FieldNote("An answer to HEAD never has a body. The app gets none.")
            value in NoBody -> FieldNote("An answer with $value never has a body. The app gets none.")
            body.mistake != null -> FieldNote("Mistake in ${body.mistake}. The app gets it exactly like this.", Tone.Warning)
            Redaction.MASK in text -> FieldNote("Hidden values are still hidden in this body. Replace them if the app needs them.", Tone.Warning)
            else -> null
        }
    }

    /** The first thing that is wrong. A failure has no status and no headers. */
    fun problem(): String? = (listOf(methodNote(), urlNote(emptyList()), delayNote()) + if (failure == null) listOf(statusNote(), headersNote()) else emptyList())
        .firstOrNull { it?.isMistake == true }
        ?.text

    /** Null when something is wrong. */
    fun toMock(): Mock? {
        if (problem() != null) return null
        return mock.copy(method = wantedMethod.ifEmpty { null }, url = url.trim(), bodyContains = bodyContains, answer = answer())
    }

    /** What a failure doesn't use stays as far as it makes sense, for when it becomes a response again. */
    private fun answer() = MockAnswer(
        failure = failure,
        status = status.trim().toIntOrNull()?.takeIf { it in 200..999 } ?: mock.answer.status,
        headers = headerValues() ?: mock.answer.headers,
        body = body.text,
        delayMillis = delayValue() ?: 0,
    )

    /** Only those that make sense here, with what they would answer. */
    private fun situations() = answer().let { current -> Situation.entries.mapNotNull { situation -> situation.answer(current, recorded)?.let { situation to it } } }

    /** The situations to choose from, and the one that the form is in now. */
    fun choices(): Pair<List<Situation>, Situation?> = situations().let { all ->
        val current = answer()
        all.map { it.first } to all.firstOrNull { (_, answer) -> if (answer.failure != null) answer.failure == failure else answer == current }?.first
    }

    fun choose(situation: Situation) {
        val answer = situation.answer(answer(), recorded) ?: return
        failure = answer.failure
        if (answer.failure != null) return
        status = answer.status.toString()
        headers = answer.headers.toHeaderText()
        body.text = answer.body
    }

    /** Whether leaving would lose something. */
    fun isChanged(): Boolean = toMock() != mock

    private fun delayValue() = if (delay.isBlank()) 0 else delay.trim().toLongOrNull()?.takeIf { it in 0..MAX_DELAY_MILLIS }

    private fun headerValues() = headersOf(headers)

    private companion object {
        val NoBody = setOf(204, 205, 304)
    }
}

internal const val MAX_DELAY_MILLIS = 600_000L

/** @param method in capitals. Empty for every method. */
internal fun methodNote(method: String): FieldNote? = when {
    !Token.matches(method) -> FieldNote("Letters, digits and dashes, no spaces", Tone.Bad, isMistake = true)
    method.isNotEmpty() && Methods.none { it.first == method } -> FieldNote("Custom method")
    else -> null
}

internal fun statusNote(status: String): FieldNote {
    val value = status.trim().toIntOrNull()
    return when {
        status.isBlank() -> FieldNote("Pick one or type a number", Tone.Bad, isMistake = true)
        value in 100..199 -> FieldNote("1xx only announces an answer, it never is one. Use 200 or higher", Tone.Bad, isMistake = true)
        value !in 200..999 -> FieldNote("A number from 200 to 999", Tone.Bad, isMistake = true)
        else -> StatusNames[value]?.let { FieldNote(it, toneOf(value!!)) } ?: FieldNote("Custom status")
    }
}

internal fun headersNote(text: String): FieldNote? = if (headersOf(text) ==
    null
) {
    FieldNote("One \"Name: value\" a line, without special characters", Tone.Bad, isMistake = true)
} else {
    null
}

/** One a line. Null when a line isn't a header. */
internal fun headersOf(text: String, anyValue: Boolean = false): List<Pair<String, String>>? =
    text.lines().filter { it.isNotBlank() }.map { headerLine(it, anyValue) ?: return null }

/** @param anyValue also takes what an HTTP client would fail on, in the app's own call: fine for a call that isn't sent. */
internal fun headerLine(line: String, anyValue: Boolean = false): Pair<String, String>? {
    val match = (if (anyValue) AnyHeader else Header).matchEntire(line.trim()) ?: return null
    return match.groupValues[1] to match.groupValues[2]
}

internal fun List<Pair<String, String>>.toHeaderText(): String = joinToString("\n") { (name, value) -> "$name: $value" }

private val Header = Regex("""([!#$%&'*+.^_`|~0-9A-Za-z-]+):[ \t]*([\t -~]*)""")
private val AnyHeader = Regex("""([^:\s]+):\s*(.*)""", RegexOption.DOT_MATCHES_ALL)
private val Token = Regex("""[!#$%&'*+.^_`|~0-9A-Z-]*""")

/** With what they are for. Any other can be typed. */
internal val Methods: List<Pair<String, String>> = listOf(
    "GET" to "Read",
    "POST" to "Create or act",
    "PUT" to "Replace",
    "PATCH" to "Change a part",
    "DELETE" to "Remove",
    "HEAD" to "Headers only",
    "OPTIONS" to "Ask what is allowed",
    "TRACE" to "Echo the request",
    "CONNECT" to "Open a tunnel",
)

/** A form for a mock that answers as this call did. */
internal fun NetworkCall.toMockForm(id: Long): MockForm {
    val mock = toMock(id)
    val hint = responseBody?.note?.let { "The body of this call wasn't kept ($it), so the mock starts without one." }
    return MockForm(mock, isNew = true, mock.answer, hint)
}

/** Such as "300 ms" or "1.5 seconds". */
internal fun delayText(millis: Long): String {
    if (millis < 1_000) return "$millis ms"
    val rest = (millis % 1_000).toString().padStart(3, '0').trimEnd('0')
    val seconds = "${millis / 1_000}" + if (rest.isEmpty()) "" else ".$rest"
    return if (seconds == "1") "1 second" else "$seconds seconds"
}
