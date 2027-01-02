package io.github.muhrafitriandi.inspectra

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ButtonSwitchTest {
    private val kept = mutableListOf<Boolean>()

    private fun TestScope.switch(isOff: Boolean = false) = ButtonSwitch(isOff, this) { kept += it }

    @Test
    fun comes_back_after_ten_seconds() = runTest {
        val switch = switch()
        switch.choose(ButtonChoice.HiddenForSeconds)
        advanceTimeBy(9_999)
        assertEquals(ButtonChoice.HiddenForSeconds, switch.choice.value)
        advanceTimeBy(2)
        assertEquals(ButtonChoice.Shown, switch.choice.value)
        assertEquals(emptyList(), kept)
    }

    @Test
    fun a_later_choice_stops_the_ten_seconds() = runTest {
        val switch = switch()
        switch.choose(ButtonChoice.HiddenForSeconds)
        switch.choose(ButtonChoice.HiddenUntilReopened)
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(ButtonChoice.HiddenUntilReopened, switch.choice.value)
    }

    @Test
    fun comes_back_when_the_app_is_opened_again_in_the_same_process() = runTest {
        val switch = switch()
        switch.choose(ButtonChoice.HiddenUntilReopened)
        switch.appOpened()
        assertEquals(ButtonChoice.Shown, switch.choice.value)
    }

    @Test
    fun off_outlives_everything_but_turning_it_on() = runTest {
        val switch = switch()
        switch.choose(ButtonChoice.Off)
        switch.appOpened()
        assertEquals(ButtonChoice.Off, switch.choice.value)
        assertEquals(ButtonChoice.Off, switch(isOff = true).choice.value)
        switch.choose(ButtonChoice.Shown)
        assertEquals(listOf(true, false), kept)
    }

    @Test
    fun only_the_middle_of_the_bottom_hides() {
        val area = ButtonArea(left = 0f, top = 100f, right = 400f, bottom = 900f)
        assertTrue(area.hides(170f, 840f, 60f))
        assertFalse(area.hides(170f, 600f, 60f), "higher up")
        assertFalse(area.hides(0f, 840f, 60f), "the left corner")
        assertFalse(area.hides(340f, 840f, 60f), "the right corner")
    }
}
