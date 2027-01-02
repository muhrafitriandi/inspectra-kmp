package io.github.muhrafitriandi.inspectra

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.muhrafitriandi.inspectra.core.InspectraTool
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import kotlinx.coroutines.MainScope
import kotlin.concurrent.thread

/**
 * Dialogs are windows of their own and cover the button. For that case, and for when the button is hidden, the app's icon gets an
 * "Inspectra" shortcut (long press, Android 7.1 and later) that opens the panel over the running app.
 */
@InternalInspectraApi
public actual fun Inspectra.start(tools: List<InspectraTool>): Boolean {
    val button = InspectraProvider.button ?: return false
    val application = button.application
    val switch = ButtonSwitch(button.store.isOff, MainScope(), keepOff = { button.store.isOff = it })
    val session = Session(tools, appLabel(application), phoneLabel(), switch, open = { application.startActivity(panelIntent(application)) })
    if (begin(session)) {
        // What was shared has long arrived. Not on the main thread, which starts the app.
        thread { sharedFolder(application).deleteRecursively() }
        onMainThread {
            session.startTools { AndroidToolStorage(application, it) }
            switch.canBeOff = addShortcut(application)
            // Turned off in a version that had the shortcut.
            if (!switch.canBeOff) switch.choose(ButtonChoice.Shown)
            button.watch(session)
        }
    }
    return true
}

private fun onMainThread(action: () -> Unit) {
    if (Looper.myLooper() == Looper.getMainLooper()) action() else Handler(Looper.getMainLooper()).post(action)
}

/** In the app's own task, so that closing the panel returns to the screen it was opened from. */
private fun panelIntent(context: Context) = Intent(Intent.ACTION_VIEW)
    .setClass(context, PanelActivity::class.java)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

/** Such as "Google Pixel 8, Android 16". */
private fun phoneLabel() = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"

/** Such as "Kopi Kita 4.12.0". */
private fun appLabel(context: Context): String {
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
    return listOfNotNull(context.applicationInfo.loadLabel(context.packageManager), version).joinToString(" ")
}

/** Whether the app's icon has the shortcut now. */
private fun addShortcut(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return false
    val manager = context.getSystemService(ShortcutManager::class.java) ?: return false
    val shortcut = ShortcutInfo.Builder(context, "inspectra")
        .setShortLabel("Inspectra")
        .setIcon(Icon.createWithResource(context, android.R.drawable.ic_menu_manage))
        .setIntent(panelIntent(context))
        .build()
    return try {
        manager.addDynamicShortcuts(listOf(shortcut))
    } catch (e: IllegalArgumentException) {
        // The app uses up all the shortcuts a launcher allows. The button still works.
        Log.w("Inspectra", "No room for the Inspectra shortcut", e)
        false
    } catch (e: IllegalStateException) {
        // The device is still locked after a restart.
        Log.w("Inspectra", "Can't add the Inspectra shortcut now", e)
        false
    }
}
