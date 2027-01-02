@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.muhrafitriandi.inspectra

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSize
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSString
import platform.Foundation.create
import platform.UIKit.NSFontAttributeName
import platform.UIKit.NSForegroundColorAttributeName
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIBezierPath
import platform.UIKit.UIButton
import platform.UIKit.UIButtonTypeCustom
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIControlStateNormal
import platform.UIKit.UIFont
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UILabel
import platform.UIKit.UIPanGestureRecognizer
import platform.UIKit.UIViewController
import platform.UIKit.UIViewControllerTransitionCoordinatorProtocol
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.accessibilityLabel
import platform.UIKit.drawAtPoint
import platform.UIKit.sizeWithAttributes

internal const val BUTTON_SIZE: Double = ButtonLook.SIZE.toDouble()

/** Pressing the button must not take the keyboard focus from the app. */
internal class ButtonWindow(scene: UIWindowScene) : UIWindow(windowScene = scene) {
    override fun canBecomeKeyWindow(): Boolean = false
}

internal class ButtonController(
    private val onTap: () -> Unit,
    private val onDrag: (UIPanGestureRecognizer) -> Unit,
    private val onResize: () -> Unit,
) : UIViewController(nibName = null, bundle = null) {
    private val button = UIButton.buttonWithType(UIButtonTypeCustom)

    fun show(state: ButtonState) {
        // An image, not a corner radius: with a corner radius, accessibility can't press the button (docs/adr/0003-ios-button.md).
        button.setBackgroundImage(draw(state), UIControlStateNormal)
        button.accessibilityLabel = state.description
    }

    override fun viewDidLoad() {
        super.viewDidLoad()
        button.setFrame(CGRectMake(0.0, 0.0, BUTTON_SIZE, BUTTON_SIZE))
        show(ButtonState())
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

    private fun draw(state: ButtonState) = UIGraphicsImageRenderer(size = CGSizeMake(BUTTON_SIZE, BUTTON_SIZE)).imageWithActions { _ ->
        val edge = ButtonLook.EDGE.toDouble()
        val middle = BUTTON_SIZE / 2
        fillRound(edge, edge, BUTTON_SIZE - 2 * edge, BUTTON_SIZE - 2 * edge, ButtonLook.CORNER.toDouble(), ButtonLook.INK)
        ButtonLook.Lines.forEach { (y, length) ->
            fillRound(middle - ButtonLook.LINE / 2, middle + y - 1, length.toDouble(), 2.0, 1.0, color = 0xFFFFFFFF.toInt())
        }
        val label = ButtonLook.LABEL.toDouble()
        state.badge?.let { drawLabel(it, right = BUTTON_SIZE, top = 0.0, ButtonLook.PROBLEMS, corner = label / 2) }
        state.note?.let { drawLabel(it, right = null, top = BUTTON_SIZE - label, ButtonLook.NOTE, corner = 5.0) }
    }

    /** @param right null for the middle. */
    private fun drawLabel(
        text: String,
        right: Double?,
        top: Double,
        color: Int,
        corner: Double,
    ) {
        val height = ButtonLook.LABEL.toDouble()
        val letters = NSString.create(string = text)
        val look = mapOf<Any?, Any?>(NSFontAttributeName to UIFont.boldSystemFontOfSize(12.0), NSForegroundColorAttributeName to UIColor.whiteColor)
        val (textWidth, textHeight) = letters.sizeWithAttributes(look).useContents { width to this.height }
        val width = maxOf(height, textWidth + 10)
        val left = (right ?: ((BUTTON_SIZE + width) / 2)) - width
        fillRound(left, top, width, height, corner, color)
        letters.drawAtPoint(CGPointMake(left + (width - textWidth) / 2, top + (height - textHeight) / 2), withAttributes = look)
    }

    private fun fillRound(
        x: Double,
        y: Double,
        width: Double,
        height: Double,
        corner: Double,
        color: Int,
    ) {
        uiColor(color).setFill()
        UIBezierPath.bezierPathWithRoundedRect(CGRectMake(x, y, width, height), cornerRadius = corner).fill()
    }
}

/** Says what dropping the button here does. In a window of its own, only while someone drags. */
internal class HideTargetWindow(scene: UIWindowScene) : UIWindow(windowScene = scene) {
    private val label = UILabel().apply {
        text = HIDE_TARGET
        textColor = UIColor.whiteColor
        textAlignment = NSTextAlignmentCenter
        font = UIFont.boldSystemFontOfSize(14.0)
    }

    var isHit: Boolean = false
        set(value) {
            field = value
            label.backgroundColor = if (value) uiColor(ButtonLook.PROBLEMS) else uiColor(0xDD15181C.toInt())
        }

    init {
        setUserInteractionEnabled(false)
        isHit = false
        label.layer.cornerRadius = TARGET_HEIGHT / 2
        label.layer.masksToBounds = true
        label.layer.borderWidth = 2.0
        label.layer.borderColor = UIColor.whiteColor.CGColor
        val root = UIViewController(nibName = null, bundle = null)
        root.view.addSubview(label)
        rootViewController = root
    }

    override fun canBecomeKeyWindow(): Boolean = false

    fun place(area: ButtonArea) {
        val width = minOf(300.0, area.right - area.left - 32.0)
        setFrame(CGRectMake((area.left + area.right - width) / 2, area.bottom - 24 - TARGET_HEIGHT, width, TARGET_HEIGHT))
        label.setFrame(CGRectMake(0.0, 0.0, width, TARGET_HEIGHT))
    }
}

private const val TARGET_HEIGHT = 48.0

private fun uiColor(argb: Int): UIColor {
    fun part(shift: Int) = ((argb shr shift) and 0xFF) / 255.0
    return UIColor(red = part(16), green = part(8), blue = part(0), alpha = part(24))
}
