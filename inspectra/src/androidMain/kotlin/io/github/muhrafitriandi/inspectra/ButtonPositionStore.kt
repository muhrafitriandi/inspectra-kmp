package io.github.muhrafitriandi.inspectra

import android.content.Context
import android.os.StrictMode

/** Keeps the button's position between runs, in a file of its own. */
internal class ButtonPositionStore(private val context: Context) {
    private val preferences by lazy { context.getSharedPreferences("inspectra", Context.MODE_PRIVATE) }

    var position: ButtonPosition = read()
        set(value) {
            field = value
            preferences.edit().putBoolean(ON_RIGHT, value.onRight).putFloat(FRACTION, value.fraction).apply()
        }

    private fun read(): ButtonPosition {
        // Two values, once. An app that punishes disk access on the main thread must not crash because of Inspectra.
        val policy = StrictMode.allowThreadDiskReads()
        return try {
            val fraction = if (preferences.contains(FRACTION)) preferences.getFloat(FRACTION, 0f) else null
            ButtonPosition.restore(preferences.getBoolean(ON_RIGHT, true), fraction)
        } finally {
            StrictMode.setThreadPolicy(policy)
        }
    }

    private companion object {
        const val ON_RIGHT = "button.onRight"
        const val FRACTION = "button.fraction"
    }
}
