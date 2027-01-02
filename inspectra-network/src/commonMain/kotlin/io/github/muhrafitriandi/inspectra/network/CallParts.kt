package io.github.muhrafitriandi.inspectra.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What a call consists of. Showing, copying, sharing and comparing all go by these. */
internal enum class CallPart(val title: String) {
    General("General"),
    Query("Query parameters"),
    RequestHeaders("Request headers"),
    RequestBody("Request body"),
    ResponseHeaders("Response headers"),
    ResponseBody("Response body"),
}

/** Empty for [CallPart.General] and the bodies. */
internal fun NetworkCall.pairsOf(part: CallPart): List<Pair<String, String>> = when (part) {
    CallPart.Query -> queryParameters(address.query)
    CallPart.RequestHeaders -> requestHeaders.byName()
    CallPart.ResponseHeaders -> responseHeaders.byName()
    CallPart.General, CallPart.RequestBody, CallPart.ResponseBody -> emptyList()
}

internal fun NetworkCall.bodyOf(part: CallPart): NetworkBody? = when (part) {
    CallPart.RequestBody -> requestBody
    CallPart.ResponseBody -> responseBody
    else -> null
}

/**
 * The facts about the call as a whole.
 *
 * @param time how the moment reads: in a file for others it needs its zone.
 */
internal fun NetworkCall.general(time: String = "d MMM yyyy, HH:mm:ss.SSS"): List<Pair<String, String>> = listOfNotNull(
    "URL" to url,
    if (hasTime) "Started" to localTime(startedAt, time) else null,
    (duration?.let(::durationText) ?: if (outcome == Outcome.InProgress) "Still running" else null)?.let { "Took" to it },
    "Sent" to requestBody.sizeText(),
    responseBody?.let { "Received" to it.sizeText() },
    if (isMocked) "Answered by" to "${if (playedFrom == null) "A mock" else "The collection $playedFrom"}, not the server" else null,
)

/** Not when it comes from a file that doesn't say when the call was made. */
internal val NetworkCall.hasTime: Boolean get() = startedAt.epochSeconds > 0

private fun NetworkBody.sizeText() = when (val size = size) {
    null -> "Size unknown"
    0L -> "No body"
    else -> sizeText(size)
}

/** As text to paste somewhere else. Null when there is nothing. */
internal fun NetworkCall.textOf(part: CallPart, asJson: Boolean = false): String? = when (part) {
    CallPart.General -> {
        val status = listOfNotNull(code, codeName).joinToString(" ")
        (listOf("$method $url", "Status: $status") + general("yyyy-MM-dd HH:mm:ss.SSS XXX").drop(1).toLines()).joinToString("\n")
    }

    CallPart.RequestBody, CallPart.ResponseBody -> bodyOf(part)?.text?.let { prettyJson(it) ?: it }

    else -> {
        val pairs = pairsOf(part)
        val lines = if (asJson) jsonLines(pairsAsJson(pairs)).map { it.text } else pairs.toLines()
        if (pairs.isEmpty()) null else lines.joinToString("\n")
    }
}

private fun List<Pair<String, String>>.toLines() = map { (name, value) -> "$name: $value" }

/** A name that comes several times, such as `Set-Cookie`, holds a list. */
internal fun pairsAsJson(pairs: List<Pair<String, String>>): JsonObject = JsonObject(
    pairs.groupBy({ it.first }, { JsonPrimitive(it.second) }).mapValues { (_, values) -> values.singleOrNull() ?: JsonArray(values) },
)
