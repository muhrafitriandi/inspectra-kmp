package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.ToolStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds

/**
 * Two calls, and what is different in the second one.
 *
 * @param leftOut what someone never wants to see, from [LeftOut].
 */
internal class Comparison(
    val before: NetworkCall,
    val after: NetworkCall,
    private val leftOut: Set<String> = emptySet(),
) {
    /** The names of values that are masked in both calls. They may have changed, and nobody can tell. */
    val hidden: List<String>

    /** What says something about the calls. */
    val differences: List<Difference>

    /** What changes with every call, such as a date, and what someone left out. */
    val everyTime: List<Difference>

    /** Fields of the request that changed, and that the error is about. It is a hint: the error only has their exact name. */
    val namedInError: Set<Difference>

    init {
        val differs = CallPart.entries.associateWith { part -> Differ(part).apply { compare(part) } }
        val all = differs.values.flatMap { it.differences }
        hidden = differs.values.flatMap { it.hidden }.distinct()
        everyTime = all.filter { it.isEveryTime() || keyOf(it) in leftOut }
        differences = all - everyTime.toSet()
        namedInError = findNamed()
    }

    private fun Differ.compare(part: CallPart) = when (part) {
        CallPart.General -> compare(before.asJson(), after.asJson())
        CallPart.Query -> compare(pairsAsJson(before.pairsOf(part)), pairsAsJson(after.pairsOf(part)))
        CallPart.RequestHeaders -> compareHeaders(before.requestHeaders, after.requestHeaders)
        CallPart.ResponseHeaders -> compareHeaders(before.responseHeaders, after.responseHeaders)
        CallPart.RequestBody, CallPart.ResponseBody -> compare(before.bodyOf(part)?.asJson(), after.bodyOf(part)?.asJson())
    }

    /** The address in its parts. Status, time and size have a place of their own. */
    private fun NetworkCall.asJson() = buildJsonObject {
        put("Method", method)
        put("Server", address.origin)
        put("Path", address.path)
    }

    /** The same for each call to the endpoint. */
    fun keyOf(difference: Difference): String = "${after.method} ${endpointOf(after.address.path)} ${difference.part.name} ${difference.pattern}"

    fun isLeftOut(difference: Difference): Boolean = keyOf(difference) in leftOut

    private fun findNamed(): Set<Difference> {
        val failed = listOf(before, after).firstOrNull { (it.status ?: 0) >= 400 } ?: return emptySet()
        val isBefore = failed === before
        val texts = buildSet {
            fun add(element: JsonElement, isErrors: Boolean) {
                // `{"errors": {"voucher": ["has expired"]}}`
                if (isErrors && element is JsonObject) addAll(element.keys.map { it.asPath() })
                if (element is JsonPrimitive && element.isString) add(element.content.asPath())
                element.children().forEach { (name, child) -> add(child, name.equals("errors", ignoreCase = true)) }
            }
            failed.responseBody?.asJson()?.let { add(it, isErrors = false) }
        }
        return differences.filter { difference ->
            val path = (if (isBefore) difference.paths.first else difference.paths.second).asPath()
            val wasSent = (if (isBefore) difference.before else difference.after) != null
            wasSent && difference.part == CallPart.RequestBody && path.isNotEmpty() && texts.any { it == path || it.startsWith("$path.") }
        }.toSet()
    }

    /** `items[0].id`, `items.0.id` and `/items/0/id` are one path. */
    private fun String.asPath() = replace('[', '.').replace("]", "").replace('/', '.').trim('.')

    /** What happened, in a few words, and what that means. */
    val verdict: Pair<String, String>
        get() {
            val sent = differences.count { it.part in Sent }
            val count = differences.size
            val title = when {
                before.code != after.code -> "${before.code} became ${after.code}"
                count == 0 -> "No difference that matters"
                else -> "${counted(count, "difference")}, same status"
            }
            val named = namedInError.map { it.name }
            val meaning = when {
                before.code == after.code && count == 0 -> if (everyTime.isEmpty()) "Everything is the same." else "Only values that change with every call."

                before.code != after.code && sent == 0 -> "The app sent the same. So the reason is on the server, or in a hidden value."

                before.code != after.code && named.isEmpty() -> "The app sent ${counted(sent, "thing")} differently. Start there."

                before.code != after.code -> "The app sent ${counted(
                    sent,
                    "thing",
                )} differently. The error names ${named.inWords()}, and ${if (named.size == 1) {
                    "that"
                } else if (named.size == 2) {
                    "both"
                } else {
                    "these"
                }} changed."

                sent == 0 -> "The app sent the same, and got another answer."

                sent == count -> "The app sent something else, and got the same answer."

                else -> "$sent in what the app sent, ${count - sent} in the answer."
            }
            return title to meaning
        }

    val took: String get() = change(before.duration?.inWholeMilliseconds, after.duration?.inWholeMilliseconds, "slower", "faster") { durationText(it.milliseconds) }

    val received: String get() = change(before.responseBody?.size, after.responseBody?.size, "more", "less", ::sizeText)

    private fun change(
        before: Long?,
        after: Long?,
        more: String,
        less: String,
        text: (Long) -> String,
    ): String = when {
        before == null || after == null -> "${before?.let(text) ?: "unknown"} → ${after?.let(text) ?: "unknown"}"
        before == after -> "${text(before)}, the same"
        else -> "${text(before)} → ${text(after)}, ${text(abs(after - before))} ${if (after > before) more else less}"
    }

    /** The parts without a difference that matters. */
    val quietParts: List<CallPart> get() = CallPart.entries - differences.map { it.part }.toSet()

    /** One part of both calls as text. Without the headers that are left out. Null when there is nothing in either. */
    fun linesOf(part: CallPart): List<DiffLine>? {
        val out = everyTime.filter { it.part == part }.map { it.pattern }.toSet()

        fun lines(call: NetworkCall): List<String> {
            val json = when (part) {
                CallPart.General -> call.asJson()
                CallPart.RequestBody, CallPart.ResponseBody -> call.bodyOf(part)?.asJson() ?: return emptyList()
                else -> pairsAsJson(call.pairsOf(part).filter { (name, _) -> name.lowercase() !in out })
            }
            return jsonLines(json).map { it.text }
        }
        return diffLines(lines(before), lines(after))
    }

    private companion object {
        val Sent = setOf(CallPart.General, CallPart.Query, CallPart.RequestHeaders, CallPart.RequestBody)
    }
}

