package io.github.muhrafitriandi.inspectra.core

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Masks values by the name they are stored under: a header, a JSON field, a query parameter, a column, a preference key.
 * Tools apply it before they store anything, so copying and sharing can't leak what was never kept.
 *
 * Names are compared without case, `-`, `_` and other punctuation: `access_token` and `accessToken` are the same name.
 *
 * It can't recognise a secret under an ordinary name, in free text, or in the path of a URL. Add names for those your app has.
 */
public class Redaction private constructor(
    private val names: Set<String>,
    private val parts: Set<String>,
    private val visible: Set<String>,
) {
    /** Also masks values stored under exactly these names. */
    public fun withNames(vararg names: String): Redaction = Redaction(this.names + normalized(names), parts, visible)

    /** Also masks values whose name contains one of these parts, such as "account" for `bankAccountNumber`. */
    public fun withNamesContaining(vararg parts: String): Redaction = Redaction(names, this.parts + normalized(parts), visible)

    /** Shows values stored under exactly these names, even when another rule masks them, such as "nextPageToken". */
    public fun showing(vararg names: String): Redaction = Redaction(this.names, parts, visible + normalized(names))

    public fun isSensitive(name: String): Boolean {
        val whole = name.normalized()
        if (whole in visible) return false
        // `user[pin]` and `user.pin` are the field `pin`.
        val last = name.trimEnd(']').substringAfterLast('[').substringAfterLast('.').normalized()
        return whole in names || last in names || parts.any { it in whole }
    }

    /** [value], or the mask when [name] is sensitive. */
    public fun value(name: String, value: String): String = if (isSensitive(name)) MASK else value

    /**
     * JSON with its sensitive fields masked, without the original spacing. Null when [text] isn't a valid JSON object or
     * array, for example because it was cut off: nothing can be said about what it holds, so show its size instead.
     */
    public fun json(text: String): String? {
        if (nesting(text) > MAX_NESTING) return null
        return try {
            // A bare value has no name to judge it by, and could be the token itself. The parser takes any single word for one.
            Json.parseToJsonElement(text).takeIf { it !is JsonPrimitive }?.let { masked(it, mutableMapOf()).toString() }
        } catch (_: SerializationException) {
            null
        }
    }

    /** A query string or a form body (`a=1&b=2`) with its sensitive values masked. */
    public fun query(text: String): String = text.split('&').joinToString("&") { pair ->
        val name = pair.substringBefore('=')
        when {
            '=' !in pair -> pair

            isSensitive(name.percentDecoded()) -> "$name=$MASK"

            // Some servers also separate pairs with a semicolon.
            ';' in pair -> pair.split(';').joinToString(";") { if (';' in it) it else query(it) }

            else -> pair
        }
    }

    /** A URL with its sensitive query and fragment values masked, and any `user:password@` too. */
    public fun url(url: String): String {
        val beforeFragment = url.substringBefore('#')
        val address = beforeFragment.substringBefore('?')
        val query = if ('?' in beforeFragment) "?" + query(beforeFragment.substringAfter('?')) else ""
        // OAuth sends tokens back in the fragment.
        val fragment = if ('#' in url) "#" + query(url.substringAfter('#')) else ""
        return withoutUser(address) + query + fragment
    }

    /** Free text, such as an error message, with every URL in it masked as [url] does. It can't recognise other secrets. */
    public fun urlsIn(text: String): String = if ("://" in text) URL.replace(text) { url(it.value) } else text

    /** @param known the names judged so far: a list repeats the same few names for every item. */
    private fun masked(element: JsonElement, known: MutableMap<String, Boolean>): JsonElement = when (element) {
        is JsonObject -> JsonObject(
            element.mapValues { (name, value) ->
                // A null is worth seeing when debugging, and gives nothing away.
                if (value != JsonNull && known.getOrPut(name) { isSensitive(name) }) JsonPrimitive(MASK) else masked(value, known)
            },
        )

        is JsonArray -> JsonArray(element.map { masked(it, known) })

        // Links can be signed.
        is JsonPrimitive -> if (element.isString && "://" in element.content) JsonPrimitive(urlsIn(element.content)) else element
    }

    public companion object {
        /** What stands in place of a masked value. */
        public const val MASK: String = "•••"

        /** Masks common names of passwords, tokens, keys, cookies and card security codes. */
        public val Default: Redaction = Redaction(emptySet(), emptySet(), emptySet())
            .withNamesContaining(
                "password", "passwd", "passphrase", "passcode", "secret", "token", "credential", "api key", "private key",
                "access key", "authorization", "cookie", "session id", "signature", "jwt",
            )
            .withNames("pwd", "pass", "pin", "otp", "cvv", "cvc", "auth", "session", "sig", "x-amz-credential")

        private const val MAX_NESTING = 100

        // Up to the next space or quote: brackets and commas can be part of a secret.
        private val URL = Regex("""[a-zA-Z][a-zA-Z0-9+.-]*://[^\s"<>]+""")

        private fun String.normalized() = filter { it.isLetterOrDigit() }.lowercase()

        private fun normalized(names: Array<out String>): Set<String> = names.mapTo(mutableSetOf()) { name ->
            name.normalized().also { require(it.isNotEmpty()) { "\"$name\" has no letter or digit, so it can't be matched." } }
        }

        /** At most this deep: brackets inside strings count too. Parsing deeper JSON could overflow the stack. */
        private fun nesting(text: String): Int {
            var depth = 0
            var deepest = 0
            for (char in text) {
                when (char) {
                    '{', '[' -> deepest = maxOf(deepest, ++depth)
                    '}', ']' -> depth--
                }
            }
            return deepest
        }

        private fun withoutUser(address: String): String {
            val start = address.indexOf("//").let { if (it < 0) return address else it + 2 }
            val end = address.indexOf('/', start).let { if (it < 0) address.length else it }
            val at = address.lastIndexOf('@', end - 1)
            return if (at < start) address else address.replaceRange(start, at, MASK)
        }

        private fun String.percentDecoded(): String {
            if ('%' !in this) return this
            return Regex("%[0-9a-fA-F]{2}").replace(this) { it.value.drop(1).toInt(16).toChar().toString() }
        }
    }
}
