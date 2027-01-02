package io.github.muhrafitriandi.inspectra.network

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What a value is, for its colour. */
internal enum class JsonKind { Text, Number, Word, Group }

internal val JsonElement.kind: JsonKind
    get() = when (this) {
        is JsonObject, is JsonArray -> JsonKind.Group

        JsonNull -> JsonKind.Word

        is JsonPrimitive -> if (isString) {
            JsonKind.Text
        } else if (content == "true" || content == "false") {
            JsonKind.Word
        } else {
            JsonKind.Number
        }
    }

/**
 * One row of the tree: a value, or a group that can be closed.
 *
 * @property path unique in its body, such as `/items/0/id`. A `/` in a name is written `~1`, as in a JSON Pointer.
 * @property name of a field, or the place in a list.
 * @property value as it stands in the JSON; of a group, what is in it: "3 fields".
 * @property peek the start of what a closed group holds.
 */
internal data class TreeRow(
    val path: String,
    val depth: Int,
    val name: String,
    val value: String,
    val kind: JsonKind,
    val isOpen: Boolean = false,
    val isInList: Boolean = false,
    val peek: String = "",
)

/**
 * The rows of a JSON object or list. What is deep inside starts closed, except for the first item of a list, which shows what the
 * others look like.
 *
 * @param toggled the paths of the groups that aren't as they start.
 */
internal fun treeRows(
    root: JsonElement,
    toggled: Set<String> = emptySet(),
    isAllOpen: Boolean = false,
): List<TreeRow> = buildList {
    fun add(
        element: JsonElement,
        path: String,
        depth: Int,
    ) {
        element.children().forEach { (name, child) ->
            val childPath = "$path/${name.replace("~", "~0").replace("/", "~1")}"
            val isInList = element is JsonArray
            if (child.kind == JsonKind.Group && child.children().isNotEmpty()) {
                val startsOpen = depth == 0 || (depth == 1 && isInList && name == "0")
                val isOpen = isAllOpen || startsOpen != (childPath in toggled)
                add(TreeRow(childPath, depth, name, sizeOf(child), JsonKind.Group, isOpen, isInList, if (isOpen) "" else peek(child)))
                if (isOpen) add(child, childPath, depth + 1)
            } else {
                val value = when (child) {
                    is JsonObject -> EMPTY_OBJECT
                    is JsonArray -> EMPTY_LIST
                    is JsonPrimitive -> child.toString()
                }
                add(TreeRow(childPath, depth, name, value, if (child is JsonPrimitive) child.kind else JsonKind.Word, isInList = isInList))
            }
        }
    }
    add(root, "", 0)
}

/** In place of a value. Without quotes, so it can't be mistaken for one. */
internal const val EMPTY_OBJECT = "empty object"
internal const val EMPTY_LIST = "empty list"

private fun peek(group: JsonElement): String = group.children()
    .take(3)
    .joinToString { (name, child) ->
        val value = if (child is JsonPrimitive) child.content.take(PEEK) else sizeOf(child)
        if (group is JsonArray) value else "$name: $value"
    }
    .take(PEEK)

private const val PEEK = 60

internal fun JsonElement.children(): List<Pair<String, JsonElement>> = when (this) {
    is JsonObject -> entries.map { it.key to it.value }
    is JsonArray -> mapIndexed { index, item -> "$index" to item }
    is JsonPrimitive -> emptyList()
}

internal fun sizeOf(group: JsonElement): String = when (group) {
    is JsonObject -> counted(group.size, "field")
    is JsonArray -> counted(group.size, "item")
    is JsonPrimitive -> ""
}

internal fun counted(count: Int, one: String): String = when (count) {
    0 -> "no ${one}s"
    1 -> "1 $one"
    else -> "$count ${one}s"
}

/**
 * One line of JSON that is spread out.
 *
 * @property name with its quotes. Null in a list, and where a group ends.
 * @property value of a field, or the bracket, with the comma after it.
 */
internal data class JsonLine(
    val depth: Int,
    val name: String?,
    val value: String,
    val kind: JsonKind,
) {
    val text: String get() = "  ".repeat(depth) + (name?.let { "$it: " } ?: "") + value
}

/** Not with Json's own pretty printing: that reads numbers as doubles, so 1.50 becomes 1.5 and long ones lose digits. */
internal fun jsonLines(root: JsonElement): List<JsonLine> = buildList {
    fun add(
        element: JsonElement,
        name: String?,
        depth: Int,
        end: String,
    ) {
        val children = element.children()
        val (open, close) = if (element is JsonArray) "[" to "]" else "{" to "}"
        when {
            element is JsonPrimitive -> add(JsonLine(depth, name, "$element$end", element.kind))

            children.isEmpty() -> add(JsonLine(depth, name, "$open$close$end", JsonKind.Group))

            else -> {
                add(JsonLine(depth, name, open, JsonKind.Group))
                children.forEachIndexed { index, (childName, child) ->
                    val quoted = if (element is JsonObject) JsonPrimitive(childName).toString() else null
                    add(child, quoted, depth + 1, if (index == children.lastIndex) "" else ",")
                }
                add(JsonLine(depth, null, "$close$end", JsonKind.Group))
            }
        }
    }
    add(root, null, 0, "")
}

/** Null when [text] isn't a JSON object or array. */
internal fun jsonOrNull(text: String): JsonElement? = try {
    Json.parseToJsonElement(text).takeIf { it !is JsonPrimitive }
} catch (_: SerializationException) {
    null
}

/** Null when [text] isn't a JSON object or array. */
internal fun prettyJson(text: String): String? = jsonOrNull(text)?.let { json -> jsonLines(json).joinToString("\n") { it.text } }
