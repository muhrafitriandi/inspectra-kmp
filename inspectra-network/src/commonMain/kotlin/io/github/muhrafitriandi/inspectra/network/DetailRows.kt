package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Redaction
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One row of an open call. All of a call is one long list: only what is on the screen is drawn, however large a body is. */
internal sealed interface DetailRow {
    /** What a search in the call goes by. */
    val text: String

    /** The start of a part. Tapping it opens or closes the part. */
    data class Head(
        val part: CallPart,
        val note: String,
        val isOpen: Boolean,
        val canCopy: Boolean,
    ) : DetailRow {
        override val text get() = part.title
    }

    data class Pair(
        val name: String,
        val value: String,
    ) : DetailRow {
        override val text get() = "$name: $value"
    }

    data class Tree(
        val part: CallPart,
        val row: TreeRow,
    ) : DetailRow {
        override val text get() = "${row.name} ${row.value}"
    }

    /** @property number null for the rest of a long line. */
    data class Line(
        val number: Int?,
        val line: JsonLine,
    ) : DetailRow {
        override val text get() = line.text
    }

    data class Note(override val text: String) : DetailRow

    /** Where a search in the call starts. */
    data object Find : DetailRow {
        override val text get() = ""
    }
}

/** @property rows that stand under [head] while it is open. */
internal class DetailPart(
    val head: DetailRow.Head,
    val rows: List<DetailRow>,
) {
    val all: List<DetailRow> get() = listOf(head) + rows
}

internal fun List<DetailRow>.byPart(): List<DetailPart> {
    val heads = indices.filter { this[it] is DetailRow.Head }
    return heads.mapIndexed { index, at -> DetailPart(this[at] as DetailRow.Head, subList(at + 1, heads.getOrNull(index + 1) ?: size)) }
}

/**
 * How someone looks at a call.
 *
 * @property toggled the parts that aren't as they start: a part with many headers starts closed.
 * @property groups of both bodies that aren't as they start, as the part's name and the path.
 */
internal data class DetailView(
    val asJson: Boolean = false,
    val toggled: Set<CallPart> = emptySet(),
    val groups: Set<String> = emptySet(),
)

/**
 * @param isSearching then everything is open, or a find could hide in a closed part.
 * @param facts about the call that it doesn't know itself, such as where it is saved.
 */
internal fun NetworkCall.detailRows(
    view: DetailView,
    isSearching: Boolean = false,
    facts: List<Pair<String, String>> = emptyList(),
): List<DetailRow> = buildList {
    val findPart = listOf(CallPart.ResponseBody, CallPart.RequestBody).firstOrNull { bodyOf(it)?.text != null }
    CallPart.entries.forEach { part ->
        val pairs = if (part == CallPart.General) general().drop(1) + facts else pairsOf(part)
        val body = bodyOf(part)
        val note = when {
            part == CallPart.General -> ""
            body != null -> if (body.size == 0L) "Empty" else body.size?.let(::sizeText).orEmpty()
            pairs.isEmpty() -> return@forEach
            else -> "${pairs.size}"
        }
        // Without a request body there is nothing to say about it. Without a response one, there is.
        if (part == CallPart.RequestBody && body?.size == 0L) return@forEach
        if (part == CallPart.ResponseBody && body == null) return@forEach
        val isOpen = isSearching || startsOpen(part) != (part in view.toggled)
        add(DetailRow.Head(part, note, isOpen, canCopy = body == null || body.text != null))
        if (!isOpen) return@forEach
        if (part == findPart) add(DetailRow.Find)
        when {
            body != null -> addBody(part, body, view, isSearching)
            view.asJson && part != CallPart.General -> addLines(pairsAsJson(pairs))
            else -> pairs.forEach { (name, value) -> add(DetailRow.Pair(name, value)) }
        }
    }
}

private fun NetworkCall.startsOpen(part: CallPart) = when (part) {
    CallPart.RequestHeaders -> requestBody.size == 0L
    CallPart.ResponseHeaders -> false
    else -> true
}

private fun MutableList<DetailRow>.addBody(
    part: CallPart,
    body: NetworkBody,
    view: DetailView,
    isSearching: Boolean,
) {
    val text = body.text ?: return run { add(DetailRow.Note(body.note ?: "Empty")) }
    val json = jsonOrNull(text)
    when {
        json == null -> queryParameters(text).forEach { (name, value) -> add(DetailRow.Pair(name, value)) }

        view.asJson -> addLines(json)

        else -> {
            val toggled = view.groups.mapNotNullTo(mutableSetOf()) { it.removePrefix("$part ").takeIf { path -> path != it } }
            val rows = treeRows(json, toggled, isAllOpen = isSearching)
            if (rows.isEmpty()) add(DetailRow.Note(if (json is JsonArray) "An empty list" else "An empty object"))
            rows.forEach { add(DetailRow.Tree(part, it)) }
        }
    }
}

private fun MutableList<DetailRow>.addLines(json: JsonElement) {
    jsonLines(json).forEachIndexed { index, line ->
        // One text of a million letters would freeze the screen.
        line.value.chunked(LONG).forEachIndexed { piece, value ->
            add(DetailRow.Line(if (piece == 0) index + 1 else null, line.copy(name = line.name.takeIf { piece == 0 }, value = value)))
        }
    }
}

/** In characters. */
internal const val LONG = 2_000

/** Why it went wrong, in the server's words when it has some. Null for a call that went well. */
internal fun NetworkCall.reason(): String? {
    (outcome as? Outcome.Failed)?.let { return it.reason }
    if (!isProblem) return null
    val body = responseBody?.text?.let(::jsonOrNull) as? JsonObject ?: return null
    // `{"error": {"message": …}}` is as common as `{"message": …}`.
    return listOfNotNull(body, body["error"] as? JsonObject, (body["errors"] as? JsonArray)?.firstOrNull() as? JsonObject)
        .firstNotNullOfOrNull { level ->
            ReasonNames.firstNotNullOfOrNull { (level[it] as? JsonPrimitive)?.takeIf { value -> value.isString && value.content != Redaction.MASK }?.content }
        }
        ?.take(300)
}

private val ReasonNames = listOf("message", "error_description", "detail", "title", "error")
