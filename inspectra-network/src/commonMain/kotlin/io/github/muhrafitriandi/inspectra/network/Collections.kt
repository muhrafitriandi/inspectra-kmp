package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.ToolStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Calls that someone keeps, such as all of a sprint.
 *
 * @property labels to find it by: a sprint, a feature, anything.
 * @property isCollecting takes in every new kind of call while someone uses the app. One collection at a time.
 * @property source the file it came from.
 */
internal data class CallCollection(
    val id: Long,
    val name: String,
    val note: String = "",
    val labels: List<String> = emptyList(),
    val isCollecting: Boolean = false,
    val source: String? = null,
    val calls: List<SavedCall> = emptyList(),
) {
    /** In the order in which they came. An empty one last: it means "not grouped". */
    val groups: List<String> get() = calls.map { it.group }.distinct().sortedBy { it.isEmpty() }
}

/**
 * @property call its id is its own in the collection.
 * @property original before someone changed it.
 * @property isHandmade written by someone, and never sent.
 * @property isPlayedAnyway also when something in the answer is missing, see [whyNotPlayed].
 */
internal data class SavedCall(
    val call: NetworkCall,
    val group: String = "",
    val original: NetworkCall? = null,
    val isHandmade: Boolean = false,
    val isPlayedAnyway: Boolean = false,
) {
    val id: Long get() = call.id
}

/**
 * The path without its ids: `/menu/101` and `/menu/102` are one endpoint. A segment with a digit counts as an id, except a version
 * such as `v2`. That is a rule of thumb, and sometimes wrong.
 */
internal fun endpointOf(path: String): String = path.split('/').joinToString("/") { segment ->
    if (segment.any { it.isDigit() } && !Version.matches(segment)) "{id}" else segment
}

private val Version = Regex("""v\d+(\.\d+)*""", RegexOption.IGNORE_CASE)

/** Two calls of one kind show the same thing: the method, the endpoint and the status are equal. */
internal val NetworkCall.kind: String get() = "$method ${endpointOf(address.path)} $code"

/** Holds the collections and keeps them on the device, each in a file of its own. They only work after [start]. */
internal class Collections(private val worker: CoroutineScope) {
    private val saved = MutableStateFlow<List<CallCollection>?>(null)

    /** The newest first. Null until they are read from the device. */
    val all: StateFlow<List<CallCollection>?> get() = saved

    private var storage: ToolStorage? = null

    /** Ends when the collections are read, or can't be. Null before [start]. */
    var reading: Job? = null
        private set

    fun start(storage: ToolStorage) {
        this.storage = storage
        reading = worker.launch {
            saved.value = storage.names().filter { it.startsWith(PREFIX) }.mapNotNull { name ->
                val id = name.removePrefix(PREFIX).toLongOrNull()
                // One that can't be read must not take the others with it. Its file stays.
                id?.let { runCatching { storage.read(name)?.let { CollectionFile.read(it).collection.copy(id = id) } }.getOrNull() }
            }.sortedByDescending { it.id }
        }
    }

    fun find(id: Long?): CallCollection? = saved.value?.firstOrNull { it.id == id }

    /** @param collection its id is replaced by a new one, and its name when it is taken. */
    fun add(collection: CallCollection): CallCollection? {
        var added: CallCollection? = null
        update { all ->
            val new = collection.copy(id = (all.maxOfOrNull { it.id } ?: 0) + 1, name = freeName(collection.name, all))
            added = new
            listOf(new) + all
        }
        return added
    }

    /** "Sprint 10 (2)" when there is a "Sprint 10" already. */
    fun freeName(name: String): String = freeName(name, saved.value.orEmpty())

    private fun freeName(name: String, all: List<CallCollection>): String {
        val taken = all.map { it.name }.toSet()
        return generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name ($it)" }.first { it !in taken }
    }

    /** @property after null when it was deleted. */
    class Change(
        val before: CallCollection,
        val after: CallCollection?,
    )

    /** Null when there is no such collection anymore. */
    fun change(id: Long, action: (CallCollection) -> CallCollection): Change? {
        var change: Change? = null
        update { all ->
            all.map { if (it.id == id) action(it).also { after -> change = Change(it, after) } else it }
        }
        return change
    }

    fun delete(id: Long): Change? {
        val deleted = find(id) ?: return null
        update { all -> all.filterNot { it.id == id } }
        return Change(deleted, null)
    }

    /** Takes a change back. What was collected since then stays. */
    fun undo(change: Change) {
        val (before, after) = change.before to change.after
        update { all ->
            val isCollecting = before.isCollecting && all.none { it.isCollecting && it.id != before.id }
            val known = after?.calls.orEmpty().map { it.id }.toSet()
            val since = all.firstOrNull { it.id == before.id }?.calls.orEmpty().filter { it.id !in known }
            val back = before.copy(isCollecting = isCollecting).plusSaved(since)
            (all.filterNot { it.id == before.id } + back).sortedByDescending { it.id }
        }
    }

    /** Only [id] collects from now on. Null for none. */
    fun collectInto(id: Long?): Unit = update { all -> all.map { if (it.isCollecting == (it.id == id)) it else it.copy(isCollecting = it.id == id) } }

    /** A call has ended. Only what the server answered counts. */
    fun onEnded(call: NetworkCall) {
        if (call.isMocked || call.outcome != Outcome.Done) return
        val id = saved.value?.firstOrNull { it.isCollecting }?.id ?: return
        change(id) { if (it.isCollecting) it.plus(it.missing(listOf(call))) else it }
    }

    /** The screens and the calls of the app can change them at the same time. */
    private fun update(action: (List<CallCollection>) -> List<CallCollection>) {
        val before = saved.value ?: return
        saved.update { action(it.orEmpty()) }
        val after = saved.value.orEmpty()
        (before.filter { it !in after } + after.filter { it !in before }).map { it.id }.distinct().forEach(::store)
    }

    /** Writes what is there by then, so that a quick series of changes can't arrive in the wrong order. */
    private fun store(id: Long) {
        worker.launch {
            val collection = find(id)
            if (collection == null) storage?.delete("$PREFIX$id") else storage?.write("$PREFIX$id", CollectionFile.write(collection, isStored = true))
        }
    }

    private companion object {
        const val PREFIX = "collection-"
    }
}

/** With only the calls of [ids] changed. */
internal fun CallCollection.mapCalls(ids: Collection<Long>, change: (SavedCall) -> SavedCall): CallCollection = copy(calls = calls.map { if (it.id in ids) change(it) else it })

internal fun CallCollection.minusCalls(ids: Collection<Long>): CallCollection = copy(calls = calls.filterNot { it.id in ids })

/** With the finished ones of [calls] at the end, under ids of their own. */
internal fun CallCollection.plus(calls: List<NetworkCall>, group: String = ""): CallCollection =
    plusSaved(calls.filter { it.outcome != Outcome.InProgress }.map { SavedCall(it, group) })

internal fun CallCollection.plusSaved(calls: List<SavedCall>): CallCollection {
    val first = (this.calls.maxOfOrNull { it.id } ?: 0) + 1
    return copy(calls = this.calls + calls.mapIndexed { index, saved -> saved.copy(call = saved.call.copy(id = first + index, isMocked = false, playedFrom = null)) })
}

/** What of [calls] would be new: one example of each kind. */
internal fun CallCollection?.missing(calls: List<NetworkCall>): List<NetworkCall> {
    val known = this?.calls.orEmpty().map { it.call.kind }.toSet()
    return calls.filter { it.outcome != Outcome.InProgress && it.kind !in known }.distinctBy { it.kind }
}
