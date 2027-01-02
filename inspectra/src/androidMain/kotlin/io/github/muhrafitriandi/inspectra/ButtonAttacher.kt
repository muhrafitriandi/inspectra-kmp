package io.github.muhrafitriandi.inspectra

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.ViewGroup

/** Puts the button into every activity's own window: no permission, and nothing to add to the app's screens. */
internal class ButtonAttacher(
    private val session: Session,
    private val store: ButtonPositionStore,
) : Application.ActivityLifecycleCallbacks {
    override fun onActivityResumed(activity: Activity) {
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

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
