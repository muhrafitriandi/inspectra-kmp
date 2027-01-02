package io.github.muhrafitriandi.inspectra

import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import kotlinx.coroutines.MainScope
import platform.Foundation.NSBundle
import platform.Foundation.NSThread
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@InternalInspectraApi
public actual fun Inspectra.start(tools: List<InspectraTool>): Boolean {
    val overlays = SceneOverlays()
    val session = Session(tools, appLabel(), ButtonSwitch(isOff = false, MainScope(), keepOff = {}), open = overlays::openInActiveScene)
    if (begin(session)) {
        onMainThread {
            session.startTools(::IosToolStorage)
            overlays.watch(session)
        }
    }
    return true
}

/** Such as "Kopi Kita 4.12.0". */
private fun appLabel(): String {
    fun value(key: String) = NSBundle.mainBundle.objectForInfoDictionaryKey(key) as? String
    return listOfNotNull(value("CFBundleDisplayName") ?: value("CFBundleName"), value("CFBundleShortVersionString")).joinToString(" ")
}

private fun onMainThread(action: () -> Unit) {
    if (NSThread.isMainThread) action() else dispatch_async(dispatch_get_main_queue(), action)
}
