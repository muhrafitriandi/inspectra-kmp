package io.github.muhrafitriandi.inspectra.network

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.muhrafitriandi.inspectra.core.PickedFile
import io.github.muhrafitriandi.inspectra.core.Redaction

/** @property hidden how many secrets were masked while reading. */
internal class ImportFile(
    val name: String,
    val collection: CallCollection,
    val mocks: List<Mock>,
    val hidden: Int,
)

/**
 * Reads a file from anywhere: a collection of Inspectra or a HAR file. Masks it again: another tool may not have, and another app
 * may have other names for its secrets.
 *
 * @throws UnreadableFile with what is wrong.
 */
internal fun readFile(
    file: PickedFile,
    redaction: Redaction,
    bodyLimit: Int = NetworkTool.Limits().body,
): ImportFile {
    val text = file.text?.removePrefix("\uFEFF") ?: throw UnreadableFile("This is no text, or larger than 20 MB.")
    val masking = Masking(redaction)
    readHar(text, masking, bodyLimit)?.let { calls ->
        if (calls.isEmpty()) throw UnreadableFile("This HAR file has no calls.")
        val name = file.name.removeSuffix(".har")
        return ImportFile(file.name, CallCollection(0, name, source = file.name, calls = calls.map { SavedCall(it) }), emptyList(), calls.sumOf { it.maskCount() })
    }
    val content = CollectionFile.read(text)
    val calls = content.collection.calls.map { it.copy(call = masking.again(it.call), original = null, isPlayedAnyway = false) }
    val mocks = content.mocks.map { masking.again(it) }
    if (calls.isEmpty() && mocks.isEmpty()) throw UnreadableFile("This file has no calls and no mocks.")
    val hidden = calls.sumOf { it.call.maskCount() } - content.collection.calls.sumOf { it.call.maskCount() } +
        mocks.sumOf { it.maskCount() } - content.mocks.sumOf { it.maskCount() }
    return ImportFile(file.name, content.collection.copy(isCollecting = false, source = file.name, calls = calls), mocks, hidden)
}

private fun NetworkCall.maskCount() =
    listOfNotNull(url, requestBody.text, responseBody?.text).sumOf(::maskCount) + (requestHeaders + responseHeaders).sumOf { maskCount(it.second) }

private fun Mock.maskCount() = maskCount(answer.body) + maskCount(url) + answer.headers.sumOf { maskCount(it.second) }

private fun maskCount(text: String) = text.split(Redaction.MASK).size - 1

/** How something in a file compares to what is here already. */
internal enum class Match { New, Same, Different }

/** What to do with those that are [Match.Different]. */
internal enum class Conflict(val title: String) {
    Mine("Keep mine"),
    Theirs("Take the file's"),
    Both("Keep both"),
}

/** Choices about a file, before anything of it is taken. */
internal class ImportForm(
    val file: ImportFile,
    targetId: Long? = null,
) {
    /** Null for a new collection. */
    var targetId by mutableStateOf(targetId)
    var conflict by mutableStateOf(Conflict.Mine)

    /** Off, because a file must not silently change what the app gets. */
    var turnsOn by mutableStateOf(false)

    fun matches(target: CallCollection?): List<Match> = file.collection.calls.map { saved ->
        val alike = target?.calls.orEmpty().filter { it.call.kind == saved.call.kind }
        when {
            alike.isEmpty() -> Match.New
            alike.any { it.call.answer() == saved.call.answer() } -> Match.Same
            else -> Match.Different
        }
    }

    /** What [target] becomes. */
    fun into(target: CallCollection): CallCollection {
        val matches = matches(target)
        val calls = file.collection.calls
        val kept = if (conflict == Conflict.Theirs) {
            val replaced = calls.filterIndexed { index, _ -> matches[index] == Match.Different }.map { it.call.kind }.toSet()
            target.copy(calls = target.calls.filterNot { it.call.kind in replaced })
        } else {
            target
        }
        return kept.plusSaved(calls.filterIndexed { index, _ -> takes(matches[index]) })
    }

    fun takes(match: Match): Boolean = match == Match.New || (match == Match.Different && conflict != Conflict.Mine)

    fun matches(mocks: List<Mock>): List<Match> = file.mocks.map { mock ->
        val alike = mocks.filter { it.isFor(mock) }
        when {
            alike.isEmpty() -> Match.New
            alike.any { it.answer.normal() == mock.answer.normal() } -> Match.Same
            else -> Match.Different
        }
    }

    /** What [mocks] become. The new ones come first, as those that someone makes. */
    fun into(mocks: List<Mock>): List<Mock> {
        val matches = matches(mocks)
        val first = (mocks.maxOfOrNull { it.id } ?: 0) + 1
        val taken = file.mocks.filterIndexed { index, _ -> takes(matches[index]) }.mapIndexed { index, mock -> mock.copy(id = first + index, isOn = turnsOn && mock.isOn) }
        val replaced = if (conflict == Conflict.Theirs) mocks.filterNot { mine -> taken.any { it.isFor(mine) } } else mocks
        return taken + replaced
    }

    private fun NetworkCall.answer() = responseBody?.text?.let { jsonOrNull(it) ?: it }

    private fun Mock.isFor(other: Mock) = method == other.method && url == other.url && bodyContains == other.bodyContains

    /** A failure doesn't use the rest. */
    private fun MockAnswer.normal() = if (failure != null) listOf(failure, delayMillis) else listOf(status, headers.byName(), jsonOrNull(body) ?: body, delayMillis)
}
