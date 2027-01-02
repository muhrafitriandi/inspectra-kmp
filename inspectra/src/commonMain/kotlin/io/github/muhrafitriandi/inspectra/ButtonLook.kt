package io.github.muhrafitriandi.inspectra

/** What the button looks like, in dp or points. Each platform draws it with its own means. */
internal object ButtonLook {
    /** With the room that the badge and the note need around the dark square. */
    const val SIZE = 66f

    /** From the edge of the button to the dark square. */
    const val EDGE = 7f

    /** From the edge of the screen to the button. */
    const val GAP = 3f
    const val CORNER = 14f

    /** The longest of the three lines. */
    const val LINE = 13.3f
    const val STROKE = 1.5f

    /** Each line's place from the middle, and its length. */
    val Lines: List<Pair<Float, Float>> = listOf(-4.2f to LINE, 0f to 8.3f, 4.2f to 10.8f)

    const val INK: Int = 0xFF15181C.toInt()

    /** How fast it goes to its side when it is dropped. */
    const val SETTLE_MILLIS = 180L
}

/** The two texts that the button can carry. */
internal enum class ButtonLabel(
    val height: Float,
    val corner: Float,
    /** From the text to the edge of the label. */
    val inset: Float,
    val top: Float,
    /** Null for the middle. */
    val right: Float?,
    val color: Int,
) {
    Badge(height = 20f, corner = 10f, inset = 4f, top = 2f, right = ButtonLook.SIZE - 2, color = 0xFFC4142F.toInt()),
    Note(height = 18f, corner = 6f, inset = 6f, top = ButtonLook.SIZE - 18, right = null, color = 0xFF5B3A8C.toInt()),
    ;

    companion object {
        const val TEXT = 13f
    }
}

/** Where the button can be dropped to hide it. */
internal object HideTargetLook {
    /** Of the screen. */
    const val SHARE = .18f
    const val CORNER = 24f
    const val STROKE = 2f
    const val DASH = 6f
    const val TEXT = 14f
    const val INSET_X = 18f
    const val INSET_Y = 12f
    const val GROUND: Int = 0xAA000000.toInt()
    const val HIT: Int = 0xFF9A1630.toInt()
}