/** "a, b and c". */
internal fun List<String>.inWords(): String = if (size < 2) firstOrNull().orEmpty() else "${dropLast(1).joinToString()} and ${last()}"

private fun Difference.isEveryTime() = when (part) {
    CallPart.RequestHeaders, CallPart.ResponseHeaders -> EveryTimeHeaders.matches(pattern)
    CallPart.RequestBody, CallPart.ResponseBody -> EveryTimeFields.matches(pattern.substringAfterLast('.').filter { it != '_' }.lowercase())
    CallPart.General, CallPart.Query -> false
}

private val EveryTimeHeaders = Regex(
    "date|age|content-length|set-cookie|cookie|traceparent|tracestate|idempotency-key|b3|baggage|sentry-trace|cf-ray|server-timing|x-amz-id-2|x-runtime|" +
        "x-envoy-upstream-service-time|x-ratelimit-remaining|x-ratelimit-reset|.*(request|correlation|trace|span)-?id",
)
private val EveryTimeFields = Regex("traceid|requestid|correlationid|timestamp|servertime|nonce")

/** A value in one line. */
internal fun JsonElement?.inShort(limit: Int = 160): String {
    if (this == null) return "nothing"
    val text = StringBuilder()

    fun write(element: JsonElement) {
        // The rest is cut off anyway.
        if (text.length > limit) return
        when (element) {
            is JsonPrimitive -> text.append(element)

            is JsonArray -> {
                element.forEachIndexed { index, item ->
                    text.append(if (index == 0) "[" else ", ")
                    write(item)
                }
                text.append(if (element.isEmpty()) "[]" else "]")
            }

            is JsonObject -> {
                element.entries.forEachIndexed { index, (name, value) ->
                    text.append(if (index == 0) "{ " else ", ").append(JsonPrimitive(name)).append(": ")
                    write(value)
                }
                text.append(if (element.isEmpty()) "{}" else " }")
            }
        }
    }
    write(this)
    return if (text.length > limit) "${text.take(limit - 1)}…" else "$text"
}

/** What the signs alone don't say: another type, or by how much a number changed. */
internal val Difference.note: String?
    get() {
        val (old, new) = (before ?: return null) to (after ?: return null)
        val number = (old as? JsonPrimitive)?.content?.toDoubleOrNull()
        val other = (new as? JsonPrimitive)?.content?.toDoubleOrNull()
        return when {
            isOrder -> "The same items in another order"

            old.type != new.type && FieldType.Null !in setOf(old.type, new.type) -> "Was ${old.type.title.lowercase()}, now ${new.type.title.lowercase()}"

            old.type == FieldType.Number && number != null && other != null -> "${if (other > number) "+" else "−"}${abs(other - number).inTwoDecimals()}".takeIf {
                other != number
            }

            else -> null
        }
    }

private fun Double.inTwoDecimals(): String {
    // Beyond that, a Long can't hold it, and no one reads it.
    if (this >= 1e15) return "a lot"
    val cents = (this * 100).roundToLong()
    val rest = cents % 100
    return "${cents / 100}" + if (rest == 0L) "" else ".${"$rest".padStart(2, '0')}".trimEnd('0')
}

