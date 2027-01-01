package io.github.muhrafitriandi.inspectra

import platform.Foundation.NSUserDefaults

/** Keeps the button's position between runs. */
internal class ButtonPositionStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    var position: ButtonPosition = ButtonPosition.restore(
        onRight = defaults.boolForKey(ON_RIGHT),
        fraction = if (defaults.objectForKey(FRACTION) != null) defaults.floatForKey(FRACTION) else null,
    )
        set(value) {
            field = value
            defaults.setBool(value.onRight, ON_RIGHT)
            defaults.setFloat(value.fraction, FRACTION)
        }

    private companion object {
        const val ON_RIGHT = "inspectra.button.onRight"
        const val FRACTION = "inspectra.button.fraction"
    }
}
