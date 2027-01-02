package io.github.muhrafitriandi.inspectra

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.TextViewCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/** A plain view: a ComposeView needs owners that an activity without androidx doesn't have. */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
internal class FloatingButton(
    activity: Activity,
    private val session: Session,
    private val store: ButtonPositionStore,
) : TextView(activity) {
    private val sizePx = dp(56f)
    private val slop = ViewConfiguration.get(activity).scaledTouchSlop
    private val relayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
    private var downX = 0f
    private var downY = 0f
    private var startX = 0f
    private var startY = 0f
    private var dragging = false

    private var notes: Job? = null

    init {
        val environment = session.environment
        tag = TAG
        show(note = null)
        gravity = Gravity.CENTER
        maxLines = 2
        setPadding(dp(6f), 0, dp(6f), 0)
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 8, 14, 1, TypedValue.COMPLEX_UNIT_DIP)
        setTextColor(environment.textColor.toArgb())
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(environment.color.copy(alpha = 1f).toArgb())
        }
        elevation = dp(12f).toFloat()
        layoutParams = FrameLayout.LayoutParams(sizePx, sizePx)
        setOnClickListener { Inspectra.open() }
        // The keyboard changes the insets, not the layout, in an edge-to-edge activity.
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            post(::place)
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        (parent as View).addOnLayoutChangeListener(relayout)
        post(::place)
        notes = MainScope().launch { session.buttonNote.collect(::show) }
    }

    override fun onDetachedFromWindow() {
        notes?.cancel()
        (parent as? View)?.removeOnLayoutChangeListener(relayout)
        super.onDetachedFromWindow()
    }

    private fun show(note: String?) {
        text = session.environment.buttonText(note)
        contentDescription = session.environment.buttonDescription(note)
    }

    fun place() {
        if (dragging || !isAttachedToWindow) return
        val area = area()
        x = store.position.x(area, sizePx.toFloat())
        y = store.position.y(area, sizePx.toFloat())
    }

    private fun area(): ButtonArea {
        val window = parent as View
        val insets = ViewCompat.getRootWindowInsets(this)
            ?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
        return ButtonArea(
            left = (insets?.left ?: 0).toFloat(),
            top = (insets?.top ?: 0).toFloat(),
            right = window.width - (insets?.right ?: 0).toFloat(),
            bottom = window.height - (insets?.bottom ?: 0).toFloat(),
        )
    }

    // A tap ends in performClick, as accessibility services expect.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                startX = x
                startY = y
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (abs(dx) > slop || abs(dy) > slop) dragging = true
                if (dragging) {
                    x = startX + dx
                    y = startY + dy
                }
            }

            MotionEvent.ACTION_UP -> if (dragging) {
                store.position = ButtonPosition.nearest(x, y, sizePx.toFloat(), area())
                endTouch()
            } else {
                endTouch()
                performClick()
            }

            MotionEvent.ACTION_CANCEL -> endTouch()
        }
        return true
    }

    private fun endTouch() {
        dragging = false
        place()
    }

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val TAG = "io.github.muhrafitriandi.inspectra.button"
    }
}
