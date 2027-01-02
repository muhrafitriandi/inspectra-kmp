package io.github.muhrafitriandi.inspectra

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

internal enum class ButtonChoice {
    Shown,

    /** For a screenshot or a recording. */
    HiddenForSeconds,
    HiddenUntilReopened,

    /** Also in the next runs, until someone turns it on. */
    Off,
}

/**
 * Whether the floating button shows.
 *
 * @param keepOff remembers the only choice that outlives the app's process.
 */
internal class ButtonSwitch(
    isOff: Boolean,
    private val scope: CoroutineScope,
    private val keepOff: (Boolean) -> Unit,
) {
    private val current = MutableStateFlow(if (isOff) ButtonChoice.Off else ButtonChoice.Shown)
    val choice: StateFlow<ButtonChoice> get() = current

    /** Only when something else can open the panel, or nobody could ever turn the button on again. */
    var canBeOff: Boolean = false

    private var timer: Job? = null

    fun choose(choice: ButtonChoice) {
        timer?.cancel()
        if (current.value == ButtonChoice.Off != (choice == ButtonChoice.Off)) keepOff(choice == ButtonChoice.Off)
        current.value = choice
        if (choice == ButtonChoice.HiddenForSeconds) {
            timer = scope.launch {
                delay(10.seconds)
                current.value = ButtonChoice.Shown
            }
        }
    }

    /** The app shows its first screen, in a new process or in one that Android had kept. */
    fun appOpened() {
        if (current.value == ButtonChoice.HiddenUntilReopened) choose(ButtonChoice.Shown)
    }
}

/** Where a finger can drop the button to hide it: in the middle near the bottom, so that both corners stay free for the button itself. */
internal fun ButtonArea.hides(
    x: Float,
    y: Float,
    size: Float,
): Boolean {
    val middle = (x + size / 2 - left) / (right - left)
    val down = (y + size / 2 - top) / (bottom - top)
    return middle in .2f..(.8f) && down > .84f
}

internal const val HIDE_TARGET = "Hide until the app is opened again"
