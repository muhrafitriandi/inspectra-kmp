package io.github.muhrafitriandi.inspectra

import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import platform.Foundation.NSThread
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@InternalInspectraApi
public actual fun Inspectra.start(tools: List<InspectraTool>): Boolean {
    val overlays = SceneOverlays()
    val session = Session(tools, open = overlays::openInActiveScene)
    if (begin(session)) {
        onMainThread {
            session.startTools(::IosToolStorage)
            overlays.watch(session)
        }
    }
    return true
}

private fun onMainThread(action: () -> Unit) {
    if (NSThread.isMainThread) action() else dispatch_async(dispatch_get_main_queue(), action)
}
