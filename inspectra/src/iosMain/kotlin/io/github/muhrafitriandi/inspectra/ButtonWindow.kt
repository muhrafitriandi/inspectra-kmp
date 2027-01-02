@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.muhrafitriandi.inspectra

import androidx.compose.ui.graphics.Color
import io.github.muhrafitriandi.inspectra.core.InspectraEnvironment
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSize
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSSelectorFromString
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIBezierPath
import platform.UIKit.UIButton
import platform.UIKit.UIButtonTypeCustom
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIControlStateNormal
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIPanGestureRecognizer
import platform.UIKit.UIViewController
import platform.UIKit.UIViewControllerTransitionCoordinatorProtocol
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.accessibilityLabel

internal const val BUTTON_SIZE: Double = 56.0

/** Pressing the button must not take the keyboard focus from the app. */
internal class ButtonWindow(scene: UIWindowScene) : UIWindow(windowScene = scene) {
    override fun canBecomeKeyWindow(): Boolean = false
}

internal class ButtonController(
    private val environment: InspectraEnvironment,
    private val onTap: () -> Unit,
    private val onDrag: (UIPanGestureRecognizer) -> Unit,
    private val onResize: () -> Unit,
) : UIViewController(nibName = null, bundle = null) {
    private val button = UIButton.buttonWithType(UIButtonTypeCustom)

    fun show(note: String?) {
        button.setTitle(environment.buttonText(note), UIControlStateNormal)
        button.accessibilityLabel = environment.buttonDescription(note)
    }

    override fun viewDidLoad() {
        super.viewDidLoad()
        button.setFrame(CGRectMake(0.0, 0.0, BUTTON_SIZE, BUTTON_SIZE))
        // An image, not a corner radius: with a corner radius, accessibility can't press the button (docs/adr/0003-ios-button.md).
        button.setBackgroundImage(circle(environment.color.copy(alpha = 1f).toUIColor()), UIControlStateNormal)
        button.setTitleColor(environment.textColor.toUIColor(), UIControlStateNormal)
        button.titleLabel?.apply {
            textAlignment = NSTextAlignmentCenter
            numberOfLines = 2
            adjustsFontSizeToFitWidth = true
            minimumScaleFactor = 0.5
        }
        show(note = null)
        button.addTarget(this, NSSelectorFromString("tapped"), UIControlEventTouchUpInside)
        button.addGestureRecognizer(UIPanGestureRecognizer(this, NSSelectorFromString("panned:")))
        view.addSubview(button)
    }

    @ObjCAction
    fun tapped(): Unit = onTap()

    @ObjCAction
    fun panned(pan: UIPanGestureRecognizer): Unit = onDrag(pan)

    /** The scene turned. */
    override fun viewWillTransitionToSize(size: CValue<CGSize>, withTransitionCoordinator: UIViewControllerTransitionCoordinatorProtocol) {
        super.viewWillTransitionToSize(size, withTransitionCoordinator)
        withTransitionCoordinator.animateAlongsideTransition(null) { onResize() }
    }

    private fun circle(color: UIColor) = UIGraphicsImageRenderer(size = CGSizeMake(BUTTON_SIZE, BUTTON_SIZE)).imageWithActions { _ ->
        color.setFill()
        UIBezierPath.bezierPathWithOvalInRect(CGRectMake(0.0, 0.0, BUTTON_SIZE, BUTTON_SIZE)).fill()
    }
}

private fun Color.toUIColor() = UIColor(red = red.toDouble(), green = green.toDouble(), blue = blue.toDouble(), alpha = alpha.toDouble())
