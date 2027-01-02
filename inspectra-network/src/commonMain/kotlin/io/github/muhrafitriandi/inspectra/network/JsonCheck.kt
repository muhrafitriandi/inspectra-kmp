package io.github.muhrafitriandi.inspectra.network

/** Why a text can't be edited as fields, such as "line 4: a comma or } is missing". */
internal data class JsonMistake(
    val line: Int,
    val reason: String,
) {
    override fun toString(): String = "line $line: $reason"
}

/**
 * Null when [text] is JSON that fields can show without losing anything.
 *
 * The library's own parser isn't strict enough for that: it takes `{"a": oops}`, and of two fields with the same name it keeps one.
 * It also doesn't say in which line a mistake is.
 */
internal fun jsonMistake(text: String): JsonMistake? = try {
    JsonScanner(text).scan()
    null
} catch (e: JsonScanner.Stop) {
    JsonMistake(text.take(e.at).count { it == '\n' } + 1, e.reason)
}

/** As in RFC 8259. */
private class JsonScanner(private val text: String) {
    private var at = 0

    class Stop(
        val at: Int,
        val reason: String,
    ) : Exception()

    fun scan() {
        value(depth = 0)
        space()
        if (at < text.length) stop("something follows after the end")
    }

    private fun stop(reason: String, place: Int = at): Nothing = throw Stop(minOf(place, text.length), reason)

    private fun space() {
        while (at < text.length && text[at] in " \t\r\n") at++
    }

    private fun take(char: Char): Boolean {
        space()
        return (at < text.length && text[at] == char).also { if (it) at++ }
    }

    private fun value(depth: Int) {
        // Each level is a call in here, in the parser and in the screen's rows.
        if (depth > MAX_DEPTH) stop("more than $MAX_DEPTH levels deep")
        space()
        when (text.getOrNull(at)) {
            null -> stop("a value is missing")
            '{' -> group('}', "a comma or } is missing") { names -> field(names, depth) }
            '[' -> group(']', "a comma or ] is missing") { value(depth + 1) }
            '"' -> string()
            else -> word()
        }
    }

    private inline fun group(
        end: Char,
        missing: String,
        item: (names: MutableSet<String>) -> Unit,
    ) {
        at++
        if (take(end)) return
        val names = mutableSetOf<String>()
        do item(names) while (take(','))
        if (!take(end)) stop(missing)
    }

    private fun field(names: MutableSet<String>, depth: Int) {
        space()
        val start = at
        if (text.getOrNull(at) != '"') stop("a name in quotes is missing")
        val name = string()
        if (!names.add(name)) stop("\"$name\" is there twice", start)
        if (!take(':')) stop("a colon is missing after \"$name\"")
        value(depth + 1)
    }

    /** What the string says: `"\u0061"` and `"a"` are the same name. */
    private fun string(): String {
        val start = at++
        val content = StringBuilder()
        while (true) {
            when (val char = text.getOrNull(at++)) {
                // Where it starts says more than the end of the text.
                null, '\n' -> stop("the closing quote is missing", start)

                '"' -> return content.toString()

                '\\' -> content.append(escape())

                else -> if (char < ' ') stop("a tab or another control character in a text", at - 1) else content.append(char)
            }
        }
    }

    private fun escape(): Char {
        val char = text.getOrNull(at++)
        return if (char == 'u') unicode() else Escapes[char] ?: stop("a \\ that means nothing here", at - 1)
    }

    private fun unicode(): Char {
        val digits = text.substring(at, minOf(at + 4, text.length))
        if (digits.length < 4 || !digits.all { it.isHexDigit() }) stop("four digits are missing after \\u")
        at += 4
        return digits.toInt(16).toChar()
    }

    private fun Char.isHexDigit() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

    private fun word() {
        val start = at
        while (at < text.length && text[at] !in " \t\r\n,:]}[{\"") at++
        val word = text.substring(start, at)
        when {
            word.isEmpty() -> stop("a value is missing")
            word !in Words && !isJsonNumber(word) -> stop("\"${word.take(20)}\" needs quotes", start)
        }
    }

    private companion object {
        val Escapes = mapOf('"' to '"', '\\' to '\\', '/' to '/', 'n' to '\n', 't' to '\t', 'r' to '\r', 'b' to '\b', 'f' to '\u000C')
        val Words = setOf("true", "false", "null")
        const val MAX_DEPTH = 200
    }
}

internal fun isJsonNumber(text: String): Boolean = JsonNumber.matches(text)

private val JsonNumber = Regex("""-?(0|[1-9][0-9]*)(\.[0-9]+)?([eE][+-]?[0-9]+)?""")
