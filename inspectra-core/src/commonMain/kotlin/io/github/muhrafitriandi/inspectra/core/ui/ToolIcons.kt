package io.github.muhrafitriandi.inspectra.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi

/** Drawn with one line of the same width. A library of icons would be a large dependency for so few. */
@InternalInspectraApi
public object ToolIcons {
    public val Back: ImageVector = icon("M15 5l-7 7 7 7")
    public val Close: ImageVector = icon("M6 6l12 12M18 6L6 18")
    public val Down: ImageVector = icon("M6 9l6 6 6-6")
    public val Up: ImageVector = icon("M6 15l6-6 6 6")
    public val Forward: ImageVector = icon("M9 6l6 6-6 6")
    public val Search: ImageVector = icon("M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM16 16l5 5")
    public val Copy: ImageVector = icon("M8 8h12v12H8zM16 8V4H4v12h4")
    public val More: ImageVector = icon("M12 5.5v.01M12 12v.01M12 18.5v.01")
    public val Check: ImageVector = icon(CHECK)
    public val Pause: ImageVector = icon("M8 5v14M16 5v14")
    public val Play: ImageVector = icon("M8 5l11 7-11 7z")
    public val Trash: ImageVector = icon("M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13")
    public val Settings: ImageVector = icon("M4 7h9M17 7h3M4 17h3M11 17h9M15 5v4M9 15v4")
    public val Network: ImageVector = icon("M4 8h13l-3-3M20 16H7l3 3")
    public val Again: ImageVector = icon("M5 12a7 7 0 1 1 2 5M5 20v-4h4")
    public val Undo: ImageVector = icon("M9 7L4 12l5 5M4 12h10a5 5 0 0 1 5 5v2")
    public val Group: ImageVector = icon("M3 7V5h7l2 2h9v12H3z")
    public val Save: ImageVector = icon("M6 4h12v16l-6-4-6 4z")
    public val Edit: ImageVector = icon("M4 20l1-4L16 5l3 3L8 19zM14 7l3 3")
    public val Compare: ImageVector = icon("M7 4v16M17 4v16M4 8h6M14 16h6M14 8h6")
    public val Swap: ImageVector = icon("M4 8h15l-4-4M20 16H5l4 4")
    public val Share: ImageVector = icon("M12 3v12M7.5 7.5L12 3l4.5 4.5M5 12v8h14v-8")
    public val File: ImageVector = icon("M6 3h8l4 4v14H6zM14 3v4h4")
    public val Select: ImageVector = icon("M4 6h3v3H4zM4 15h3v3H4zM11 7.5h9M11 16.5h9")
    public val Lock: ImageVector = icon("M6 11h12v9H6zM9 11V8a3 3 0 0 1 6 0v3")
    public val Warning: ImageVector = icon("M12 4l9 16H3zM12 10v4M12 17v.01")
    public val Plus: ImageVector = icon("M12 5v14M5 12h14")
    public val Mock: ImageVector = icon("M5 4h14v16H5zM9 9h6M9 13h6")
    public val Braces: ImageVector =
        icon("M9 4H7.5Q6 4 6 5.5V10L4 12l2 2v4.5Q6 20 7.5 20H9M15 4h1.5Q18 4 18 5.5V10l2 2-2 2v4.5Q18 20 16.5 20H15")
    public val Wrap: ImageVector = icon("M4 6h16M4 12h13a3 3 0 0 1 0 6h-4l2-2M4 18h5")

    /** The signs of a difference, drawn small: with a thinner line they would be hard to see. So are the marks in a box. */
    public val Added: ImageVector = icon("M12 5v14M5 12h14", width = 3f)
    public val Removed: ImageVector = icon("M5 12h14", width = 3f)
    public val Changed: ImageVector = icon("M5 12c2-4 5-4 7 0s5 4 7 0", width = 3f)
    internal val CheckInChip = icon(CHECK, width = 2.5f)
    internal val CheckInTick = icon(CHECK, width = 3f)
    internal val CheckInBox = icon(CHECK, width = 3.5f)

    private fun icon(path: String, width: Float = 1.8f) = ImageVector.Builder(defaultWidth = 20.dp, defaultHeight = 20.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            addPathNodes(path),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}

private const val CHECK = "M5 12.5l4.5 4.5L19 7"
