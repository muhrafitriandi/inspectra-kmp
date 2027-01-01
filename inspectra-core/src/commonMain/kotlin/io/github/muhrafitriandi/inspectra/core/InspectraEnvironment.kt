package io.github.muhrafitriandi.inspectra.core

import androidx.compose.ui.graphics.Color

/**
 * The backend this build talks to. Testers see it on the button all the time.
 *
 * @property name short, such as "UAT": it is written on the button, because a colour alone isn't readable for everyone.
 * @property isProduction true when real users' data is behind it. There is no default, so that nobody forgets to decide.
 */
public class InspectraEnvironment(
    public val name: String,
    public val color: Color,
    public val isProduction: Boolean,
) {
    init {
        require(name.isNotBlank()) { "An environment needs a name." }
    }
}
