package io.github.muhrafitriandi.inspectra

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.muhrafitriandi.inspectra.core.InspectraEnvironment
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.ToolRisk
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/**
 * The toolbox: a floating button that opens a panel with the app's tools. Start it once, when the app starts, from code that only
 * internal builds contain. All calls belong on the main thread.
 */
public object Inspectra {
    internal var session: Session? = null
        private set

    /** Opens the panel, for an app that has its own way in, such as a menu item or a shake. Does nothing while it is open. */
    public fun open() {
        checkNotNull(session) { "Call Inspectra.start first." }.open()
    }

    internal fun start(session: Session) {
        check(this.session == null) { "Inspectra has already started." }
        this.session = session
    }
}

/** What the app passed to `start`, and what the platform needs to act on it. */
internal class Session(
    val environment: InspectraEnvironment,
    val tools: List<InspectraTool>,
    private val allowInProduction: Set<InspectraTool>,
    /** Off when the app has its own way in; the panel can also turn it off until the app restarts. */
    var showButton: Boolean,
    val open: () -> Unit,
) {
    init {
        val repeated = tools.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(repeated.isEmpty()) { "Tools need ids of their own. Used more than once: $repeated" }
        require(tools.containsAll(allowInProduction)) { "allowInProduction names a tool that isn't in tools." }
    }

    /** What the button says besides the environment. */
    val buttonNote: Flow<String?>
        get() {
            val notes = tools.filter(::isAvailable).mapNotNull { it.buttonNote }
            return if (notes.isEmpty()) flowOf(null) else combine(notes) { it.firstNotNullOfOrNull { note -> note } }
        }

    fun startTools(storage: (toolId: String) -> ToolStorage) {
        tools.filter(::isAvailable).forEach { it.start(storage(it.id)) }
    }

    fun isAvailable(tool: InspectraTool): Boolean = !environment.isProduction || tool.risk == ToolRisk.Observe || tool in allowInProduction
}

/** What the button says, and what a screen reader says for it. */
internal fun InspectraEnvironment.buttonText(note: String?): String = if (note == null) name else "$name\n$note"

internal fun InspectraEnvironment.buttonDescription(note: String?): String = listOfNotNull("Inspectra $name", note).joinToString(", ")

/** Black or white, whichever is easier to read on the environment's colour. */
internal val InspectraEnvironment.textColor: Color get() = if (color.luminance() > 0.18f) Color.Black else Color.White