/** To paste into a chat or an issue. Masked again, and without personal data: nobody checks a list of changes value by value. */
internal fun comparisonText(
    before: NetworkCall,
    after: NetworkCall,
    leftOut: Set<String>,
    masking: Masking,
): String {
    val comparison = Comparison(masking.again(before), masking.again(after), leftOut)
    val data = PersonalData()

    fun value(difference: Difference, element: JsonElement?): String {
        val clean = element?.let { (data.hide(JsonObject(mapOf(difference.field to it)), PersonalKind.entries.toSet()) as JsonObject).getValue(difference.field) }
        // A backtick would end the code that it stands in.
        return "`${clean.inShort(200).replace('`', '\'')}`"
    }

    fun line(difference: Difference): String {
        val what = when {
            difference.isOrder -> "the same items in another order"
            difference.kind == DifferenceKind.Added -> value(difference, difference.after)
            difference.kind == DifferenceKind.Removed -> value(difference, difference.before)
            else -> "${value(difference, difference.before)} → ${value(difference, difference.after)}"
        }
        return "- ${difference.kind.title} **${difference.name}**: $what${if (difference in comparison.namedInError) " (named in the error)" else ""}"
    }
    val (title, meaning) = comparison.verdict

    fun row(name: String, text: (NetworkCall) -> String) = "| $name | ${text(comparison.before)} | ${text(comparison.after)} |"
    val table = listOf(
        "| | Before | After |",
        "| --- | --- | --- |",
        row("When") { if (it.hasTime) localTime(it.startedAt, "d MMM yyyy, HH:mm:ss") else "-" },
        row("Status") { listOfNotNull(it.code, it.codeName).joinToString(" ") },
        row("Took") { it.duration?.let(::durationText) ?: "-" },
    )
    val parts = comparison.differences.groupBy { it.part }.map { (part, all) ->
        val more = if (all.size > MAX_SHARED) "\n- And ${all.size - MAX_SHARED} more" else ""
        "### ${part.compareTitle}\n\n${all.take(MAX_SHARED).joinToString("\n") { line(it) }}$more"
    }
    val notes = listOfNotNull(
        comparison.everyTime.map { it.name }.distinct().takeIf { it.isNotEmpty() }?.let { "Left out, because it changes with every call: ${it.take(20).joinToString()}." },
        comparison.hidden.takeIf { it.isNotEmpty() }?.let { "Hidden in both, so it may have changed: ${it.take(20).joinToString()}." },
    )
    return (listOf("## ${after.method} ${after.address.path}: $title", meaning, table.joinToString("\n")) + parts + notes).joinToString("\n\n")
}

private const val MAX_SHARED = 100

internal val CallPart.compareTitle: String get() = if (this == CallPart.General) "Address" else title

/** What someone doesn't want to see in comparisons, because it always differs. Kept on the device: names only, no values. */
internal class LeftOut(private val worker: CoroutineScope) {
    private val saved = MutableStateFlow(emptySet<String>())
    val names: StateFlow<Set<String>> get() = saved

    private var storage: ToolStorage? = null

    fun start(storage: ToolStorage) {
        this.storage = storage
        worker.launch {
            val json = storage.read(FILE)?.let(::jsonOrNull) as? JsonArray ?: return@launch
            saved.update { it + json.mapNotNull { name -> (name as? JsonPrimitive)?.content } }
        }
    }

    fun toggle(name: String) {
        saved.update { if (name in it) it - name else it + name }
        worker.launch { storage?.write(FILE, JsonArray(saved.value.map(::JsonPrimitive)).toString()) }
    }

    private companion object {
        const val FILE = "left-out"
    }
}

/** The calls that one could be compared with, each in one list only. */
internal class Partners(
    call: NetworkCall,
    recorded: List<NetworkCall>,
    collections: List<CallCollection>,
) {
    private val others = recorded.filter { it != call && it.outcome != Outcome.InProgress }
    private val alike = others.filter { it.isLike(call) }

    /** For a call that failed. */
    val worked: NetworkCall? = if (call.isProblem) alike.firstOrNull { !it.isProblem && it.outcome == Outcome.Done } else null

    val same: List<NetworkCall> = alike.filter { it != worked }

    /** With the name of their collection. */
    val saved: List<Pair<NetworkCall, String>> = collections.flatMap { collection ->
        collection.calls.map { it.call to collection.name }.filter { (other, _) -> other.isLike(call) && !other.isCopyOf(call) && others.none(other::isCopyOf) }
    }

    val rest: List<NetworkCall> = others.filterNot { it.isLike(call) }

    /** The one that most people want: for a failed call the newest that worked, otherwise the one before it. */
    val best: NetworkCall? = worked ?: same.firstOrNull { it.startedAt <= call.startedAt } ?: same.lastOrNull() ?: saved.firstOrNull()?.first
}

internal fun NetworkCall.isLike(other: NetworkCall) = method == other.method && endpointOf(address.path) == endpointOf(other.address.path)

/** A saved call that nobody changed, next to the recorded one. */
private fun NetworkCall.isCopyOf(other: NetworkCall) = copy(id = other.id, isMocked = other.isMocked, playedFrom = other.playedFrom) == other
