package io.github.muhrafitriandi.inspectra.core

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.StateFlow

/** One tool in the toolbox. Everything a tool needs, it gets through its own constructor. */
@InternalInspectraApi
public interface InspectraTool {
    /** Unique among the tools of an app, and the same in every run. */
    public val id: String

    public val title: String

    public val icon: ImageVector

    public val risk: ToolRisk

    /** What the hub says about the tool right now. Null inside when there is nothing to say. */
    public val status: StateFlow<ToolStatus?>? get() = null

    /**
     * A few letters for the button while the tool changes what the app experiences, such as "MOCK", so that nobody reports a
     * simulated problem as a real one. Null inside when there is nothing to say.
     */
    public val buttonNote: StateFlow<String?>? get() = null

    /**
     * Called once when Inspectra starts, on the main thread. A tool that changes anything in the app must not do so before.
     *
     * @param storage for what the tool has to remember between runs.
     */
    public fun start(storage: ToolStorage) {}

    /**
     * The tool's screens, each with a `ScreenBar` of its own. They leave the composition when the panel closes, so live work started
     * here stops by itself.
     */
    @Composable
    public fun Content()

    /** On top of the hub while the tool changes all of the app at once. Draws nothing when there is nothing to say. */
    @Composable
    public fun Banner() {}

    /** Forgets what the tool has recorded, on the main thread. What someone made or saved stays. */
    public fun clear() {}
}

/** What a tool can do to the app. The hub groups the tools by it. */
@InternalInspectraApi
public enum class ToolRisk {
    /** Only looks. */
    Observe,

    /** Changes what the app experiences, such as a mocked response. */
    Simulate,

    /** Changes the app's own data. */
    Modify,
}

/**
 * One line about a tool, such as "15 calls, 4 with problems".
 *
 * @property problems how many things need a look. The button adds them up.
 */
@InternalInspectraApi
public data class ToolStatus(
    val text: String,
    val tone: Tone = Tone.Neutral,
    val problems: Int = 0,
)

/** What a text or a colour says. Never by colour alone: the words next to it say the same. */
@InternalInspectraApi
public enum class Tone {
    Neutral,
    Good,
    Info,
    Warning,
    Bad,

    /** Inspectra changes what the app gets. */
    Active,
}
