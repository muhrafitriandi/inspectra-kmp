package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Redaction
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal enum class DifferenceKind(
    val title: String,
    val sign: String,
) {
    Added("Added", "+"),
    Removed("Removed", "−"),
    Changed("Changed", "~"),
}

/**
 * One thing that isn't the same in two calls.
 *
 * @property steps to it, for people: "items", "id 102", "price". Empty for a whole body.
 * @property pattern the same for every item of a list, such as `items[].price`.
 * @property paths where it stands in the first and the second call, such as `items[2].price`.
 * @property before null when it wasn't there, which isn't the same as [JsonNull].
 * @property isOrder the same items in another order.
 */
internal data class Difference(
    val part: CallPart,
    val steps: List<String>,
    val pattern: String,
    val paths: Pair<String, String>,
    val before: JsonElement?,
    val after: JsonElement?,
    val isOrder: Boolean = false,
) {
    val kind: DifferenceKind
        get() = when {
            before == null -> DifferenceKind.Added
            after == null -> DifferenceKind.Removed
            else -> DifferenceKind.Changed
        }

    val name: String get() = if (steps.isEmpty()) "The whole ${part.title.lowercase()}" else steps.joinToString(" › ")

    /** The name of the field that holds the value, also when that is an item of a list. Empty for a whole body. */
    val field: String get() = pattern.replace("[]", "").substringAfterLast('.')
}

/** Finds the [differences] of one part, and the names of what is [hidden] in both, so that nobody can tell. */
internal class Differ(private val part: CallPart) {
    val differences = mutableListOf<Difference>()
    val hidden = mutableListOf<String>()

    fun compare(before: JsonElement?, after: JsonElement?) {
        if (before != null || after != null) compare(before, after, Place())
    }

    /** Header names are the same whatever their case. */
    fun compareHeaders(before: List<Pair<String, String>>, after: List<Pair<String, String>>) {
        fun values(headers: List<Pair<String, String>>) = headers.byName().groupBy({ it.first.lowercase() }, { JsonPrimitive(it.second) }).mapValues { (_, values) ->
            values.singleOrNull() ?: JsonArray(values)
        }
        val names = (after + before).associate { (name, _) -> name.lowercase() to name }
        val (old, new) = values(before) to values(after)
        names.keys.sorted().forEach { compare(old[it], new[it], Place(listOf(names.getValue(it)), it, it to it)) }
    }

    private class Place(
        val steps: List<String> = emptyList(),
        val pattern: String = "",
        val paths: Pair<String, String> = "" to "",
    ) {
        fun field(name: String): Place {
            fun String.dot() = if (isEmpty()) name else "$this.$name"
            return Place(steps + name, pattern.dot(), paths.first.dot() to paths.second.dot())
        }

        /** @param before its place in the first list. Null when it isn't there. */
        fun item(
            title: String,
            before: Int?,
            after: Int?,
        ) = Place(steps + title, "$pattern[]", "${paths.first}[${before ?: after}]" to "${paths.second}[${after ?: before}]")
    }

    private fun compare(
        before: JsonElement?,
        after: JsonElement?,
        place: Place,
    ) {
        when {
            before is JsonObject && after is JsonObject -> (before.keys + after.keys).forEach { compare(before[it], after[it], place.field(it)) }
            before is JsonArray && after is JsonArray -> compareLists(before, after, place)
            before != after -> add(before, after, place)
            before is JsonPrimitive && before.content == Redaction.MASK -> hidden += place.steps.joinToString(" › ")
        }
    }

    private fun add(
        before: JsonElement?,
        after: JsonElement?,
        place: Place,
        isOrder: Boolean = false,
    ) {
        differences += Difference(part, place.steps, place.pattern, place.paths, before, after, isOrder)
    }

