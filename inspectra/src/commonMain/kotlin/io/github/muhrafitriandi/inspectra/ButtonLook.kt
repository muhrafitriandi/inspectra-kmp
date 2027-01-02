package io.github.muhrafitriandi.inspectra

/** What the button looks like, in dp or points. Each platform draws it with its own means. */
internal object ButtonLook {
    /** With the room that the badge and the note need around the dark square. */
    const val SIZE = 64f

    /** From the edge of the button to the dark square. */
    const val EDGE = 6f
    const val CORNER = 14f
    const val LABEL = 18f

    /** The longest of the three lines. */
    const val LINE = 16f

    /** Each line's place from the middle, and its length. */
    val Lines: List<Pair<Float, Float>> = listOf(-5f to LINE, 0f to 10f, 5f to 13f)

    const val INK: Int = 0xFF15181C.toInt()
    const val PROBLEMS: Int = 0xFFC4142F.toInt()
    const val NOTE: Int = 0xFF5B3A8C.toInt()
}
