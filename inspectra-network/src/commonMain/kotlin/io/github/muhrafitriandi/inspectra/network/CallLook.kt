package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Tone

/** What a call's status means, for its colour. */
internal val NetworkCall.tone: Tone
    get() = when {
        outcome is Outcome.Failed -> Tone.Bad
        outcome != Outcome.Done -> Tone.Neutral
        else -> toneOf(status ?: 0)
    }

internal fun toneOf(status: Int): Tone = when (status) {
    in 200..299 -> Tone.Good
    in 300..399 -> Tone.Info
    in 400..499 -> Tone.Warning
    in 500..599 -> Tone.Bad
    else -> Tone.Neutral
}

internal val NetworkCall.isProblem: Boolean get() = outcome is Outcome.Failed || (status ?: 0) >= 400

/** The status, or a word for a call without an answer. */
internal val NetworkCall.code: String
    get() = when (outcome) {
        Outcome.InProgress -> "Running"
        is Outcome.Failed -> "Failed"
        Outcome.Stopped -> "Stopped"
        Outcome.Done -> "${status ?: ""}"
    }

/** What follows the status: its name, or what the app did. Null when there is nothing to add. */
internal val NetworkCall.codeName: String?
    get() = when (outcome) {
        Outcome.InProgress, Outcome.Done -> status?.let(StatusNames::get)
        Outcome.Stopped -> "by the app"
        is Outcome.Failed -> null
    }

/** An address in the parts that the screens show. */
internal class Address(url: String) {
    private val rest = url.substringAfter("://")
    val host: String = rest.takeWhile { it !in "/?#" }

    /** Such as "https://api.example.com". */
    val origin: String = url.substringBefore("://", "https") + "://$host"
    val path: String = rest.drop(host.length).substringBefore('#').substringBefore('?').ifEmpty { "/" }

    /** As in the URL, without the question mark. Empty without a query. */
    val query: String = rest.substringBefore('#').substringAfter('?', "")
}

internal val NetworkCall.address: Address get() = Address(url)

/** Such as "GET /v1/orders 422". */
internal val NetworkCall.label: String get() = "$method ${address.path} $code"

/** In the order of the URL, readable: `a%20b` is `a b`. */
internal fun queryParameters(query: String): List<Pair<String, String>> = query
    .split('&')
    .filter { it.isNotEmpty() }
    .map { it.substringBefore('=').urlDecoded() to it.substringAfter('=', "").urlDecoded() }

private fun String.urlDecoded(): String {
    if ('%' !in this && '+' !in this) return this
    val bytes = ArrayList<Byte>(length)
    var index = 0
    while (index < length) {
        val code = if (this[index] == '%' && index + 2 < length) substring(index + 1, index + 3).toIntOrNull(16) else null
        when {
            code != null -> {
                bytes += code.toByte()
                index += 3
            }

            this[index] == '+' -> {
                bytes += ' '.code.toByte()
                index++
            }

            else -> {
                // A pair of chars can be one letter, such as an emoji.
                val end = if (this[index].isHighSurrogate() && index + 1 < length) index + 2 else index + 1
                bytes += substring(index, end).encodeToByteArray().asList()
                index = end
            }
        }
    }
    return bytes.toByteArray().decodeToString()
}

/** By name, whatever the case. Headers with the same name keep their order, which can matter. */
internal fun List<Pair<String, String>>.byName(): List<Pair<String, String>> = sortedBy { it.first.lowercase() }

/** What the registry of HTTP calls them, shortened where it is long. */
internal val StatusNames: Map<Int, String> = mapOf(
    100 to "Continue", 101 to "Switching protocols", 102 to "Processing", 103 to "Early hints",
    200 to "OK", 201 to "Created", 202 to "Accepted", 203 to "Non-authoritative", 204 to "No content", 205 to "Reset content",
    206 to "Partial content", 207 to "Multi-status", 208 to "Already reported", 226 to "IM used",
    300 to "Multiple choices", 301 to "Moved permanently", 302 to "Found", 303 to "See other", 304 to "Not modified",
    307 to "Temporary redirect", 308 to "Permanent redirect",
    400 to "Bad request", 401 to "Unauthorized", 402 to "Payment required", 403 to "Forbidden", 404 to "Not found",
    405 to "Method not allowed", 406 to "Not acceptable", 407 to "Proxy authentication", 408 to "Request timeout", 409 to "Conflict",
    410 to "Gone", 411 to "Length required", 412 to "Precondition failed", 413 to "Content too large", 414 to "URI too long",
    415 to "Unsupported media type", 416 to "Range not satisfiable", 417 to "Expectation failed", 418 to "I'm a teapot",
    421 to "Misdirected request", 422 to "Unprocessable", 423 to "Locked", 424 to "Failed dependency", 425 to "Too early",
    426 to "Upgrade required", 428 to "Precondition required", 429 to "Too many requests", 431 to "Headers too large",
    451 to "Unavailable for legal reasons",
    500 to "Server error", 501 to "Not implemented", 502 to "Bad gateway", 503 to "Unavailable", 504 to "Gateway timeout",
    505 to "HTTP version", 506 to "Variant also negotiates", 507 to "Insufficient storage", 508 to "Loop detected",
    510 to "Not extended", 511 to "Network authentication",
)

/** Of a group such as `4xx`. */
internal fun familyName(family: Int): String = when (family) {
    1 -> "Informational"
    2 -> "Success"
    3 -> "Redirect or not modified"
    4 -> "Client error"
    5 -> "Server error"
    else -> "Not in the standard"
}
