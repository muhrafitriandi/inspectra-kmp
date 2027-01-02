package io.github.muhrafitriandi.inspectra

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Log
import io.github.muhrafitriandi.inspectra.core.InspectraEnvironment
import io.github.muhrafitriandi.inspectra.core.InspectraTool

/**
 * Starts the toolbox. Call it once, in `Application.onCreate`.
 *
 * Dialogs are windows of their own and cover the button. For that case, and for when the button is hidden, the app's icon gets an
 * "Inspectra" shortcut (long press, Android 7.1 and later) that opens the panel over the running app.
 *
 * @param allowInProduction tools that may run although [environment] is production. Without it, only tools that just look do.
 * @param showButton false when the app opens the panel itself, with [Inspectra.open].
 */
public fun Inspectra.start(
    application: Application,
    environment: InspectraEnvironment,
    tools: List<InspectraTool>,
    allowInProduction: Set<InspectraTool> = emptySet(),
    showButton: Boolean = true,
) {
    val session = Session(environment, tools, allowInProduction, showButton, open = { application.startActivity(panelIntent(application)) })
    start(session)
    session.startTools { AndroidToolStorage(application, it) }
    application.registerActivityLifecycleCallbacks(ButtonAttacher(session, ButtonPositionStore(application)))
    addShortcut(application)
}

/** In the app's own task, so that closing the panel returns to the screen it was opened from. */
private fun panelIntent(context: Context) = Intent(Intent.ACTION_VIEW)
    .setClass(context, PanelActivity::class.java)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

private fun addShortcut(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
    val manager = context.getSystemService(ShortcutManager::class.java) ?: return
    val shortcut = ShortcutInfo.Builder(context, "inspectra")
        .setShortLabel("Inspectra")
        .setIcon(Icon.createWithResource(context, android.R.drawable.ic_menu_manage))
        .setIntent(panelIntent(context))
        .build()
    try {
        manager.addDynamicShortcuts(listOf(shortcut))
    } catch (e: IllegalArgumentException) {
        // The app uses up all the shortcuts a launcher allows. The button still works.
        Log.w("Inspectra", "No room for the Inspectra shortcut", e)
    } catch (e: IllegalStateException) {
        // The device is still locked after a restart.
        Log.w("Inspectra", "Can't add the Inspectra shortcut now", e)
    }
}
