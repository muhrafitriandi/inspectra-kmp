@file:OptIn(ExperimentalForeignApi::class)

package io.github.muhrafitriandi.inspectra

import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRect
import platform.Foundation.NSNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSValue
import platform.UIKit.CGRectValue
import platform.UIKit.UIApplication
import platform.UIKit.UIKeyboardFrameEndUserInfoKey
import platform.UIKit.UIKeyboardWillChangeFrameNotification
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UISceneDidActivateNotification
import platform.UIKit.UISceneDidDisconnectNotification
import platform.UIKit.UIWindowScene
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** Gives every scene (an iPad app can have several) a button and a panel of its own, for as long as the scene lives. */
internal class SceneOverlays {
    private val overlays = mutableMapOf<UIWindowScene, SceneOverlay>()
    private val store = ButtonPositionStore()
    private var keyboardFrame: CValue<CGRect>? = null

    fun watch(session: Session) {
        on(UISceneDidActivateNotification) { attach(it.`object`, session) }
        on(UISceneDidDisconnectNotification) { overlays.remove(it.`object`)?.remove() }
        on(UIKeyboardWillChangeFrameNotification) { note ->
            keyboardFrame = (note.userInfo?.get(UIKeyboardFrameEndUserInfoKey) as? NSValue)?.CGRectValue()
            overlays.values.forEach { it.keyboardFrame = keyboardFrame }
        }
        // For a late start, after the first scene became active. Not now: in the init of a SwiftUI App there is no UIApplication yet.
        dispatch_async(dispatch_get_main_queue()) { activeScenes().forEach { attach(it, session) } }
    }

    fun openInActiveScene() {
        activeScenes().firstNotNullOfOrNull { overlays[it] }?.open()
    }

    private fun attach(scene: Any?, session: Session) {
        if (scene !is UIWindowScene) return
        overlays.getOrPut(scene) { SceneOverlay(scene, session, store).also { it.keyboardFrame = keyboardFrame } }.place()
    }

    private fun activeScenes() =
        UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>().filter { it.activationState == UISceneActivationStateForegroundActive }

    /** For the rest of the app's life, as Inspectra itself. */
    private fun on(name: String?, action: (NSNotification) -> Unit) {
        NSNotificationCenter.defaultCenter.addObserverForName(name, `object` = null, NSOperationQueue.mainQueue) { note -> note?.let(action) }
    }
}
