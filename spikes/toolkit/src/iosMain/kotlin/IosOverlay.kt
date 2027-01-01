@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package dev.inspectra.spike

import androidx.compose.ui.window.ComposeUIViewController
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSize
import platform.Foundation.NSLog
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTimer
import platform.Foundation.NSValue
import platform.Foundation.NSSelectorFromString
import platform.UIKit.*

/** One small window per scene, so touches outside the button never reach Inspectra: no pass-through hit testing. */
object IosOverlay {
    private val overlays = mutableMapOf<UIWindowScene, SceneOverlay>()

    /** The keyboard's top in screen coordinates, or null while it is hidden. It is a window in front of every app window. */
    internal var keyboardTop: Double? = null

    fun install(environment: String) {
        NSNotificationCenter.defaultCenter.addObserverForName(UIKeyboardWillChangeFrameNotification, null, NSOperationQueue.mainQueue) { note ->
            val frame = (note?.userInfo?.get(UIKeyboardFrameEndUserInfoKey) as? NSValue)?.CGRectValue()
            keyboardTop = frame?.useContents { origin.y }
            overlays.values.forEach { it.place() }
        }
        NSNotificationCenter.defaultCenter.addObserverForName(UISceneDidActivateNotification, null, NSOperationQueue.mainQueue) { note ->
            log("scene active: ${note?.`object`}")
            (note?.`object` as? UIWindowScene)?.let { attach(it, environment) }
        }
        NSNotificationCenter.defaultCenter.addObserverForName(UISceneDidDisconnectNotification, null, NSOperationQueue.mainQueue) { note ->
            (note?.`object` as? UIWindowScene)?.let { overlays.remove(it)?.remove() }
        }
    }

    private fun attach(scene: UIWindowScene, environment: String) {
        overlays.getOrPut(scene) { SceneOverlay(scene, environment) }.place()
    }
}

private const val SIZE = 56.0

/** Spike only: which accessibility experiment runs, from the launch arguments. */
private val variant = (NSProcessInfo.processInfo.arguments.lastOrNull { "$it".startsWith("-variant=") } as? String)?.substringAfter("=") ?: "plain"

/** "bare" is the button that worked; "bare+x" adds back one thing, and anything else has them all. */
private fun on(feature: String) = !variant.startsWith("bare") || variant.contains("+$feature")

private fun log(message: String) = NSLog("InspectraSpike: ${message.replace("%", "%%")}")

private class SceneOverlay(private val scene: UIWindowScene, environment: String) {
    private var position = BubblePosition()
    private var panel: UIWindow? = null
    private var grab = 0.0 to 0.0
    private var hostWindow: UIWindow? = null
    private val bubble: UIWindow = (if (on("window")) BubbleWindow(scene) else UIWindow(windowScene = scene)).apply {
        windowLevel = UIWindowLevelAlert + 1
        rootViewController = BubbleController(environment, onTap = { open() }, onDrag = { drag(it) }, onResize = { place() })
    }

    /** Small before it is shown: a window that starts at the scene's full size keeps that size for accessibility. */
    init {
        if (on("small")) place()
        bubble.setHidden(false)
        if (variant == "auto") {
            after(12.0) { open() }
            after(15.0) { close() }
            after(16.0) { log("auto done: presented=${topmost()}") }
        }
    }

    /** The scene's safe area, from the host's window: the button's own window is too small to have one. */
    private fun <R> inArea(block: (left: Float, top: Float, right: Float, bottom: Float) -> R): R {
        val host = scene.windows.filterIsInstance<UIWindow>().firstOrNull { it != bubble && it != panel }
        val (width, height) = scene.coordinateSpace.bounds.useContents { size.width to size.height }
        val keyboard = IosOverlay.keyboardTop ?: height
        return if (host == null) block(0f, 0f, width.toFloat(), minOf(height, keyboard).toFloat()) else host.safeAreaInsets.useContents {
            block(left.toFloat(), top.toFloat(), (width - right).toFloat(), minOf(height - bottom, keyboard).toFloat())
        }
    }

    fun place(): Unit = inArea { left, top, right, bottom ->
        val size = SIZE.toFloat()
        bubble.setFrame(CGRectMake(position.x(left, right, size).toDouble(), position.y(top, bottom, size).toDouble(), SIZE, SIZE))
        log("placed ${bubble.frame.useContents { "${origin.x},${origin.y} ${this.size.width}" }} hidden=${bubble.isHidden()} in $left,$top,$right,$bottom")
    }

