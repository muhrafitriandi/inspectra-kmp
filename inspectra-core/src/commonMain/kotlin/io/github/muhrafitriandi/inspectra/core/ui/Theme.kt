package io.github.muhrafitriandi.inspectra.core.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.Tone

/** Dark, and quiet, so that colour is free to say something: a status, a kind of value, a find. There is no light version. */
@InternalInspectraApi
@Immutable
public object InspectraColors {
    public val background: Color = Color(0xFF16191D)

    /** Of fields, soft buttons and section headers. */
    public val surface: Color = Color(0xFF20252A)
    public val ink: Color = Color(0xFFECEFF2)
    public val muted: Color = Color(0xFFA2ABB6)
    public val line: Color = Color(0xFF30363D)

    /** On an area that is filled with [ink]. */
    public val onInk: Color = Color(0xFF15181C)

    /** Behind a text that was searched for. */
    public val found: Color = Color(0xFF6B5600)
    public val name: Color = Color(0xFFCDB2F5)
    public val text: Color = Color(0xFF8FD9B0)
    public val number: Color = Color(0xFF95BAFF)

    /** `true`, `false` and `null`. */
    public val word: Color = Color(0xFFFFB36B)
    internal val message = Color(0xFF1D2126)
    internal val undo = Color(0xFFFFD27A)
    internal val veil = Color(0x66000000)

    /** For text and lines on [background]. */
    public fun of(tone: Tone): Color = when (tone) {
        Tone.Neutral -> muted
        Tone.Good -> Color(0xFF74D3A0)
        Tone.Info -> Color(0xFF95BAFF)
        Tone.Warning -> Color(0xFFFFB36B)
        Tone.Bad -> Color(0xFFFF8F9A)
        Tone.Active -> Color(0xFFCDB2F5)
    }

    /** A filled area with white text on it. */
    public fun fillOf(tone: Tone): Color = when (tone) {
        Tone.Neutral -> Color(0xFF3D4653)
        Tone.Good -> Color(0xFF17603A)
        Tone.Info -> Color(0xFF2B4F94)
        Tone.Warning -> Color(0xFF8F4100)
        Tone.Bad -> Color(0xFF9A1630)
        Tone.Active -> Color(0xFF5B3A8C)
    }

    /** [background] with a little of [tone]: of an area that says something by its colour. */
    public fun tintOf(tone: Tone, share: Float = .11f): Color = of(tone).copy(alpha = share).compositeOver(background)
}

/** One scale for all screens. A size that isn't here isn't in the design. */
@InternalInspectraApi
public object InspectraTheme {
    public val colors: InspectraColors = InspectraColors

    /** The name of the toolbox. */
    public val heading: TextStyle = style(22, FontWeight.Bold, lineHeight = 1.15f)

    /** Of a sheet. */
    public val sheetTitle: TextStyle = style(20, FontWeight.Bold)

    /** Of a screen. */
    public val title: TextStyle = style(19, FontWeight.Bold, spacing = (-.01).em)

    /** Of a row that opens something. */
    public val rowTitle: TextStyle = style(16, FontWeight.Bold)

    /** What someone types. */
    public val field: TextStyle = style(16)
    public val body: TextStyle = style(15)
    public val strong: TextStyle = body.copy(fontWeight = FontWeight.Bold)
    public val action: TextStyle = body.copy(fontWeight = FontWeight.SemiBold)
    public val note: TextStyle = style(14)
    public val label: TextStyle = note.copy(fontWeight = FontWeight.SemiBold)
    public val small: TextStyle = style(13)
    public val smallLabel: TextStyle = small.copy(fontWeight = FontWeight.SemiBold)
    public val tiny: TextStyle = style(12)
    public val code: TextStyle = style(13, lineHeight = 1.5f).copy(fontFamily = FontFamily.Monospace)

    private fun style(
        size: Int,
        weight: FontWeight = FontWeight.Normal,
        lineHeight: Float = 1.4f,
        spacing: TextUnit = TextUnit.Unspecified,
    ) = TextStyle(
        fontSize = size.sp,
        fontWeight = weight,
        letterSpacing = spacing,
        lineHeight = (size * lineHeight).sp,
        // The same height for one line as for each of several.
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
}

/** The app's own theme doesn't reach the panel, so a tool looks the same in every app. */
@Composable
internal fun InspectraTheme(content: @Composable () -> Unit): Unit = CompositionLocalProvider(
    LocalContentColor provides InspectraColors.ink,
    LocalTextStyle provides InspectraTheme.body,
    LocalIndication provides PressLook(InspectraColors.ink.copy(alpha = .05f)),
    LocalTextSelectionColors provides InspectraColors.of(Tone.Info).let { TextSelectionColors(handleColor = it, backgroundColor = it.copy(alpha = .35f)) },
    content = content,
)
