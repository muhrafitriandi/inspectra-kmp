package io.github.muhrafitriandi.inspectra

import androidx.compose.ui.graphics.Color
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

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
    val open: () -> Unit,
) {
    /** The panel can turn it off until the app restarts. */
    var showButton: Boolean = true

    /** What the button says besides its name. */
    val buttonNote: Flow<String?>
        get() {
            val notes = tools.mapNotNull { it.buttonNote }
            return if (notes.isEmpty()) flowOf(null) else combine(notes) { it.firstNotNullOfOrNull { note -> note } }
        }

    fun startTools(storage: (toolId: String) -> ToolStorage) {
        tools.forEach { it.start(storage(it.id)) }
    }
}

/** What the button says, and what a screen reader says for it. */
internal fun buttonText(note: String?): String = if (note == null) "</>" else "</>\n$note"

internal fun buttonDescription(note: String?): String = listOfNotNull("Open Inspectra", note).joinToString(", ")

/** Of the button and the panel's header. */
internal val InspectraColor: Color = Color(0xFF303F9F)
internal val OnInspectraColor: Color = Color.White
