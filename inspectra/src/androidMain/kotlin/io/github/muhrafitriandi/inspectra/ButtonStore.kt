package io.github.muhrafitriandi.inspectra

import android.content.Context
import android.os.StrictMode

/** Keeps the button's position, and whether it is off, between runs. In a file of its own. */
internal class ButtonStore(private val context: Context) {
    private val preferences by lazy { context.getSharedPreferences("inspectra", Context.MODE_PRIVATE) }

    var position: ButtonPosition = read {
        val fraction = if (preferences.contains(FRACTION)) preferences.getFloat(FRACTION, 0f) else null
        ButtonPosition.restore(preferences.getBoolean(ON_RIGHT, true), fraction)
    }
        set(value) {
            field = value
            preferences.edit().putBoolean(ON_RIGHT, value.onRight).putFloat(FRACTION, value.fraction).apply()
        }

    var isOff: Boolean = read { preferences.getBoolean(OFF, false) }
        set(value) {
            field = value
            preferences.edit().putBoolean(OFF, value).apply()
        }

    /** A few values, once. An app that punishes disk access on the main thread must not crash because of Inspectra. */
    private fun <T> read(action: () -> T): T {
        val policy = StrictMode.allowThreadDiskReads()
        return try {
            action()
        } finally {
            StrictMode.setThreadPolicy(policy)
        }
    }

    private companion object {
        const val ON_RIGHT = "button.onRight"
        const val FRACTION = "button.fraction"
        const val OFF = "button.off"
    }
}
