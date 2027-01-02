@file:OptIn(ExperimentalForeignApi::class)

package io.github.muhrafitriandi.inspectra

import androidx.compose.ui.window.ComposeUIViewController
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIGestureRecognizerStateBegan
import platform.UIKit.UIGestureRecognizerStateCancelled
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UIPanGestureRecognizer
import platform.UIKit.UIView
import platform.UIKit.UIViewAnimationOptionCurveEaseOut
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowLevelAlert
import platform.UIKit.UIWindowScene

/**
 * The button and the panel of one scene, each in a window of its own. The button's window is as small as the button, so touches
 * beside it go straight to the app. Both are above alerts.
 */
internal class SceneOverlay(
    private val scene: UIWindowScene,
    private val session: Session,
    private val store: ButtonStore,
) {
    private val controller = ButtonController(onTap = ::open, onDrag = ::drag, onResize = ::place)
    private val button = ButtonWindow(scene).apply {
        windowLevel = UIWindowLevelAlert + 2
        rootViewController = controller
    }
    private val watching = MainScope().apply {
        launch { session.buttonState.collect(controller::show) }
        launch { session.button.choice.collect { place() } }
    }

    private val filePicker = FilePicker(session::picked)

    /** While someone drags. */
    private var target: HideTargetWindow? = null
    private var panel: UIWindow? = null

    /** The app's window, which had the keyboard focus before the panel opened. */
    private var appWindow: UIWindow? = null
    private var grabbedAt = 0.0 to 0.0

    /** Where the keyboard is or was last, in the screen's coordinates. */
    var keyboardFrame: CValue<CGRect>? = null
        set(value) {
            field = value
            place()
        }

    fun place() {
        val area = area()
        button.setFrame(CGRectMake(store.position.x(area, SIZE).toDouble(), store.position.y(area, SIZE).toDouble(), BUTTON_SIZE, BUTTON_SIZE))
        button.setHidden(panel != null || session.button.choice.value != ButtonChoice.Shown)
    }

    fun open() {
        if (panel != null) return
        appWindow = scene.keyWindow
        panel = UIWindow(windowScene = scene).apply {
            windowLevel = UIWindowLevelAlert + 1
            rootViewController = ComposeUIViewController(
                // Compose wants an Info.plist key that an app without Compose has no reason to set.
                configure = { enforceStrictPlistSanityCheck = false },
            ) { Panel(session, onClose = ::close, onShare = { panel?.rootViewController?.share(it) }, onPickFile = ::pickFile) }
            makeKeyAndVisible()
        }
        place()
    }

    private fun pickFile() {
        panel?.rootViewController?.let(filePicker::openFrom)
    }

    private fun close() {
        release(panel)
        panel = null
        appWindow?.makeKeyWindow()
        appWindow = null
        place()
    }

    /** The scene is gone. */
    fun remove() {
        watching.cancel()
        showTarget(false)
        release(panel)
        panel = null
        appWindow = null
        release(button)
    }

    /** Without its controller: window, controller and this class refer to each other, and no garbage collector sees all three. */
    private fun release(window: UIWindow?) {
        window?.setHidden(true)
        window?.rootViewController = null
    }

    private fun drag(pan: UIPanGestureRecognizer) {
        // In the scene's coordinates: the button's own window moves with the finger.
        val finger = pan.locationInView(button)
        if (pan.state == UIGestureRecognizerStateBegan) {
            grabbedAt = finger.useContents { x to y }
            showTarget(true)
        }
        val (x, y) = button.convertPoint(finger, toCoordinateSpace = scene.coordinateSpace).useContents { x - grabbedAt.first to y - grabbedAt.second }
        button.setFrame(CGRectMake(x, y, BUTTON_SIZE, BUTTON_SIZE))
        val area = area()
        val hides = area.hides(x.toFloat(), y.toFloat(), SIZE)
        target?.isHit = hides
        if (pan.state != UIGestureRecognizerStateEnded && pan.state != UIGestureRecognizerStateCancelled) return
        showTarget(false)
        if (hides && pan.state == UIGestureRecognizerStateEnded) {
            session.button.choose(ButtonChoice.HiddenUntilReopened)
        } else {
            store.position = ButtonPosition.nearest(x.toFloat(), y.toFloat(), SIZE, area)
        }
        // To its side, or hidden at once.
        if (hides) place() else UIView.animateWithDuration(ButtonLook.SETTLE_MILLIS / 1000.0, 0.0, UIViewAnimationOptionCurveEaseOut, ::place, null)
    }

    private fun showTarget(isShown: Boolean) {
        release(target)
        target = if (!isShown) {
            null
        } else {
            HideTargetWindow(scene).apply {
                windowLevel = UIWindowLevelAlert + 1
                val (width, height) = scene.coordinateSpace.bounds.useContents { size.width to size.height }
                place(area(), width, height)
                setHidden(false)
            }
        }
    }

    private fun area(): ButtonArea {
        val (width, height) = scene.coordinateSpace.bounds.useContents { size.width to size.height }
        // The button's own window is too small to touch the edges, so it has no safe area.
        val window = scene.windows.filterIsInstance<UIWindow>().firstOrNull { it != button && it != panel && it != target }
        val bottom = minOf(height, keyboardTop() ?: height)
        if (window == null) return ButtonArea(ButtonLook.GAP, 0f, width.toFloat() - ButtonLook.GAP, bottom.toFloat())
        return window.safeAreaInsets.useContents {
            ButtonArea(left.toFloat() + ButtonLook.GAP, top.toFloat(), (width - right).toFloat() - ButtonLook.GAP, minOf(height - this.bottom, bottom).toFloat())
        }
    }

    /** Null when there is no keyboard at the bottom of the screen. An iPad's floating keyboard can be moved away by hand. */
    private fun keyboardTop(): Double? {
        val frame = keyboardFrame ?: return null
        val screen = scene.screen.bounds.useContents { size.height }
        val docked = frame.useContents { size.height > 0 && origin.y < screen && origin.y + size.height >= screen }
        if (!docked) return null
        return scene.coordinateSpace.convertRect(frame, fromCoordinateSpace = scene.screen.coordinateSpace).useContents { origin.y }
    }

    private companion object {
        const val SIZE = BUTTON_SIZE.toFloat()
    }
}
