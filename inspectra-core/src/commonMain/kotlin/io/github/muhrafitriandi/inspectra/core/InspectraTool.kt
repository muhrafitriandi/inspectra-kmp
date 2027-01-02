package io.github.muhrafitriandi.inspectra.core

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow

/** One tool in the toolbox. Everything a tool needs, it gets through its own constructor. */
public interface InspectraTool {
    /** Unique among the tools of an app, and the same in every run. */
    public val id: String

    public val title: String

    public val risk: ToolRisk

    /**
     * A few letters for the button while the tool changes what the app experiences, such as "MOCK", so that nobody reports a
     * simulated problem as a real one. Null inside when there is nothing to say.
     */
    public val buttonNote: StateFlow<String?>? get() = null

    /**
     * Called once by `Inspectra.start`, on the main thread, unless the environment turns the tool off. A tool that changes
     * anything in the app must not do so before.
     *
     * @param storage for what the tool has to remember between runs.
     */
    public fun start(storage: ToolStorage) {}

    /** The tool's screen. It leaves the composition when the panel closes, so live work started here stops by itself. */
    @Composable
    public fun Content()

    /** Forgets everything the tool has collected. "Clear all" in the panel calls this, on the main thread. */
    public fun clear()
}

/** What a tool can do to the app. In a production environment only [Observe] tools run, unless the app allows one by name. */
public enum class ToolRisk {
    /** Only looks. */
    Observe,

    /** Changes what the app experiences, such as a mocked response. */
    Simulate,

    /** Changes the app's own data. */
    Modify,
}
