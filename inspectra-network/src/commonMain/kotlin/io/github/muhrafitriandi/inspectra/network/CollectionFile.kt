package io.github.muhrafitriandi.inspectra.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** @property message for the person who picked the file. */
internal class UnreadableFile(override val message: String) : Exception(message)

/** @property collection its id is 0. */
internal class FileContent(
    val collection: CallCollection,
    val mocks: List<Mock> = emptyList(),
)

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
    private const val STOPPED = "The app stopped it"

    fun write(name: String, calls: List<NetworkCall>): String = write(CallCollection(0, name, calls = calls.map { SavedCall(it) }))

    /** @param isStored for this phone only: also has what stood there before someone changed it, which must not be shared. */
    fun write(
        collection: CallCollection,
        mocks: List<Mock> = emptyList(),
        isStored: Boolean = false,
    ): String {
        val calls = collection.calls
        val hosts = hostsOf(calls.map { it.call } + if (isStored) calls.mapNotNull { it.original } else emptyList())
        val file = buildJsonObject {
            put("format", FORMAT)
            put("version", VERSION)
            put("readableSince", VERSION)
            put("name", collection.name)
            if (collection.note.isNotEmpty()) put("note", collection.note)
            if (collection.labels.isNotEmpty()) put("labels", JsonArray(collection.labels.map(::JsonPrimitive)))
            if (isStored && collection.isCollecting) put("isCollecting", true)
            if (isStored) collection.source?.let { put("source", it) }
            if (calls.isNotEmpty()) putJsonObject("hosts") { hosts.forEach { (origin, word) -> put(word, origin) } }
            put("calls", JsonArray(calls.map { it.toJson(hosts, isStored) }))
            if (mocks.isNotEmpty()) put("mocks", JsonArray(mocks.map { it.toJson() }))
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

    private fun SavedCall.toJson(hosts: Map<String, String>, isStored: Boolean) = buildJsonObject {
        if (group.isNotEmpty()) put("group", group)
        putCall(call, hosts)
        if (isHandmade) put("handmade", true)
        if (isStored && isPlayedAnyway) put("playedAnyway", true)
        if (isStored && original != null) putJsonObject("original") { putCall(original, hosts) }
    }

    private fun JsonObjectBuilder.putCall(call: NetworkCall, hosts: Map<String, String>) {
        put("method", call.method)
        put("host", hosts.getValue(call.address.origin))
        put("path", call.address.path)
        if (call.address.query.isNotEmpty()) put("query", call.address.query)
        put("at", call.startedAt.toString())
        putJsonObject("request") { putMessage(call.requestHeaders, call.requestBody) }
        putJsonObject("response") {
            call.status?.let { put("status", it) }
            when (val outcome = call.outcome) {
                is Outcome.Failed -> put("failure", outcome.reason)
                Outcome.Stopped -> put("failure", STOPPED)
                Outcome.Done, Outcome.InProgress -> Unit
            }
            call.duration?.let { put("ms", it.inWholeMilliseconds) }
            putMessage(call.responseHeaders, call.responseBody)
        }
    }

    private fun Mock.toJson() = buildJsonObject {
        put("on", isOn)
        method?.let { put("method", it) }
        put("url", url)
        if (bodyContains.isNotEmpty()) put("bodyContains", bodyContains)
        if (answer.delayMillis > 0) put("delayMs", answer.delayMillis)
        val failure = answer.failure
        if (failure != null) {
            put("failure", FailureNames.getValue(failure))
        } else {
            put("status", answer.status)
            // Also none: without the word, a mock gets the header of JSON.
            if (answer.headers.isEmpty()) put("headers", JsonArray(emptyList()))
            putMessage(answer.headers, NetworkBody(answer.body, null, null))
        }
    }

    /** `body` is JSON, `bodyText` any other text, and `bodyNote` says why there is none. */
    private fun JsonObjectBuilder.putMessage(headers: List<Pair<String, String>>, body: NetworkBody?) {
        if (headers.isNotEmpty()) put("headers", JsonArray(headers.byName().map { (name, value) -> JsonPrimitive("$name: $value") }))
        val text = body?.text
        if (!text.isNullOrBlank()) {
            val json = if (jsonMistake(text) == null) jsonOrNull(text) else null
            if (json != null) put("body", json) else put("bodyText", text)
        }
        body?.note?.let { put("bodyNote", it) }
    }

    /** @throws UnreadableFile with what is wrong. Nothing of such a file is taken. */
    fun read(text: String): FileContent {
        if (jsonMistake(text) != null) throw UnreadableFile("This is no JSON: ${jsonMistake(text)}.")
        val file = jsonOrNull(text) as? JsonObject
        if (file?.text("format") != FORMAT) throw UnreadableFile("This is no collection of Inspectra, and no HAR file either.")
        val since = (file["readableSince"] as? JsonPrimitive)?.intOrNull ?: VERSION
        if (since > VERSION) throw UnreadableFile("A newer Inspectra made this file. Update Inspectra in this app to open it.")
        val hosts = (file["hosts"] as? JsonObject).orEmpty().mapValues { (_, origin) -> (origin as? JsonPrimitive)?.contentOrNull.orEmpty() }
        val calls = file.list("calls").mapIndexed { index, call -> readSaved(index + 1L, call, hosts, "Call ${index + 1}") }
        val labels = file.list("labels").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        return FileContent(
            CallCollection(0, file.text("name") ?: "Imported", file.text("note").orEmpty(), labels, file.isTrue("isCollecting"), file.text("source"), calls),
            file.list("mocks").mapIndexed { index, mock -> readMock(index + 1L, mock, "Mock ${index + 1}") },
        )
    }

    private fun readSaved(
        id: Long,
        json: JsonElement,
        hosts: Map<String, String>,
        place: String,
    ): SavedCall {
        if (json !is JsonObject) throw UnreadableFile("$place isn't a call.")
        val original = (json["original"] as? JsonObject)?.let { readCall(id, it, hosts, place) }
        return SavedCall(readCall(id, json, hosts, place), json.text("group").orEmpty(), original, json.isTrue("handmade"), json.isTrue("playedAnyway"))
    }

    private fun readCall(
        id: Long,
        json: JsonObject,
        hosts: Map<String, String>,
        place: String,
    ): NetworkCall {
        val method = json.text("method") ?: throw UnreadableFile("$place has no method.")
        val path = json.text("path")?.takeIf { it.startsWith('/') } ?: throw UnreadableFile("$place has no path that starts with /.")
        val host = json.text("host") ?: throw UnreadableFile("$place has no host.")
        // A file written by a script can name the server itself.
        val origin = hosts[host]?.ifEmpty { null } ?: if ("://" in host) host else throw UnreadableFile("$place uses the host \"$host\", which isn't in the list of hosts.")
        val response = json["response"] as? JsonObject ?: JsonObject(emptyMap())
        val status = (response["status"] as? JsonPrimitive)?.intOrNull
        val failure = response.text("failure") ?: if (status == null) "No answer" else null
        return NetworkCall(
            id = id,
            method = method,
            url = origin.trimEnd('/') + path + json.text("query")?.let { "?$it" }.orEmpty(),
            startedAt = json.text("at")?.let(Instant::parseOrNull) ?: Instant.fromEpochSeconds(0),
            requestHeaders = (json["request"] as? JsonObject)?.headers(place).orEmpty(),
            requestBody = (json["request"] as? JsonObject)?.body() ?: NetworkBody(null, 0, null),
            status = status,
            responseHeaders = response.headers(place),
            responseBody = if (status == null) null else response.body(),
            outcome = if (failure == STOPPED) Outcome.Stopped else failure?.let(Outcome::Failed) ?: Outcome.Done,
            duration = (response["ms"] as? JsonPrimitive)?.longOrNull?.milliseconds,
        )
    }

    private fun readMock(
        id: Long,
        json: JsonElement,
        place: String,
    ): Mock {
        if (json !is JsonObject) throw UnreadableFile("$place isn't a mock.")
        val failure = json.text("failure")?.let { name ->
            FailureNames.entries.firstOrNull { it.value == name }?.key ?: throw UnreadableFile("$place has the unknown failure \"$name\".")
        }
        val status = (json["status"] as? JsonPrimitive)?.intOrNull ?: 200
        if (status !in 200..999) throw UnreadableFile("$place has the status $status. It has to be from 200 to 999.")
        val body = json["body"]?.let { body -> jsonLines(body).joinToString("\n") { it.text } } ?: json.text("bodyText").orEmpty()
        val headers = if ("headers" in json) json.headers(place) else MockAnswer().headers
        val delay = (json["delayMs"] as? JsonPrimitive)?.longOrNull ?: 0
        return Mock(
            id = id,
            isOn = json.isTrue("on"),
            method = json.text("method"),
            url = json.text("url") ?: throw UnreadableFile("$place has no url."),
            bodyContains = json.text("bodyContains").orEmpty(),
            answer = MockAnswer(failure, status, headers, body, delay.coerceIn(0, MAX_DELAY_MILLIS)),
        )
    }

    private fun JsonObject.headers(place: String) = list("headers").map { line ->
        val text = (line as? JsonPrimitive)?.contentOrNull.orEmpty()
        headerLine(text, anyValue = true) ?: throw UnreadableFile("$place has a header that isn't written as \"Name: value\": $text")
    }

    private fun JsonObject.body(): NetworkBody {
        val text = this["body"]?.toString() ?: text("bodyText")
        val note = text("bodyNote")
        return NetworkBody(text, if (text == null && note != null) null else text.orEmpty().encodeToByteArray().size.toLong(), note)
    }

    private val FailureNames = mapOf(MockFailure.NoConnection to "noConnection", MockFailure.Timeout to "timeout")
}

internal fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonObject.list(name: String): List<JsonElement> = (this[name] as? JsonArray).orEmpty()

private fun JsonObject.isTrue(name: String) = (this[name] as? JsonPrimitive)?.booleanOrNull == true
