package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal enum class FieldType(val title: String) {
    Text("Text"),
    Number("Number"),
    YesNo("Yes or no"),
    Null("Null"),
    Object("Object"),
    List("List"),
}

internal val JsonElement.type: FieldType
    get() = when (this) {
        is JsonObject -> FieldType.Object

        is JsonArray -> FieldType.List

        JsonNull -> FieldType.Null

        is JsonPrimitive -> when {
            isString -> FieldType.Text
            content == "true" || content == "false" -> FieldType.YesNo
            else -> FieldType.Number
        }
    }

/** A value of this type from what someone typed. Null when that isn't one. A number keeps its exact text: 1.50 isn't 1.5. */
internal fun FieldType.valueOf(typed: String): JsonElement? = when (this) {
    FieldType.Text -> JsonPrimitive(typed)
    FieldType.Number -> typed.trim().takeIf(::isJsonNumber)?.let(Json::parseToJsonElement)
    FieldType.YesNo -> JsonPrimitive(typed.trim() == "true")
    FieldType.Null -> JsonNull
    FieldType.Object -> JsonObject(emptyMap())
    FieldType.List -> JsonArray(emptyList())
}

/** Names and places in lists, from the outside in. */
internal typealias JsonPath = List<String>

internal fun JsonElement.at(path: JsonPath): JsonElement? = path.fold(this as JsonElement?) { element, step ->
    when (element) {
        is JsonObject -> element[step]
        is JsonArray -> step.toIntOrNull()?.let(element::getOrNull)
        else -> null
    }
}

/** This with another value at [path]. Everything else stays, in its order. */
internal fun JsonElement.change(path: JsonPath, action: (JsonElement) -> JsonElement): JsonElement {
    val step = path.firstOrNull() ?: return action(this)
    val rest = path.drop(1)
    return when (this) {
        is JsonObject -> JsonObject(mapValues { (name, value) -> if (name == step) value.change(rest, action) else value })
        is JsonArray -> JsonArray(mapIndexed { index, value -> if ("$index" == step) value.change(rest, action) else value })
        is JsonPrimitive -> this
    }
}

/** A row of the Fields view. */
internal sealed interface EditRow {
    val path: JsonPath
    val depth: Int get() = path.size

    /** @property text as someone types it, without quotes. */
    data class Value(
        override val path: JsonPath,
        val name: String,
        val type: FieldType,
        val text: String,
    ) : EditRow

    data class Group(
        override val path: JsonPath,
        val name: String,
        val size: String,
        val isOpen: Boolean,
    ) : EditRow

    /** Adds something to the group at [path]. */
    data class Add(
        override val path: JsonPath,
        val isList: Boolean,
    ) : EditRow
}

/**
 * A body that someone edits. [text] is the only truth: Fields and JSON are two views of it, so they can't disagree.
 */
internal class BodyState(text: String) {
    var text by mutableStateOf(text)
    var isJson by mutableStateOf(false)

    /** The groups that someone opened or closed. */
    private var opened by mutableStateOf(emptyMap<JsonPath, Boolean>())

    val mistake: JsonMistake? by derivedStateOf { if (this.text.isBlank()) null else jsonMistake(this.text) }

    /** Null when there is nothing that fields could show. */
    private val root: JsonElement? by derivedStateOf { if (this.text.isBlank() || mistake != null) null else Json.parseToJsonElement(this.text) }

    /** The body is a value of its own, such as `5`. Fields have nothing to hold on to then. */
    val isSingleValue: Boolean get() = root is JsonPrimitive

    val rows: List<EditRow> by derivedStateOf { root?.takeIf { it !is JsonPrimitive }?.let(::rowsOf).orEmpty() }

    private fun rowsOf(root: JsonElement): List<EditRow> = buildList {
        fun add(group: JsonElement, path: JsonPath) {
            group.children().forEach { (key, value) ->
                val here = path + key
                val name = if (group is JsonArray) "Item ${key.toInt() + 1}" else key
                if (value is JsonPrimitive) {
                    add(EditRow.Value(here, name, value.type, if (value is JsonNull) "" else value.content))
                } else {
                    val isOpen = opened[here] ?: startsOpen(here, value)
                    val title = if (group is JsonArray) listOf("${key.toInt() + 1}.", value.peek()).filter { it.isNotEmpty() }.joinToString(" ") else name
                    add(EditRow.Group(here, title, sizeOf(value), isOpen))
                    if (isOpen) add(value, here)
                }
            }
            add(EditRow.Add(path, group is JsonArray))
        }
        add(root, emptyList())
    }

    /** Small groups at the top, and the first item of a list as an example of the others. */
    private fun startsOpen(path: JsonPath, group: JsonElement) = when (path.size) {
        1 -> group.children().size < 7
        2 -> path.last() == "0"
        else -> false
    }

    fun toggle(row: EditRow.Group) {
        opened = opened + (row.path to !row.isOpen)
    }

    /** Opens everything around [path]. */
    private fun show(path: JsonPath) {
        opened = opened + path.indices.drop(1).associate { path.take(it) to true }
    }

    fun set(path: JsonPath, value: JsonElement) = write { it.change(path) { value } }

    private inline fun write(action: (JsonElement) -> JsonElement) {
        text = jsonLines(action(root ?: JsonObject(emptyMap()))).joinToString("\n") { it.text }
    }

    /** A form for the value at [path]. */
    fun edit(path: JsonPath): FieldForm? {
        val old = root?.at(path) ?: return null
        return FieldForm(path.dropLast(1), path.last(), old, root?.at(path.dropLast(1)))
    }

