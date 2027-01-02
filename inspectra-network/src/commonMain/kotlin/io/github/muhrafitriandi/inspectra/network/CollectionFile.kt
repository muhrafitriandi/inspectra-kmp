package io.github.muhrafitriandi.inspectra.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * The `.inspectra.json` file: plain JSON that Git compares line by line, described in docs/COLLECTION-FORMAT.md.
 *
 * Written by hand and not from a class: kotlinx.serialization would turn a price of 1.50 into 1.5, and round a long number.
 */
internal object CollectionFile {
    const val FORMAT = "inspectra-collection"

    /** Rises only when an older Inspectra would misunderstand the file. */
    const val VERSION = 1
    const val EXTENSION = "inspectra.json"

    fun write(name: String, calls: List<NetworkCall>): String {
        val hosts = hostsOf(calls)
        val file = buildJsonObject {
            put("format", FORMAT)
            put("version", VERSION)
            put("readableSince", VERSION)
            put("name", name)
            putJsonObject("hosts") { hosts.forEach { (origin, word) -> put(word, origin) } }
            put("calls", JsonArray(calls.map { it.toJson(hosts.getValue(it.address.origin)) }))
        }
        return jsonLines(file).joinToString("\n") { it.text } + "\n"
    }

    /** A short name for each server: "api" for api.example.com, unless it is taken. An IP address has no such name. */
    fun hostsOf(calls: List<NetworkCall>): Map<String, String> {
        val hosts = linkedMapOf<String, String>()
        calls.map { it.address.origin }.distinct().forEach { origin ->
            val first = origin.substringAfter("://").substringBefore('.').substringBefore(':')
            val word = first.takeIf { it.firstOrNull()?.isLetter() == true } ?: "host"
            hosts[origin] = generateSequence(1) { it + 1 }.map { if (it == 1) word else "$word$it" }.first { it !in hosts.values }
        }
        return hosts
    }

    private fun NetworkCall.toJson(host: String) = buildJsonObject {
        put("method", method)
        put("host", host)
        put("path", address.path)
        if (address.query.isNotEmpty()) put("query", address.query)
        put("at", startedAt.toString())
        putJsonObject("request") { putMessage(requestHeaders, requestBody) }
        putJsonObject("response") {
            status?.let { put("status", it) }
            (outcome as? Outcome.Failed)?.let { put("failure", it.reason) }
            duration?.let { put("ms", it.inWholeMilliseconds) }
            putMessage(responseHeaders, responseBody)
        }
    }

    /** `body` is JSON, `bodyText` any other text, and `bodyNote` says why there is none. */
    private fun JsonObjectBuilder.putMessage(headers: List<Pair<String, String>>, body: NetworkBody?) {
        if (headers.isNotEmpty()) put("headers", JsonArray(headers.byName().map { (name, value) -> JsonPrimitive("$name: $value") }))
        val text = body?.text
        if (!text.isNullOrBlank()) if (jsonMistake(text) == null) put("body", Json.parseToJsonElement(text)) else put("bodyText", text)
        body?.note?.let { put("bodyNote", it) }
    }
}
