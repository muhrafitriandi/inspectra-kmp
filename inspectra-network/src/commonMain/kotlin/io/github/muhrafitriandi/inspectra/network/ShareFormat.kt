package io.github.muhrafitriandi.inspectra.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * How calls leave the phone.
 *
 * @property isMessage also makes sense as a message, without a file.
 */
internal enum class ShareFormat(
    val title: String,
    val purpose: String,
    val note: String,
    val extension: String,
    val isMessage: Boolean = false,
) {
    Markdown("Markdown", "To read", "For GitHub, Jira or a chat", "md", isMessage = true),
    Text("Plain text", "To read", "Readable anywhere", "txt", isMessage = true),
    Curl("cURL", "To run again", "For a terminal. Fill in the hidden values first", "sh", isMessage = true),
    Collection("Collection", "To open in a tool", "For Inspectra", CollectionFile.EXTENSION),
    Har("HAR", "To open in a tool", "Opens in Proxyman, Charles and the developer tools of browsers", "har"),
    ;

    /** Whether someone can choose which parts go in. */
    val hasParts: Boolean get() = this == Markdown || this == Text

    fun textOf(
        calls: List<NetworkCall>,
        name: String,
        parts: Set<CallPart> = CallPart.entries.toSet(),
    ): String = when (this) {
        Markdown -> calls.joinToString("\n\n") { it.toMarkdown(parts) }
        Text -> calls.joinToString("\n\n${"=".repeat(40)}\n\n") { it.toPlainText(parts) }
        Curl -> calls.joinToString("\n\n") { it.toCurl() }
        Collection -> CollectionFile.write(name, calls)
        Har -> har(calls)
    }
}

private fun NetworkCall.parts(parts: Set<CallPart>) = CallPart.entries.filter { it in parts }.mapNotNull { part -> textOf(part)?.let { part to it } }

private fun NetworkCall.toPlainText(parts: Set<CallPart>) = parts(parts).joinToString("\n\n") { (part, text) ->
    // The facts say by themselves what they are.
    if (part == CallPart.General) text else "${part.title}\n${"-".repeat(part.title.length)}\n$text"
}

private fun NetworkCall.toMarkdown(parts: Set<CallPart>) = parts(parts).joinToString("\n\n", prefix = "### $method ${address.path}: $code\n\n") { (part, text) ->
    if (part == CallPart.General) {
        text.lines().joinToString("\n") { "- $it" }
    } else {
        // Longer than any fence inside the text, or the text could end its own block.
        val inside = Regex("`{3,}").findAll(text).maxOfOrNull { it.value.length } ?: 2
        val fence = "`".repeat(inside + 1)
        "**${part.title}**\n\n$fence${if (bodyOf(part) != null && jsonOrNull(text) != null) "json" else ""}\n$text\n$fence"
    }
}

/** HAR 1.2, as browsers write it. What nobody recorded is -1 or empty, as the format asks. */
private fun har(calls: List<NetworkCall>): String {
    val log = buildJsonObject {
        putJsonObject("log") {
            put("version", "1.2")
            putJsonObject("creator") {
                put("name", "Inspectra")
                put("version", "")
            }
            // Oldest first, as the format asks.
            put("entries", JsonArray(calls.sortedBy { it.startedAt }.map { it.toHar() }))
        }
    }
    return jsonLines(log).joinToString("\n") { it.text }
}

private fun NetworkCall.toHar(): JsonObject = buildJsonObject {
    val time = duration?.inWholeMilliseconds ?: 0
    put("startedDateTime", startedAt.toString())
    put("time", time)
    putJsonObject("request") {
        put("method", method)
        put("url", url)
        putMessage(requestHeaders, requestBody.size)
        put("queryString", pairs(queryParameters(address.query)))
        requestBody.text?.let { text ->
            putJsonObject("postData") {
                put("mimeType", requestHeaders.contentType())
                put("text", text)
            }
        }
    }
    putJsonObject("response") {
        put("status", status ?: 0)
        put("statusText", status?.let(StatusNames::get).orEmpty())
        putMessage(responseHeaders, responseBody?.size)
        put("redirectURL", responseHeaders.firstOrNull { it.first.equals("Location", ignoreCase = true) }?.second.orEmpty())
        putJsonObject("content") {
            put("size", responseBody?.size ?: 0)
            put("mimeType", responseHeaders.contentType())
            responseBody?.text?.let { put("text", it) }
            responseBody?.note?.let { put("comment", it) }
        }
    }
    putJsonObject("cache") {}
    putJsonObject("timings") {
        put("send", 0)
        put("wait", time)
        put("receive", 0)
    }
    (outcome as? Outcome.Failed)?.let { put("comment", it.reason) }
}

private fun JsonObjectBuilder.putMessage(headers: List<Pair<String, String>>, bodySize: Long?) {
    put("httpVersion", "")
    put("cookies", JsonArray(emptyList()))
    put("headers", pairs(headers))
    put("headersSize", -1)
    put("bodySize", bodySize ?: -1)
}

private fun pairs(pairs: List<Pair<String, String>>) = JsonArray(
    pairs.map { (name, value) ->
        buildJsonObject {
            put("name", name)
            put("value", value)
        }
    },
)

private fun List<Pair<String, String>>.contentType() = firstOrNull { it.first.equals("Content-Type", ignoreCase = true) }?.second.orEmpty()
