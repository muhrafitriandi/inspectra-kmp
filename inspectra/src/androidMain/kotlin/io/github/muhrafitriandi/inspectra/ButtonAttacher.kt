package io.github.muhrafitriandi.inspectra

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.ViewGroup
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/**
 * Puts the button into every activity's own window: no permission, and nothing to add to the app's screens. It does nothing until
 * Inspectra has started.
 */
internal class ButtonAttacher(val application: Application) : Application.ActivityLifecycleCallbacks {
    val store = ButtonStore(application)
    private var resumed: WeakReference<Activity>? = null

    /** Android destroys some of them only seconds after they were closed. */
    private val screens = mutableListOf<Activity>()

    /** From now on. It can come after the first screen, such as when the app creates its HTTP client late. */
    fun watch(session: Session) {
        // For the rest of the app's life, as Inspectra itself.
        MainScope().launch { session.button.choice.collect { resumed?.get()?.let(::attachTo) } }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (activity is PanelActivity) return
        // Android often keeps the process after the app was swiped away. A rotation creates a screen too, but hands it its state.
        if (savedInstanceState == null && screens.all { it.isFinishing }) Inspectra.session?.button?.appOpened()
        screens += activity
    }

    override fun onActivityDestroyed(activity: Activity) {
        screens -= activity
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
            session.button.choice.value != ButtonChoice.Shown -> button?.let(window::removeView)

            button == null -> window.addView(FloatingButton(activity, session, store))

            // Dragged in another activity meanwhile.
            else -> button.place()
        }
    }

    override fun onActivityStarted(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
}