    private fun drag(pan: UIPanGestureRecognizer) {
        // In the scene, not in the button's window: that one moves with the finger.
        val inWindow = pan.locationInView(bubble)
        if (pan.state == UIGestureRecognizerStateBegan) grab = inWindow.useContents { x to y }
        val (x, y) = bubble.convertPoint(inWindow, toCoordinateSpace = scene.coordinateSpace).useContents { x - grab.first to y - grab.second }
        bubble.setFrame(CGRectMake(x, y, SIZE, SIZE))
        if (pan.state == UIGestureRecognizerStateEnded || pan.state == UIGestureRecognizerStateCancelled) {
            position = inArea { l, t, r, b -> BubblePosition.from(x.toFloat(), y.toFloat(), SIZE.toFloat(), l, t, r, b) }
            place()
        }
    }

    private fun after(seconds: Double, block: () -> Unit) {
        NSTimer.scheduledTimerWithTimeInterval(seconds, repeats = false) { block() }
    }

    /** What the host's window shows on top, wherever in the tree it was presented from. */
    private fun topmost(): List<String> = scene.windows.filterIsInstance<UIWindow>().map { window ->
        fun find(controller: UIViewController?): UIViewController? = controller?.presentedViewController
            ?: controller?.childViewControllers?.firstNotNullOfOrNull { find(it as? UIViewController) }
        find(window.rootViewController)?.toString() ?: "-"
    }

    private fun presented() = topmost()

    private fun open() {
        log("opening: presented=${presented()}")
        hostWindow = scene.keyWindow
        bubble.setHidden(true)
        panel = UIWindow(windowScene = scene).apply {
            windowLevel = UIWindowLevelAlert + 1
            rootViewController = ComposeUIViewController(
                // A SwiftUI host has no reason to set CADisableMinimumFrameDurationOnPhone; Compose would crash it.
                configure = { enforceStrictPlistSanityCheck = false },
            ) { Panel(onClose = { close() }) }
            if (variant == "nokey") setHidden(false) else makeKeyAndVisible()
        }
        log("open: variant=$variant presented=${presented()}")
    }

    private fun close() {
        panel?.setHidden(true)
        panel?.rootViewController = null
        panel = null
        log("closing: presented=${presented()}")
        hostWindow?.makeKeyWindow()
        hostWindow = null
        bubble.setHidden(false)
        place()
    }

    fun remove() {
        panel?.setHidden(true)
        panel = null
        bubble.setHidden(true)
        bubble.rootViewController = null
    }
}

/** Pressing the button must not take the keyboard focus from the host's window. */
private class BubbleWindow(scene: UIWindowScene) : UIWindow(windowScene = scene) {
    override fun canBecomeKeyWindow() = variant.contains("keyable")
}

private class BubbleController(
    private val environment: String,
    private val onTap: () -> Unit,
    private val onDrag: (UIPanGestureRecognizer) -> Unit,
    private val onResize: () -> Unit,
) : UIViewController(nibName = null, bundle = null) {
    override fun viewDidLoad() {
        super.viewDidLoad()
        // A real control: a label with a button's traits can't be pressed through accessibility (VoiceOver, UI tests).
        val button = UIButton.buttonWithType(UIButtonTypeCustom)
        button.setFrame(CGRectMake(0.0, 0.0, SIZE, SIZE))
        button.setTitle(environment, UIControlStateNormal)
        if (on("color")) button.setTitleColor(UIColor.blackColor, UIControlStateNormal)
        button.backgroundColor = UIColor.orangeColor
        if (on("corner")) button.layer.cornerRadius = SIZE / 2
        button.accessibilityLabel = "Inspectra $environment"
        button.addTarget(this, NSSelectorFromString("tapped"), UIControlEventTouchUpInside)
        if (variant.contains("events")) {
            button.addTarget(this, NSSelectorFromString("down:event:"), UIControlEventTouchDown)
            button.addTarget(this, NSSelectorFromString("moved:event:"), UIControlEventTouchDragInside or UIControlEventTouchDragOutside)
            button.addTarget(this, NSSelectorFromString("released:event:"), UIControlEventTouchUpInside or UIControlEventTouchUpOutside or UIControlEventTouchCancel)
        } else if (on("pan")) {
            button.addGestureRecognizer(UIPanGestureRecognizer(this, NSSelectorFromString("panned:")))
        }
        view.addSubview(button)
    }

    private var wasDragged = false

    @ObjCAction fun tapped() { if (!wasDragged) onTap() }

    @ObjCAction fun down(sender: UIButton, event: UIEvent) { wasDragged = false }

    @ObjCAction fun moved(sender: UIButton, event: UIEvent) { wasDragged = true }

    @ObjCAction fun released(sender: UIButton, event: UIEvent) { log("released dragged=$wasDragged") }

    @ObjCAction fun panned(pan: UIPanGestureRecognizer) = onDrag(pan)

    override fun viewWillTransitionToSize(size: CValue<CGSize>, withTransitionCoordinator: UIViewControllerTransitionCoordinatorProtocol) {
        super.viewWillTransitionToSize(size, withTransitionCoordinator)
        log("viewWillTransitionToSize")
        withTransitionCoordinator.animateAlongsideTransition(null) { onResize() }
    }
}
