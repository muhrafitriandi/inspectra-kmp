package io.github.muhrafitriandi.inspectra.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.dp
import io.github.muhrafitriandi.inspectra.core.InternalInspectraApi
import io.github.muhrafitriandi.inspectra.core.Tone
import kotlinx.coroutines.launch

/** How everything moves: quickly, and all of it the same way. Android's own setting to remove animations applies to these too. */
@InternalInspectraApi
public object InspectraMotion {
    /** Fast at first, so that it answers at once, and soft at the end. */
    private val easing = CubicBezierEasing(.25f, .1f, .25f, 1f)

    /** For a part that changes in its place: a switch, an arrow, a press. */
    public fun <T> quick(): FiniteAnimationSpec<T> = tween(150, easing = easing)

    /** For what comes onto the screen: a screen, a sheet, a menu, a message. */
    public fun <T> enter(): FiniteAnimationSpec<T> = tween(200, easing = easing)
}

/** A new [screen] comes in from the side, so that it doesn't just stand there. The first one is there from the start. */
@InternalInspectraApi
@Composable
public fun Modifier.entering(screen: Any?): Modifier {
    val visits = remember { Visits() }
    // Starts out of sight already in the frame in which the screen is new.
    val shown = remember(screen) { Animatable(if (visits.count++ == 0) 1f else 0f) }
    LaunchedEffect(shown) { shown.animateTo(1f, InspectraMotion.enter()) }
    // Only the layer moves: nothing is measured or composed again meanwhile.
    return graphicsLayer {
        alpha = .3f + .7f * shown.value
        translationX = (1 - shown.value) * 32.dp.toPx()
    }
}

private class Visits(var count: Int = 0)

/** A finger or a mouse button on something lights it up at once, and lets go softly. With a keyboard, the one in focus has a frame. */
internal data class PressLook(private val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, color)

    private class Node(
        private val interactions: InteractionSource,
        private val color: Color,
    ) : Modifier.Node(),
        DrawModifierNode {
        private val shown = Animatable(0f)
        private val isFocused = Animatable(0f)

        override fun onAttach() {
            coroutineScope.launch {
                interactions.interactions.collect { interaction ->
                    when (interaction) {
                        is PressInteraction.Press -> launch { shown.snapTo(1f) }
                        is PressInteraction.Release, is PressInteraction.Cancel -> launch { shown.animateTo(0f, InspectraMotion.quick()) }
                        is FocusInteraction.Focus -> launch { isFocused.snapTo(1f) }
                        is FocusInteraction.Unfocus -> launch { isFocused.snapTo(0f) }
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            if (shown.value > 0) drawRect(color, alpha = shown.value)
            drawContent()
            if (isFocused.value == 0f) return
            val width = 2.dp.toPx()
            drawRoundRect(
                InspectraColors.of(Tone.Info),
                Offset(width / 2, width / 2),
                Size(size.width - width, size.height - width),
                CornerRadius(8.dp.toPx()),
                Stroke(width),
            )
        }
    }
}
