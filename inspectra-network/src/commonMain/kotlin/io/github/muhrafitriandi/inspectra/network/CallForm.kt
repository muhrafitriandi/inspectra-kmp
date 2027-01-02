package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.muhrafitriandi.inspectra.core.Tone
import kotlin.time.Clock

/** The headers and the body of a request or a response, while someone edits them. */
internal class MessageForm(
    headers: List<Pair<String, String>>,
    private val original: NetworkBody?,
) {
    var headers by mutableStateOf(headers.toHeaderText())
    private val originalText = original?.text?.let { prettyJson(it) ?: it }.orEmpty()
    val body = BodyState(originalText)

    /** The field that is being added or changed. */
    var field by mutableStateOf<FieldForm?>(null)

    /** Masked values aren't ASCII, and this is never sent: any value will do. */
    fun headerValues(): List<Pair<String, String>>? = headersOf(headers, anyValue = true)

    fun headersNote(): FieldNote? = if (headerValues() == null) FieldNote("One \"Name: value\" a line", Tone.Bad, isMistake = true) else null

    fun bodyNote(): FieldNote? = when {
        body.mistake != null -> FieldNote("Mistake in ${body.mistake}. It is kept exactly like this.", Tone.Warning)
        body.text.isBlank() -> original?.note?.let { FieldNote("The body of this call wasn't kept ($it).", Tone.Warning) }
        else -> null
    }

    /** Unchanged, it also keeps why there is none. */
    fun toBody(): NetworkBody? = when {
        body.text == originalText -> original
        body.text.isBlank() -> NetworkBody(null, 0, null)
        else -> NetworkBody(body.text, body.text.encodeToByteArray().size.toLong(), null)
    }
}

/**
 * A saved call while someone edits it. The tool holds it, as it does a [MockForm].
 *
 * @property saved the one that changes. Null for a new one.
 * @param start what the fields start with.
 */
internal class CallForm(
    val collectionId: Long,
    val saved: SavedCall?,
    start: NetworkCall,
    group: String = "",
) {
    /** Where everything comes from that has no field, such as the time. */
    private var base = start
    var method by mutableStateOf(start.method)
    var url by mutableStateOf(start.url)
    var group by mutableStateOf(group)
    var isRequest by mutableStateOf(false)
    var status by mutableStateOf((start.status ?: 200).toString())

    /** Not when the call failed: then there is nothing to edit, until someone writes an answer. */
    var hasAnswer by mutableStateOf(start.status != null)
    var request by mutableStateOf(MessageForm(start.requestHeaders, start.requestBody))
        private set
    var response by mutableStateOf(MessageForm(start.responseHeaders, start.responseBody))
        private set
    val message: MessageForm get() = if (isRequest) request else response
    val isNew: Boolean get() = saved == null
    private val before = values()

    private val wantedMethod get() = method.trim().uppercase()

    fun methodNote(): FieldNote? = if (wantedMethod.isEmpty()) FieldNote("Pick one or type it", Tone.Bad, isMistake = true) else methodNote(wantedMethod)

    fun urlNote(): FieldNote? {
        val text = url.trim()
        return when {
            !Start.containsMatchIn(text) -> FieldNote("Start with https:// and the name of the server", Tone.Bad, isMistake = true)
            text.any { it.isWhitespace() } -> FieldNote("An address has no spaces", Tone.Bad, isMistake = true)
            else -> null
        }
    }

    /** The first thing that is wrong. */
    fun problem(): String? = (listOf(methodNote(), urlNote(), request.headersNote()) + if (hasAnswer) listOf(statusNote(status), response.headersNote()) else emptyList())
        .firstOrNull { it?.isMistake == true }
        ?.text

    /** Null when something is wrong. */
    fun toSaved(): SavedCall? {
        if (problem() != null) return null
        val call = base.copy(
            id = saved?.id ?: 0,
            method = wantedMethod,
            url = url.trim(),
            requestHeaders = request.headerValues().orEmpty(),
            requestBody = request.toBody() ?: NetworkBody(null, 0, null),
            isMocked = false,
            playedFrom = null,
        )
        val answered = if (hasAnswer) call.answered() else call
        return when {
            saved == null -> SavedCall(answered, group.trim(), isHandmade = true)
            answered == saved.call -> saved.copy(group = group.trim())
            else -> saved.copy(call = answered, group = group.trim(), original = if (saved.isHandmade) null else saved.original ?: saved.call)
        }
    }

    private fun NetworkCall.answered(): NetworkCall {
        val body = response.toBody() ?: if (status == null) NetworkBody(null, 0, null) else null
        val answer = copy(status = this@CallForm.status.trim().toInt(), responseHeaders = response.headerValues().orEmpty(), responseBody = body)
        // An answer that someone wrote has arrived in full.
        return if (answer == this) this else answer.copy(outcome = Outcome.Done)
    }

    /** Fills in what the server answered this time. Nothing is saved yet. */
    fun take(call: NetworkCall) {
        base = call
        method = call.method
        url = call.url
        status = (call.status ?: 200).toString()
        hasAnswer = call.status != null
        request = MessageForm(call.requestHeaders, call.requestBody)
        response = MessageForm(call.responseHeaders, call.responseBody)
    }

    /** The newest recorded call of the same kind, when it is newer than this one. Another status counts too. */
    fun newer(calls: List<NetworkCall>): NetworkCall? = if (isNew) {
        null
    } else {
        calls.firstOrNull {
            !it.isMocked && it.outcome != Outcome.InProgress && it.startedAt > base.startedAt && it.method == wantedMethod &&
                endpointOf(it.address.path) == endpointOf(Address(url).path)
        }
    }

    /** Whether leaving would lose something. */
    fun isChanged(): Boolean = values() != before

    private fun values() = listOf(method, url, group, status, hasAnswer, request.headers, request.body.text, response.headers, response.body.text)

    private companion object {
        val Start = Regex("""^https?://[^/?#\s]""", RegexOption.IGNORE_CASE)
    }
}

/** For an endpoint that doesn't exist yet, or that nobody can reach. On the server that the other calls go to. */
internal fun newCallForm(collection: CallCollection, recorded: List<NetworkCall>): CallForm {
    val origin = (collection.calls.map { it.call } + recorded).firstOrNull()?.address?.origin ?: "https://"
    val json = listOf("Content-Type" to "application/json")
    val body = "{\n  \"items\": []\n}"
    val start = NetworkCall(
        id = 0,
        method = "GET",
        url = if (origin == "https://") origin else "$origin/",
        startedAt = Clock.System.now(),
        requestHeaders = emptyList(),
        requestBody = NetworkBody(null, 0, null),
        status = 200,
        responseHeaders = json,
        responseBody = NetworkBody(body, body.length.toLong(), null),
        outcome = Outcome.Done,
    )
    return CallForm(collection.id, null, start)
}
