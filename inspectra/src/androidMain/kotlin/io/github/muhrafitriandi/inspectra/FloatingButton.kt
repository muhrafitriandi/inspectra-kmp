package io.github.muhrafitriandi.inspectra

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * A plain view: a ComposeView needs owners that an activity without androidx doesn't have. It draws everything itself, because the
 * badge and the note reach over the edge of the dark square.
 */
@SuppressLint("ViewConstructor")
internal class FloatingButton(
    activity: Activity,
    private val session: Session,
    private val store: ButtonStore,
) : View(activity) {
    private val sizePx = dp(ButtonLook.SIZE).toInt()
    private val slop = ViewConfiguration.get(activity).scaledTouchSlop
    private val relayout = OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
    private var downX = 0f
    private var downY = 0f
    private var startX = 0f
    private var startY = 0f
    private var dragging = false

    /** On the way to its side after someone let it go. */
    private var isSettling = false
    private var target: HideTarget? = null

    private var watching: Job? = null
    private var state = ButtonState()

    private val edge = dp(ButtonLook.EDGE)
    private val square = RectF(edge, edge, sizePx - edge, sizePx - edge)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = dp(ButtonLook.STROKE)
        strokeCap = Paint.Cap.ROUND
    }
    private val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(ButtonLabel.TEXT)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    init {
        tag = TAG
        contentDescription = state.description
        elevation = dp(6f)
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(Rect().also(square::round), dp(ButtonLook.CORNER))
        }
        layoutParams = FrameLayout.LayoutParams(sizePx, sizePx)
        setOnClickListener { Inspectra.open() }
        // The keyboard changes the insets, not the layout, in an edge-to-edge activity.
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            post(::place)
            insets
        }
    }

    override fun getAccessibilityClassName(): CharSequence = Button::class.java.name

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        (parent as View).addOnLayoutChangeListener(relayout)
        post(::place)
        watching = MainScope().launch {
            session.buttonState.collect {
                state = it
                contentDescription = it.description
                invalidate()
            }
        }
    }

    override fun onDetachedFromWindow() {
        watching?.cancel()
        stopSettling()
        showTarget(false)
        (parent as? View)?.removeOnLayoutChangeListener(relayout)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        fill.color = ButtonLook.INK
        canvas.drawRoundRect(square, dp(ButtonLook.CORNER), dp(ButtonLook.CORNER), fill)
        ButtonLook.Lines.forEach { (y, length) ->
            val start = sizePx / 2f - dp(ButtonLook.LINE / 2)
            canvas.drawLine(start, sizePx / 2f + dp(y), start + dp(length), sizePx / 2f + dp(y), line)
        }
        state.badge?.let { drawLabel(canvas, it, ButtonLabel.Badge) }
        state.note?.let { drawLabel(canvas, it, ButtonLabel.Note) }
    }

    private fun drawLabel(
        canvas: Canvas,
        text: String,
        label: ButtonLabel,
    ) {
        val height = dp(label.height)
        val width = maxOf(height, letters.measureText(text) + 2 * dp(label.inset))
        val left = (label.right?.let(::dp) ?: ((sizePx + width) / 2)) - width
        val top = dp(label.top)
        fill.color = label.color
        canvas.drawRoundRect(left, top, left + width, top + height, dp(label.corner), dp(label.corner), fill)
        canvas.drawText(text, left + width / 2, top + height / 2 - (letters.ascent() + letters.descent()) / 2, letters)
    }

    fun place() {
        if (dragging || !isAttachedToWindow) return
        val area = area()
        val toX = store.position.x(area, sizePx.toFloat())
        val toY = store.position.y(area, sizePx.toFloat())
        if (isSettling) {
            animate().x(toX).y(toY).setDuration(ButtonLook.SETTLE_MILLIS).setInterpolator(DecelerateInterpolator()).withEndAction { isSettling = false }
        } else {
            x = toX
            y = toY
        }
    }

    private fun stopSettling() {
        isSettling = false
        animate().cancel()
    }

    private fun area(): ButtonArea {
        val window = parent as View
        val insets = ViewCompat.getRootWindowInsets(this)
            ?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
        return ButtonArea(
            left = (insets?.left ?: 0) + dp(ButtonLook.GAP),
            top = (insets?.top ?: 0).toFloat(),
            right = window.width - (insets?.right ?: 0) - dp(ButtonLook.GAP),
            bottom = window.height - (insets?.bottom ?: 0).toFloat(),
        )
    }

    // A tap ends in performClick, as accessibility services expect.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stopSettling()
                downX = event.rawX
                downY = event.rawY
                startX = x
                startY = y
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!dragging && (abs(dx) > slop || abs(dy) > slop)) {
                    dragging = true
                    showTarget(true)
                }
                if (dragging) {
                    x = startX + dx
                    y = startY + dy
                    target?.isHit = area().hides(x, y, sizePx.toFloat())
                }
            }

            MotionEvent.ACTION_UP -> if (dragging) {
                val area = area()
                val hides = area.hides(x, y, sizePx.toFloat())
                // Hidden or not, it comes back where it was before: the middle is no place for it.
                if (!hides) store.position = ButtonPosition.nearest(x, y, sizePx.toFloat(), area)
                endTouch(settles = !hides)
                if (hides) session.button.choose(ButtonChoice.HiddenUntilReopened)
            } else {
                endTouch()
                performClick()
            }

            MotionEvent.ACTION_CANCEL -> endTouch()
        }
        return true
    }

    private fun endTouch(settles: Boolean = false) {
        dragging = false
        isSettling = settles
        showTarget(false)
        place()
    }

    private fun showTarget(isShown: Boolean) {
        val window = parent as? ViewGroup ?: return
        target?.let(window::removeView)
        target = if (isShown) HideTarget(context as Activity, window.height, bottom = window.height - area().bottom.toInt()).also(window::addView) else null
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    companion object {
        const val TAG = "io.github.muhrafitriandi.inspectra.button"
    }
}

/** Says what dropping the button here does. */
@SuppressLint("ViewConstructor", "SetTextI18n")
private class HideTarget(
    activity: Activity,
    windowHeight: Int,
    /** What the system or the keyboard covers. */
    bottom: Int,
) : FrameLayout(activity) {
    private val density = resources.displayMetrics.density
    private val ground = GradientDrawable().apply { cornerRadius = HideTargetLook.CORNER * density }

    var isHit: Boolean = false
        set(value) {
            field = value
            ground.setColor(if (value) HideTargetLook.HIT else HideTargetLook.GROUND)
            val dash = if (value) 0f else HideTargetLook.DASH * density
            ground.setStroke((HideTargetLook.STROKE * density).toInt(), Color.WHITE, dash, dash)
        }

    init {
        isHit = false
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.TRANSPARENT, HideTargetLook.GROUND))
        setPadding(0, 0, 0, bottom)
        val label = TextView(activity).apply {
            text = HIDE_TARGET
            background = ground
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, HideTargetLook.TEXT)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            val (x, y) = ((HideTargetLook.INSET_X + HideTargetLook.STROKE) * density).toInt() to ((HideTargetLook.INSET_Y + HideTargetLook.STROKE) * density).toInt()
            setPadding(x, y, x, y)
        }
        addView(label, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        // Below the button, which the finger holds over it. Without a shadow of its own.
        elevation = 5 * density
        outlineProvider = null
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, (windowHeight * HideTargetLook.SHARE).toInt() + bottom, Gravity.BOTTOM)
    }
}