    /** A form for something new in the group at [path]. An empty body becomes an object with it. */
    fun newIn(path: JsonPath): FieldForm = FieldForm(path, null, null, root?.at(path) ?: JsonObject(emptyMap()))

    /** One more item like the last one, which is what a list nearly always needs. Null when the list is empty: then a form has to ask. */
    fun addLikeLast(path: JsonPath): Change? {
        val list = root?.at(path) as? JsonArray ?: return null
        val last = list.lastOrNull() ?: return null
        val item = if (last is JsonPrimitive) last.type.valueOf(if (last.type == FieldType.Number) "0" else "") ?: last else last
        show(path + "0")
        return changed(if (last is JsonPrimitive) "Item ${list.size + 1} added" else "Item ${list.size + 1} is a copy of item ${list.size}") {
            write { root -> root.change(path) { JsonArray(list + item) } }
        }
    }

    fun startList(): Change = changed("The body is a list now") { text = "[]" }

    fun apply(form: FieldForm): Change? {
        val value = form.value() ?: return null
        val name = form.name.trim()
        val isNew = form.key == null
        if (!isNew && value == form.old && (form.isItem || name == form.key)) return null
        val title = if (form.isItem) "Item" else name
        val message = when {
            isNew -> "$title added"
            !form.isItem && name != form.key -> "${form.key} is now $name"
            else -> "$title changed"
        }
        return changed(message) {
            write { root ->
                root.change(form.path) { group ->
                    when {
                        group is JsonArray -> if (isNew) JsonArray(group + value) else JsonArray(group.mapIndexed { index, item -> if ("$index" == form.key) value else item })
                        isNew -> JsonObject((group as JsonObject) + (name to value))
                        else -> JsonObject((group as JsonObject).entries.associate { (key, item) -> if (key == form.key) name to value else key to item })
                    }
                }
            }
            if (!isNew && !form.isItem) rename(form.path + form.key, form.path + name)
            show(form.path + name)
        }
    }

    /** What was open under the old name is open under the new one. */
    private fun rename(from: JsonPath, to: JsonPath) {
        opened = opened.mapKeys { (path, _) -> if (path.take(from.size) == from) to + path.drop(from.size) else path }
    }

    fun remove(form: FieldForm): Change? {
        val key = form.key ?: return null
        return changed(if (form.isItem) "Item ${key.toInt() + 1} removed" else "$key removed") {
            write { root ->
                root.change(form.path) { group ->
                    if (group is JsonArray) JsonArray(group.filterIndexed { index, _ -> "$index" != key }) else JsonObject((group as JsonObject) - key)
                }
            }
            // The items after it have other places now.
            val gone = if (form.isItem) form.path else form.path + key
            opened = opened.filterKeys { it.size <= gone.size || it.take(gone.size) != gone }
        }
    }

    private inline fun changed(message: String, action: () -> Unit): Change {
        val before = text
        action()
        return Change(message, before, after = text)
    }

    /** @return false when the body has changed since: newer typing must not be thrown away. */
    fun undo(change: Change): Boolean {
        if (text != change.after) return false
        text = change.before
        return true
    }

    class Change(
        val message: String,
        val before: String,
        val after: String,
    )
}

/** Something to tell the items of a list apart: what their first two values say. */
private fun JsonElement.peek(): String = children()
    .mapNotNull { (_, value) -> (value as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim()?.takeIf(String::isNotEmpty) }
    .take(2)
    .joinToString { if (it.length > 24) it.take(24) + "…" else it }

/**
 * A field or an item while someone adds or changes it.
 *
 * @property path of the group it is in.
 * @property key the name or the place. Null for a new one.
 */
internal class FieldForm(
    val path: JsonPath,
    val key: String?,
    val old: JsonElement?,
    private val group: JsonElement?,
) {
    val isItem: Boolean = group is JsonArray
    var name by mutableStateOf(if (isItem) "" else key.orEmpty())
    var type by mutableStateOf(old?.type ?: FieldType.Text)
        private set
    var typed by mutableStateOf((old as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content.orEmpty())
        private set

    /** Follows what is typed, until someone chooses. */
    private var isGuessed = old == null

    fun type(text: String) {
        typed = text
        // 0812 starts with a zero, so it is a phone number, and stays a text.
        if (isGuessed) type = if (isJsonNumber(text.trim())) FieldType.Number else FieldType.Text
    }

    fun choose(type: FieldType) {
        isGuessed = false
        if (type == FieldType.YesNo && typed != "false") typed = "true"
        this.type = type
    }

    fun chooseYes(isYes: Boolean) {
        typed = "$isYes"
    }

    val canSave: Boolean get() = problem() == null

    /** What keeps it from being saved. */
    fun problem(): String? {
        val wanted = name.trim()
        return when {
            !isItem && wanted.isEmpty() -> "Type a name"
            !isItem && wanted != key && (group as? JsonObject)?.containsKey(wanted) == true -> "$wanted is there already. The app would read only one of them."
            type == FieldType.Number && typed.isBlank() -> "Type a number"
            type == FieldType.Number && type.valueOf(typed) == null -> "\"${typed.trim()}\" isn't a number. Choose Text to keep it."
            else -> null
        }
    }

    /** What saving would throw away. */
    fun warning(): String? = old?.takeIf { it !is JsonPrimitive && it.children().isNotEmpty() && it.type != type }?.let { "Its ${sizeOf(it)} will be gone." }

    /** Null while there is a [problem]. */
    fun value(): JsonElement? = if (problem() != null) null else old?.takeIf { it.type == type && it !is JsonPrimitive } ?: type.valueOf(typed)
}
