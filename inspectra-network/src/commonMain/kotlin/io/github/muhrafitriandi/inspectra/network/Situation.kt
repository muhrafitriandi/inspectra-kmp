package io.github.muhrafitriandi.inspectra.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** What people most often want to see in their app. It fills the form in; everything can still be changed. */
internal enum class Situation(val title: String) {
    AsRecorded("As recorded"),
    Success("Success"),
    EmptyList("Empty list"),
    ServerError("Server error"),
    SignedOut("Signed out"),
    NoConnection("No connection"),
    Timeout("Timeout"),
    ;

    /**
     * Null where it makes no sense.
     *
     * @param recorded the answer of the call that the mock was made from.
     */
    fun answer(current: MockAnswer, recorded: MockAnswer?): MockAnswer? = when (this) {
        AsRecorded -> recorded
        Success -> if (recorded == null) current.copy(failure = null, status = 200) else null
        EmptyList -> (recorded ?: current).let { base -> emptied(base.body)?.let { base.copy(failure = null, body = it) } }
        ServerError -> current.copy(failure = null, status = 500, body = error("INTERNAL", "Something went wrong on our side."))
        SignedOut -> current.copy(failure = null, status = 401, body = error("TOKEN_EXPIRED", "The access token has expired."))
        NoConnection -> current.copy(failure = MockFailure.NoConnection)
        Timeout -> current.copy(failure = MockFailure.Timeout)
    }?.copy(delayMillis = current.delayMillis)
}

private fun error(code: String, message: String) = "{\n  \"code\": \"$code\",\n  \"message\": \"$message\"\n}"

/** The same answer with its lists empty. Null without a list. */
private fun emptied(body: String): String? = when (val json = jsonOrNull(body)) {
    is JsonArray -> "[]"
    is JsonObject -> if (json.values.any { it is JsonArray }) JsonObject(json.mapValues { (_, value) -> value.emptied() }).let(::jsonLines).joinToString("\n") { it.text } else null
    else -> null
}

private fun JsonElement.emptied() = if (this is JsonArray) JsonArray(emptyList()) else this
