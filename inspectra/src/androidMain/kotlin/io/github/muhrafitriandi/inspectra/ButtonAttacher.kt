package io.github.muhrafitriandi.inspectra

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.ViewGroup
import io.github.muhrafitriandi.inspectra.core.InspectraEnvironment

/** Puts the button into every activity's own window: no permission, and nothing to add to the app's screens. */
internal class ButtonAttacher(
    private val environment: InspectraEnvironment,
    private val store: ButtonPositionStore,
) : Application.ActivityLifecycleCallbacks {
    override fun onActivityResumed(activity: Activity) {
        if (activity is PanelActivity) return
        val window = activity.window.decorView as ViewGroup
        val button = window.findViewWithTag<FloatingButton>(FloatingButton.TAG)
        when {
            Inspectra.session?.showButton != true -> button?.let(window::removeView)

            button == null -> window.addView(FloatingButton(activity, environment, store))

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
