package io.github.muhrafitriandi.inspectra

/** The space the button may use, in the same unit as its size: inside the safe area and above the keyboard. */
internal data class ButtonArea(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/** Where the button is, whatever the screen's size: on which side, and how far down (0 to 1). */
internal data class ButtonPosition(
    val onRight: Boolean = true,
    val fraction: Float = 0.52f,
) {
    fun x(area: ButtonArea, size: Float): Float = if (onRight) area.right - size else area.left

    fun y(area: ButtonArea, size: Float): Float = area.top + (area.bottom - area.top - size).coerceAtLeast(0f) * fraction

    companion object {
        /** The place on the nearest side for a button dropped with its top left corner at [x], [y]. */
        fun nearest(
            x: Float,
            y: Float,
            size: Float,
            area: ButtonArea,
        ): ButtonPosition {
            val room = area.bottom - area.top - size
            return ButtonPosition(
                onRight = x + size / 2 > (area.left + area.right) / 2,
                fraction = if (room > 0) ((y - area.top) / room).coerceIn(0f, 1f) else 0f,
            )
        }

        /** What the device has kept, or the default when there is nothing, or nothing usable. */
        fun restore(onRight: Boolean, fraction: Float?): ButtonPosition = if (fraction != null && fraction in 0f..1f) ButtonPosition(onRight, fraction) else ButtonPosition()
    }
}
