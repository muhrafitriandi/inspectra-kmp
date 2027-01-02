package io.github.muhrafitriandi.inspectra.network

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.io.encoding.Base64
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * The calls of a HAR file, which another tool has made. They can hold real tokens, so everything goes through [masking] before
 * anyone sees it. Null when [text] is no HAR file.
 */
internal fun readHar(
    text: String,
    masking: Masking,
    bodyLimit: Int,
): List<NetworkCall>? {
    val log = (jsonOrNull(text) as? JsonObject)?.get("log") as? JsonObject ?: return null
    return log.list("entries").mapIndexedNotNull { index, entry -> (entry as? JsonObject)?.let { readEntry(index + 1L, it, masking, bodyLimit) } }
}

private fun readEntry(
    id: Long,
    entry: JsonObject,
    masking: Masking,
    bodyLimit: Int,
): NetworkCall? {
    val request = entry["request"] as? JsonObject ?: return null
    val response = entry["response"] as? JsonObject ?: JsonObject(emptyMap())
    val url = request.text("url")?.takeIf { it.startsWith("http", ignoreCase = true) } ?: return null
    // 0 stands for a call without an answer.
    val status = (response["status"] as? JsonPrimitive)?.intOrNull?.takeIf { it >= 100 }
    val content = response["content"] as? JsonObject
    val sent = (request["postData"] as? JsonObject)?.text("text")?.encodeToByteArray() ?: ByteArray(0)
    val received = content?.bytes() ?: ByteArray(0)
    val requestHeaders = masking.headers(request.headers())
    val responseHeaders = masking.headers(response.headers())
    return NetworkCall(
        id = id,
        method = request.text("method") ?: "GET",
        url = masking.url(url),
        startedAt = entry.text("startedDateTime")?.let(Instant::parseOrNull) ?: Instant.fromEpochSeconds(0),
        requestHeaders = requestHeaders,
        requestBody = masking.body(requestHeaders, sent, sent.size.toLong(), bodyLimit),
        status = status,
        responseHeaders = responseHeaders,
        // The header can name how it was compressed on the way. Here it isn't anymore.
        responseBody = if (status == null) null else masking.body(responseHeaders, received, received.size.toLong(), bodyLimit),
        outcome = if (status == null) Outcome.Failed("No answer") else Outcome.Done,
        duration = (entry["time"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it > 0 }?.milliseconds,
    )
}

/** HTTP/2 also lists the address as headers such as `:path`. */
private fun JsonObject.headers() = list("headers").mapNotNull { header ->
    (header as? JsonObject)?.text("name")?.takeIf { !it.startsWith(':') }?.let { it to header.text("value").orEmpty() }
}

private fun JsonObject.bytes(): ByteArray? {
    val text = text("text") ?: return null
    return if (text("encoding") == "base64") runCatching { Base64.decode(text) }.getOrNull() else text.encodeToByteArray()
}
