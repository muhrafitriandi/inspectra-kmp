package io.github.muhrafitriandi.inspectra.core

import androidx.compose.runtime.Composable

/** One tool in the toolbox. Everything a tool needs, it gets through its own constructor. */
public interface InspectraTool {
    /** Unique among the tools of an app, and the same in every run. */
    public val id: String

    public val title: String

    public val risk: ToolRisk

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
