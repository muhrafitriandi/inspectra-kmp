package dev.inspectra.spike

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.abs

/** Puts the button into every activity's own window: no permission, and nothing in the host's UI code. */
object AndroidOverlay : Application.ActivityLifecycleCallbacks {
    private var label = ""
    internal var position = BubblePosition()

    fun install(application: Application, environment: String) {
        label = environment
        application.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityResumed(activity: Activity) {
        if (activity is PanelActivity) return
        val decor = activity.window.decorView as ViewGroup
        val bubble = decor.findViewWithTag<View>(TAG) ?: BubbleView(activity, label).also { decor.addView(it) }
        bubble.requestLayout()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit

    internal const val TAG = "inspectra.bubble"
}

/** A plain view, not Compose: a ComposeView needs owners that a non-androidx activity doesn't have. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
private class BubbleView(private val activity: Activity, label: String) : TextView(activity) {
    private val sizePx = (56 * resources.displayMetrics.density).toInt()
    private val slop = ViewConfiguration.get(activity).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var startX = 0f
    private var startY = 0f
    private var dragging = false

    init {
        tag = AndroidOverlay.TAG
        text = label
        contentDescription = "Inspectra $label"
        gravity = Gravity.CENTER
        setTextColor(Color.BLACK)
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.rgb(255, 152, 0)) }
        elevation = 12 * resources.displayMetrics.density
        layoutParams = FrameLayout.LayoutParams(sizePx, sizePx)
        setOnClickListener { activity.startActivity(Intent(activity, PanelActivity::class.java)) }
    }

    private class Area(val left: Float, val top: Float, val right: Float, val bottom: Float)

    private fun area(): Area {
        val parent = parent as View
        val bars = ViewCompat.getRootWindowInsets(this)
            ?.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
        return Area(
            (bars?.left ?: 0).toFloat(), (bars?.top ?: 0).toFloat(),
            parent.width - (bars?.right ?: 0).toFloat(), parent.height - (bars?.bottom ?: 0).toFloat(),
        )
    }

    private fun place() {
        val a = area()
        x = AndroidOverlay.position.x(a.left, a.right, sizePx.toFloat())
        y = AndroidOverlay.position.y(a.top, a.bottom, sizePx.toFloat())
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        (parent as View).addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> if (!dragging && isAttachedToWindow) place() }
        post { if (isAttachedToWindow) place() }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = event.rawX; downY = event.rawY; startX = x; startY = y; dragging = false }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                if (dragging) { x = startX + dx; y = startY + dy }
            }
            MotionEvent.ACTION_UP -> if (dragging) {
                val a = area()
                AndroidOverlay.position = BubblePosition.from(x, y, sizePx.toFloat(), a.left, a.top, a.right, a.bottom)
                dragging = false
                place()
            } else {
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> { dragging = false; place() }
        }
        return true
    }
}

class PanelActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Panel(onClose = ::finish) }
    }
}
