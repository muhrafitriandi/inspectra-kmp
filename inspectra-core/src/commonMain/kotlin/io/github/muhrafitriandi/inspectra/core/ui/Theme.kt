package io.github.muhrafitriandi.inspectra.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.Tone

/** Black and white, so that colour is free to say something: a status, a kind of value, a find. */
@InternalInspectraApi
@Immutable
public class InspectraColors internal constructor(
    public val background: Color,
    /** Of fields, soft buttons and section headers. */
    public val surface: Color,
    public val ink: Color,
    public val muted: Color,
    public val line: Color,
    public val onInk: Color,
    /** Behind a text that was searched for. */
    public val found: Color,
    public val name: Color,
    public val text: Color,
    public val number: Color,
    /** `true`, `false` and `null`. */
    public val word: Color,
    private val good: Color,
    private val info: Color,
    private val warning: Color,
    private val bad: Color,
    private val active: Color,
) {
    /** For text and lines on [background]. */
    public fun of(tone: Tone): Color = when (tone) {
        Tone.Neutral -> muted
        Tone.Good -> good
        Tone.Info -> info
        Tone.Warning -> warning
        Tone.Bad -> bad
        Tone.Active -> active
    }

    /** A filled area with white text on it, the same in both themes. */
    public fun fillOf(tone: Tone): Color = when (tone) {
        Tone.Neutral -> Color(0xFF3D4653)
        Tone.Good -> Color(0xFF17603A)
        Tone.Info -> Color(0xFF2B4F94)
        Tone.Warning -> Color(0xFF8F4100)
        Tone.Bad -> Color(0xFF9A1630)
        Tone.Active -> Color(0xFF5B3A8C)
    }

    internal companion object {
        val Light = InspectraColors(
            background = Color.White,
            surface = Color(0xFFF1F3F5),
            ink = Color(0xFF15181C),
            muted = Color(0xFF5B636E),
            line = Color(0xFFDDE1E6),
            onInk = Color.White,
            found = Color(0xFFFFE58A),
            name = Color(0xFF5B3A8C),
            text = Color(0xFF12683A),
            number = Color(0xFF2A58AD),
            word = Color(0xFF984300),
            good = Color(0xFF12683A),
            info = Color(0xFF2A58AD),
            warning = Color(0xFF984300),
            bad = Color(0xFFB0122C),
            active = Color(0xFF5B3A8C),
        )
        val Dark = InspectraColors(
            background = Color(0xFF16191D),
            surface = Color(0xFF20252A),
            ink = Color(0xFFECEFF2),
            muted = Color(0xFFA2ABB6),
            line = Color(0xFF30363D),
            onInk = Color(0xFF15181C),
            found = Color(0xFF6B5600),
            name = Color(0xFFCDB2F5),
            text = Color(0xFF8FD9B0),
            number = Color(0xFF95BAFF),
            word = Color(0xFFFFB36B),
            good = Color(0xFF74D3A0),
            info = Color(0xFF95BAFF),
            warning = Color(0xFFFFB36B),
            bad = Color(0xFFFF8F9A),
            active = Color(0xFFCDB2F5),
        )
    }
}

private val LocalColors = staticCompositionLocalOf { InspectraColors.Light }

@InternalInspectraApi
public object InspectraTheme {
    public val colors: InspectraColors @Composable get() = LocalColors.current

    public val title: TextStyle = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    public val body: TextStyle = TextStyle(fontSize = 15.sp, lineHeight = 21.sp)
    public val strong: TextStyle = body.copy(fontWeight = FontWeight.SemiBold)
    public val small: TextStyle = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    public val label: TextStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    public val code: TextStyle = TextStyle(fontSize = 13.sp, lineHeight = 20.sp, fontFamily = FontFamily.Monospace)
}

/** The app's own theme doesn't reach the panel, so a tool looks the same in every app. */
@Composable
internal fun InspectraTheme(content: @Composable () -> Unit) {
    val isDark = isSystemInDarkTheme()
    val colors = if (isDark) InspectraColors.Dark else InspectraColors.Light
    MaterialTheme(colors.toScheme(isDark), typography = Typography(bodyLarge = InspectraTheme.body)) {
        CompositionLocalProvider(LocalColors provides colors, LocalTextStyle provides InspectraTheme.body, content = content)
    }
}

/** For the few Material parts in use: menus, ripples and switches. */
private fun InspectraColors.toScheme(isDark: Boolean) = (if (isDark) darkColorScheme() else lightColorScheme()).copy(
    primary = ink,
    onPrimary = onInk,
    background = background,
    onBackground = ink,
    surface = background,
    onSurface = ink,
    surfaceVariant = surface,
    onSurfaceVariant = muted,
    surfaceContainer = background,
    surfaceContainerHighest = surface,
    outline = muted,
    outlineVariant = line,
    error = of(Tone.Bad),
)
