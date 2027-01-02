package io.github.muhrafitriandi.inspectra

import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import kotlinx.coroutines.MainScope
import platform.Foundation.NSBundle
import platform.Foundation.NSThread
import platform.UIKit.UIDevice
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue
import platform.posix.QOS_CLASS_UTILITY

@InternalInspectraApi
public actual fun Inspectra.start(tools: List<InspectraTool>): Boolean {
    val overlays = SceneOverlays()
    val switch = ButtonSwitch(isOff = false, MainScope(), keepOff = {})
    val session = Session(tools, appLabel(), phoneLabel(), switch, open = overlays::openInActiveScene)
    if (begin(session)) {
        // What was shared has long arrived. Not on the main thread, which starts the app.
        dispatch_async(dispatch_get_global_queue(QOS_CLASS_UTILITY.toLong(), 0u)) { clearSharedFolder() }
        onMainThread {
            session.startTools(::IosToolStorage)
            overlays.watch(session)
        }
    }
    return true
}

/** Such as "iPhone, iOS 26.1". */
private fun phoneLabel() = UIDevice.currentDevice.run { "$model, $systemName $systemVersion" }

/** Such as "Kopi Kita 4.12.0". */
private fun appLabel(): String {
    fun value(key: String) = NSBundle.mainBundle.objectForInfoDictionaryKey(key) as? String
    return listOfNotNull(value("CFBundleDisplayName") ?: value("CFBundleName"), value("CFBundleShortVersionString")).joinToString(" ")
}

private fun onMainThread(action: () -> Unit) {
    if (NSThread.isMainThread) action() else dispatch_async(dispatch_get_main_queue(), action)
}
