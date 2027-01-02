package io.github.muhrafitriandi.inspectra

import io.github.muhrafitriandi.inspectra.core.InspectraEnvironment
import io.github.muhrafitriandi.inspectra.core.InspectraTool

/**
 * Starts the toolbox. Call it once, when the app starts: in the `init` of a SwiftUI `App`, or in the app delegate.
 *
 * @param allowInProduction tools that may run although [environment] is production. Without it, only tools that just look do.
 * @param showButton false when the app opens the panel itself, with [Inspectra.open].
 */
public fun Inspectra.start(
    environment: InspectraEnvironment,
    tools: List<InspectraTool>,
    allowInProduction: Set<InspectraTool> = emptySet(),
    showButton: Boolean = true,
) {
    val overlays = SceneOverlays()
    val session = Session(environment, tools, allowInProduction, showButton, open = overlays::openInActiveScene)
    start(session)
    session.startTools(::IosToolStorage)
    overlays.watch(session)
}
