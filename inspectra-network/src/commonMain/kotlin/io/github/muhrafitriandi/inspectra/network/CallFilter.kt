package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/**
 * Which calls the list shows.
 *
 * @property methods empty for all.
 * @property statuses empty for all. `200`, a whole family such as `4xx`, or one of the words below.
 */
internal data class CallFilter(
    val query: String = "",
    val methods: Set<String> = emptySet(),
    val statuses: Set<String> = emptySet(),
) {
    val isOn: Boolean get() = query.isNotBlank() || methods.isNotEmpty() || statuses.isNotEmpty()

    fun toggleMethod(method: String) = copy(methods = methods.toggled(method))

    fun toggleStatus(status: String) = copy(statuses = statuses.toggled(status))

    /** In the order of [calls]. */
    fun find(calls: List<NetworkCall>): List<Found> = calls.mapNotNull { call ->
        when {
            methods.isNotEmpty() && call.method !in methods -> null
            statuses.isNotEmpty() && call.statusKeys().none { it in statuses } -> null
            query.isBlank() -> Found(call)
            else -> call.find(query.trim())
        }
    }

    companion object {
        /** No answer came. */
        const val FAILED = "Failed, no answer"
        const val RUNNING = "Still running"
        const val MOCKED = "Mocked"

        val Saver: Saver<CallFilter, Any> = listSaver(
            save = { listOf(it.query, it.methods.toList(), it.statuses.toList()) },
            restore = {
                @Suppress("UNCHECKED_CAST")
                CallFilter(it[0] as String, (it[1] as List<String>).toSet(), (it[2] as List<String>).toSet())
            },
        )
    }
}

private fun Set<String>.toggled(item: String) = if (item in this) this - item else this + item

/** The filters that this call belongs to, such as its status and its family. */
internal fun NetworkCall.statusKeys(): List<String> = when {
    outcome is Outcome.Failed -> listOf(CallFilter.FAILED)
    outcome == Outcome.InProgress -> listOf(CallFilter.RUNNING)
    status != null -> listOf("$status", "${status / 100}xx")
    else -> emptyList()
} + if (isMocked) listOf(CallFilter.MOCKED) else emptyList()

/**
 * A call that fits the search.
 *
 * @property place where the text was found, such as "received body". Null when the row itself shows it.
 * @property around the text with a little of what stands next to it.
 */
internal data class Found(
    val call: NetworkCall,
    val place: String? = null,
    val around: String = "",
)

private fun NetworkCall.find(query: String): Found? {
    val keys = statusKeys()

    // Words can stand in any order here: "post orders 500".
    fun fits(address: String): Boolean {
        val line = listOfNotNull(method, address, code, codeName).joinToString(" ")
        return query.split(' ').all { word -> line.contains(word, ignoreCase = true) || keys.any { it.equals(word, ignoreCase = true) } }
    }
    // The row leaves out the query parameters.
    if (fits(url.substringBefore('?'))) return Found(this)

    fun lines(headers: List<Pair<String, String>>) = headers.joinToString("\n") { (name, value) -> "$name: $value" }
    val places = sequence {
        yield("address" to url)
        yield("sent body" to requestBody.text)
        yield("received body" to responseBody?.text)
        yield("error" to (outcome as? Outcome.Failed)?.reason)
        yield("sent headers" to lines(requestHeaders))
        yield("received headers" to lines(responseHeaders))
    }
    return places.firstNotNullOfOrNull { (place, text) ->
        val at = text?.indexOf(query, ignoreCase = true) ?: -1
        if (at < 0) null else Found(this, place, text!!.substring(maxOf(0, at - 14), minOf(text.length, at + query.length + 60)).replace('\n', ' '))
    } ?: if (fits(url)) Found(this) else null
}
