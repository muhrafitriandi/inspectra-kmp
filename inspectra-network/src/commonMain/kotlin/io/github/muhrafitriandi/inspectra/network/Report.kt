package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * A report about one call, while someone writes it.
 *
 * @property earlier the calls before it, the newest first.
 */
internal class ReportForm(
    val call: NetworkCall,
    val earlier: List<NetworkCall>,
) {
    var expected by mutableStateOf("")
    var steps by mutableStateOf(3)
}

/** What a developer needs to start, as Markdown. Personal data is hidden: nobody checks a report line by line. */
internal fun reportText(
    call: NetworkCall,
    earlier: List<NetworkCall>,
    expected: String,
    about: List<Pair<String, String>>,
): String {
    val seen = PersonalData().hide(call, PersonalKind.entries.toSet())
    val happened = listOfNotNull(listOfNotNull(seen.code, seen.codeName).joinToString(" "), seen.reason()).distinct().joinToString(": ")
    val facts = listOf("What happened" to happened, "Expected" to expected.trim().ifEmpty { "(not filled in)" }) +
        about +
        ("At" to localTime(call.startedAt, "yyyy-MM-dd HH:mm:ss.SSS XXX"))
    val steps = earlier.reversed().mapIndexed { index, step ->
        val took = step.duration?.let { ", ${durationText(it)}" }.orEmpty()
        "${index + 1}. ${clockTime(step.startedAt)} ${step.method} ${step.address.path}: ${step.code}$took"
    }
    return listOfNotNull(
        "## ${call.method} ${call.address.path} ${if (call.outcome is Outcome.Failed) "got no answer" else "answered ${call.code}"}",
        // Two spaces at the end of a line break it.
        facts.joinToString("  \n") { (name, value) -> "**$name:** $value" },
        if (steps.isEmpty()) null else "### What the app did before\n${steps.joinToString("\n")}",
        "### More\n\nThe attached file has these calls with their headers and bodies. Inspectra opens it.",
    ).joinToString("\n\n")
}
