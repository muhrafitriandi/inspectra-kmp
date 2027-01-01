package io.github.muhrafitriandi.inspectra

import kotlin.test.Test
import kotlin.test.assertEquals

class ButtonPositionTest {
    private val area = ButtonArea(left = 10f, top = 20f, right = 410f, bottom = 820f)
    private val size = 50f

    @Test
    fun snaps_to_the_nearest_side() {
        assertEquals(10f, ButtonPosition.nearest(180f, 100f, size, area).x(area, size))
        assertEquals(360f, ButtonPosition.nearest(190f, 100f, size, area).x(area, size))
    }

    @Test
    fun keeps_its_height_and_never_leaves_the_area() {
        assertEquals(300f, ButtonPosition.nearest(0f, 300f, size, area).y(area, size), absoluteTolerance = 0.01f)
        assertEquals(20f, ButtonPosition.nearest(0f, -500f, size, area).y(area, size))
        assertEquals(770f, ButtonPosition.nearest(0f, 5_000f, size, area).y(area, size))
    }

    @Test
    fun stays_proportional_when_the_screen_turns_and_comes_back() {
        val position = ButtonPosition.nearest(400f, 395f, size, area)
        val turned = ButtonArea(40f, 0f, 840f, 400f)
        assertEquals(175f, position.y(turned, size), absoluteTolerance = 0.01f)
        assertEquals(790f, position.x(turned, size))
        assertEquals(395f, position.y(area, size), absoluteTolerance = 0.01f)
    }

    @Test
    fun survives_an_area_smaller_than_the_button() {
        val tiny = ButtonArea(0f, 100f, 400f, 120f)
        assertEquals(ButtonPosition(onRight = false, fraction = 0f), ButtonPosition.nearest(0f, 100f, size, tiny))
        assertEquals(100f, ButtonPosition(fraction = 1f).y(tiny, size))
    }

    @Test
    fun ignores_a_stored_position_that_makes_no_sense() {
        listOf(null, Float.NaN, -1f, 2f).forEach { assertEquals(ButtonPosition(), ButtonPosition.restore(onRight = false, fraction = it)) }
        assertEquals(ButtonPosition(onRight = false, fraction = 0.2f), ButtonPosition.restore(onRight = false, fraction = 0.2f))
    }
}
