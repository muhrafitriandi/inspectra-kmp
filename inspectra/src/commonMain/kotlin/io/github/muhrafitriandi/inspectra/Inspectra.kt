package io.github.muhrafitriandi.inspectra

import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.PickedFile
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** The toolbox: a floating button that opens a panel with tools. The adapters' `inspect()` starts it. */
@InternalInspectraApi
public object Inspectra {
    private val current = MutableStateFlow<Session?>(null)

    internal val session: Session? get() = current.value

    /** Opens the panel. Does nothing before the start, or while the panel is open. On the main thread. */
    public fun open() {
        session?.open()
    }

    /** False when it has already started. */
    internal fun begin(session: Session): Boolean = current.compareAndSet(null, session)
}

/**
 * Starts the toolbox with [tools]. Every client's `inspect()` calls it, from any thread, and only the first one counts.
 *
 * @return false when Inspectra can't run here, such as in a unit test or in a second process of an Android app.
 */
@InternalInspectraApi
public expect fun Inspectra.start(tools: List<InspectraTool>): Boolean

/** What is in the toolbox, and what the platform needs to act on it. */
internal class Session(
    val tools: List<InspectraTool>,
    /** The app's name and version, for the top of the hub. */
    val app: String,
    /** Its model and system, for a report. */
    val phone: String,
    val button: ButtonSwitch,
    val open: () -> Unit,
) {
    val buttonState: Flow<ButtonState> = combine(
        tools.mapNotNull { it.buttonNote }.latest().map { notes -> notes.firstNotNullOfOrNull { it } },
        tools.mapNotNull { it.status }.latest().map { all -> all.sumOf { it?.problems ?: 0 } },
        ::ButtonState,
    ).distinctUntilChanged()

    /** What waits for the file that someone is picking. Here and not in the panel, which may be created again meanwhile. */
    var onPicked: ((PickedFile) -> Unit)? = null

    fun picked(file: PickedFile) {
        onPicked?.invoke(file)
        onPicked = null
    }

    fun startTools(storage: (toolId: String) -> ToolStorage) {
        tools.forEach { it.start(storage(it.id)) }
    }

    /** What someone made or saved stays. */
    fun clearRecorded() = tools.forEach { it.clear() }
}

/** `combine` of nothing never says anything. */
private inline fun <reified T> List<Flow<T>>.latest(): Flow<List<T>> = if (isEmpty()) flowOf(emptyList()) else combine(this) { it.toList() }

/** What the button shows besides its icon. */
internal data class ButtonState(
    val note: String? = null,
    val problems: Int = 0,
) {
    /** Null without problems. There is no room for three digits. */
    val badge: String? get() = if (problems == 0) {
        null
    } else if (problems > 99) {
        "99+"
    } else {
        "$problems"
    }

    /** For a screen reader. */
    val description: String
        get() {
            val problems = if (problems == 0) {
                null
            } else if (problems == 1) {
                "1 problem"
            } else {
                "$problems problems"
            }
            return listOfNotNull("Open Inspectra", note, problems).joinToString(", ")
        }
}
