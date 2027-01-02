@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.muhrafitriandi.inspectra

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.useContents
import platform.CoreFoundation.CFRetain
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSize
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.CFBridgingRelease
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSString
import platform.Foundation.create
import platform.QuartzCore.CAGradientLayer
import platform.QuartzCore.CAShapeLayer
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
import platform.UIKit.UIFontWeightSemibold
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
        val edge = ButtonLook.EDGE.toDouble()
        val square = CGRectMake(edge, edge, BUTTON_SIZE - 2 * edge, BUTTON_SIZE - 2 * edge)
        button.layer.shadowPath = UIBezierPath.bezierPathWithRoundedRect(square, cornerRadius = ButtonLook.CORNER.toDouble()).CGPath
        button.layer.shadowOffset = CGSizeMake(0.0, 3.0)
        button.layer.shadowRadius = 6.0
        button.layer.shadowOpacity = .33f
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
        val stroke = ButtonLook.STROKE.toDouble()
        fillRound(edge, edge, BUTTON_SIZE - 2 * edge, BUTTON_SIZE - 2 * edge, ButtonLook.CORNER.toDouble(), ButtonLook.INK)
        ButtonLook.Lines.forEach { (y, length) ->
            fillRound(middle - (ButtonLook.LINE + stroke) / 2, middle + y - stroke / 2, length + stroke, stroke, stroke / 2, color = 0xFFFFFFFF.toInt())
        }
        state.badge?.let { drawLabel(it, ButtonLabel.Badge) }
        state.note?.let { drawLabel(it, ButtonLabel.Note) }
    }

    private fun drawLabel(text: String, label: ButtonLabel) {
        val height = label.height.toDouble()
        val top = label.top.toDouble()
        val letters = NSString.create(string = text)
        val look = mapOf<Any?, Any?>(NSFontAttributeName to UIFont.boldSystemFontOfSize(ButtonLabel.TEXT.toDouble()), NSForegroundColorAttributeName to UIColor.whiteColor)
        val (textWidth, textHeight) = letters.sizeWithAttributes(look).useContents { width to this.height }
        val width = maxOf(height, textWidth + 2 * label.inset)
        val left = (label.right?.toDouble() ?: ((BUTTON_SIZE + width) / 2)) - width
        fillRound(left, top, width, height, label.corner.toDouble(), label.color)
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
        font = UIFont.systemFontOfSize(HideTargetLook.TEXT.toDouble(), weight = UIFontWeightSemibold)
        layer.cornerRadius = HideTargetLook.CORNER.toDouble()
        layer.masksToBounds = true
    }
    private val outline = CAShapeLayer().apply {
        fillColor = null
        strokeColor = UIColor.whiteColor.CGColor
        lineWidth = HideTargetLook.STROKE.toDouble()
    }
    private val shade = CAGradientLayer().apply {
        setColors(listOf(UIColor.clearColor, uiColor(HideTargetLook.GROUND)).map { CFBridgingRelease(CFRetain(it.CGColor)) })
    }

    var isHit: Boolean = false
        set(value) {
            field = value
            label.backgroundColor = uiColor(if (value) HideTargetLook.HIT else HideTargetLook.GROUND)
            outline.lineDashPattern = if (value) null else listOf(HideTargetLook.DASH, HideTargetLook.DASH)
        }

    init {
        setUserInteractionEnabled(false)
        isHit = false
        label.layer.addSublayer(outline)
        val root = UIViewController(nibName = null, bundle = null)
        root.view.layer.addSublayer(shade)
        root.view.addSubview(label)
        rootViewController = root
    }

    override fun canBecomeKeyWindow(): Boolean = false

    /** @param width of the scene, as [height]. */
    fun place(
        area: ButtonArea,
        width: Double,
        height: Double,
    ) {
        val share = height * HideTargetLook.SHARE
        val whole = height - area.bottom + share
        setFrame(CGRectMake(0.0, height - whole, width, whole))
        shade.setFrame(CGRectMake(0.0, 0.0, width, whole))
        val (textWidth, textHeight) = label.intrinsicContentSize.useContents { this.width to this.height }
        val labelWidth = minOf(textWidth + 2 * (HideTargetLook.INSET_X + HideTargetLook.STROKE), width - 32)
        val labelHeight = textHeight + 2 * (HideTargetLook.INSET_Y + HideTargetLook.STROKE)
        label.setFrame(CGRectMake((width - labelWidth) / 2, (share - labelHeight) / 2, labelWidth, labelHeight))
        val half = HideTargetLook.STROKE / 2.0
        val line = CGRectMake(half, half, labelWidth - 2 * half, labelHeight - 2 * half)
        outline.path = UIBezierPath.bezierPathWithRoundedRect(line, cornerRadius = HideTargetLook.CORNER - half).CGPath
    }
}

private fun uiColor(argb: Int): UIColor {
    fun part(shift: Int) = ((argb shr shift) and 0xFF) / 255.0
    return UIColor(red = part(16), green = part(8), blue = part(0), alpha = part(24))
}