    /** By a key inside the items: otherwise one new item at the top would make all the others look different. */
    private fun compareLists(
        before: JsonArray,
        after: JsonArray,
        place: Place,
    ) {
        val key = keyOf(before, after)
        when {
            key != null -> {
                val old = before.withIndex().associateBy { it.value.keyText(key) }
                val new = after.withIndex().associateBy { it.value.keyText(key) }
                (old.keys + new.keys).forEach { id ->
                    val (first, second) = old[id] to new[id]
                    compare(first?.value, second?.value, place.item("$key $id", first?.index, second?.index))
                }
                val (first, second) = old.keys.filter { it in new } to new.keys.filter { it in old }
                if (first != second) add(first.asJson(), second.asJson(), place, isOrder = true)
            }

            (before + after).all { it is JsonPrimitive } -> if (before != after) add(before, after, place)

            else -> repeat(maxOf(before.size, after.size)) { compare(before.getOrNull(it), after.getOrNull(it), place.item("${it + 1}.", it, it)) }
        }
    }

    private fun List<String>.asJson() = JsonArray(map(::JsonPrimitive))

    /** A field that every item has, and that is different in each. */
    private fun keyOf(before: JsonArray, after: JsonArray): String? {
        val first = (before.firstOrNull() ?: after.firstOrNull()) as? JsonObject ?: return null
        val names = listOf("id") + first.keys.filter { it.endsWith("_id") || it.endsWith("Id") } + listOf("key", "slug", "code", "field", "name")

        fun isUnique(list: JsonArray, name: String): Boolean {
            val values = list.map { ((it as? JsonObject)?.get(name) as? JsonPrimitive)?.takeIf { value -> value !is JsonNull }?.content ?: return false }
            return values.toSet().size == values.size
        }
        return names.firstOrNull { isUnique(before, it) && isUnique(after, it) }
    }

    private fun JsonElement.keyText(key: String) = ((this as JsonObject).getValue(key) as JsonPrimitive).content
}

/** A body as JSON, which a form becomes too. Any other text is one value. Null without a body. */
internal fun NetworkBody.asJson(): JsonElement? {
    val text = text ?: return note?.let(::JsonPrimitive)
    return jsonOrNull(text) ?: if (FormText.matches(text)) pairsAsJson(queryParameters(text)) else JsonPrimitive(text)
}

/** `a=1&b=2`. */
internal val FormText = Regex("""[^=&\s]+=[^&\s]*(&[^=&\s]+=[^&\s]*)*""")

/** @property kind null for a line that is the same in both. Never [DifferenceKind.Changed]: that is one line less and one more. */
internal data class DiffLine(
    val kind: DifferenceKind?,
    val text: String,
)

/** What an old and a new text have in common, line by line, as Git shows it. Null when they are too long for that. */
internal fun diffLines(before: List<String>, after: List<String>): List<DiffLine>? {
    val start = before.zip(after).takeWhile { (a, b) -> a == b }.size
    val most = minOf(before.size, after.size) - start
    val end = (0 until most).takeWhile { before[before.lastIndex - it] == after[after.lastIndex - it] }.size
    val old = before.subList(start, before.size - end)
    val new = after.subList(start, after.size - end)
    if (old.size > MAX_LINES || new.size > MAX_LINES) return null

    // How many lines the rests have in common, from each place on.
    val common = Array(old.size + 1) { ShortArray(new.size + 1) }
    for (i in old.indices.reversed()) {
        for (j in new.indices.reversed()) common[i][j] = if (old[i] == new[j]) (common[i + 1][j + 1] + 1).toShort() else maxOf(common[i + 1][j], common[i][j + 1])
    }
    return buildList {
        before.take(start).forEach { add(DiffLine(null, it)) }
        var (i, j) = 0 to 0
        while (i < old.size || j < new.size) {
            when {
                i < old.size && j < new.size && old[i] == new[j] -> {
                    add(DiffLine(null, old[i++]))
                    j++
                }

                j == new.size || (i < old.size && common[i + 1][j] >= common[i][j + 1]) -> add(DiffLine(DifferenceKind.Removed, old[i++]))

                else -> add(DiffLine(DifferenceKind.Added, new[j++]))
            }
        }
        before.takeLast(end).forEach { add(DiffLine(null, it)) }
    }
}

private const val MAX_LINES = 2_000
