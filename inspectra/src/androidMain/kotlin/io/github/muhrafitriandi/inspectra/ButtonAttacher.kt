package io.github.muhrafitriandi.inspectra

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.ViewGroup
import java.lang.ref.WeakReference

/**
 * Puts the button into every activity's own window: no permission, and nothing to add to the app's screens. It does nothing until
 * Inspectra has started.
 */
internal class ButtonAttacher(val application: Application) : Application.ActivityLifecycleCallbacks {
    private val store = ButtonPositionStore(application)
    private var resumed: WeakReference<Activity>? = null

    /** For a start that comes after the first screen, such as when the app creates its HTTP client late. */
    fun attach() {
        resumed?.get()?.let(::attachTo)
    }

    override fun onActivityResumed(activity: Activity) {
        resumed = WeakReference(activity)
        attachTo(activity)
    }

    override fun onActivityPaused(activity: Activity) {
        if (resumed?.get() === activity) resumed = null
    }

    private fun attachTo(activity: Activity) {
        val session = Inspectra.session ?: return
        if (activity is PanelActivity) return
        val window = activity.window.decorView as ViewGroup
        val button = window.findViewWithTag<FloatingButton>(FloatingButton.TAG)
        when {
            !session.showButton -> button?.let(window::removeView)

            button == null -> window.addView(FloatingButton(activity, session, store))

            // Dragged in another activity meanwhile.
            else -> button.place()
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityStarted(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
