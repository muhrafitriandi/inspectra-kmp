package dev.host.android

import android.app.Activity
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class OverlayTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val bubble = By.desc("Inspectra UAT")

    private fun find(selector: BySelector): UiObject2 =
        device.wait(Until.findObject(selector), 10_000) ?: throw AssertionError("Not on screen: $selector")

    private inline fun <reified A : Activity> on(block: (ActivityScenario<A>) -> Unit) = ActivityScenario.launch(A::class.java).use(block)

    private fun screenshot(name: String) {
        device.takeScreenshot(File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png"))
    }

    @After fun portrait() { device.setOrientationNatural(); device.unfreezeRotation() }

    @Test fun host_keeps_working_under_the_button() = on<MainActivity> {
        find(bubble)
        find(By.text("Tap host")).click()
        find(By.text("Taps: 1"))
        screenshot("android-host")
    }

    @Test fun plain_activity_gets_the_button_and_its_touches_are_not_obscured() = on<PlainActivity> { scenario ->
        find(bubble)
        find(By.text("PAY")).click()
        find(By.text("PAID"))
        val obscured = MotionEvent.FLAG_WINDOW_IS_OBSCURED or MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED
        scenario.onActivity { assertEquals(0, it.flags and obscured) }
    }

    @Test fun drag_snaps_to_the_nearest_side() = on<MainActivity> {
        val start = find(bubble).visibleBounds
        assertTrue("starts right: $start", start.right > device.displayWidth * 0.9)
        device.drag(start.centerX(), start.centerY(), (device.displayWidth * 0.3).toInt(), device.displayHeight / 2, 40)
        device.waitForIdle()
        val end = find(bubble).visibleBounds
        assertTrue("ends left: $end", end.left < device.displayWidth * 0.05)
        device.drag(end.centerX(), end.centerY(), (device.displayWidth * 0.8).toInt(), device.displayHeight / 2, 40)
    }

    @Test fun rotation_keeps_it_on_screen() = on<MainActivity> {
        find(bubble)
        device.setOrientationLeft()
        device.wait(Until.hasObject(bubble), 10_000)
        device.waitForIdle()
        val b = find(bubble).visibleBounds
        assertTrue("$b in ${device.displayWidth}x${device.displayHeight}", b.right <= device.displayWidth && b.bottom <= device.displayHeight && b.right > device.displayWidth * 0.8)
        screenshot("android-landscape")
    }

    /** The limit the plan names: a dialog is a window of its own, in front of the button. */
    @Test fun a_dialog_covers_the_button() = on<MainActivity> {
        val at = find(bubble).visibleCenter
        find(By.text("Show dialog")).click()
        find(By.text("Host dialog"))
        screenshot("android-dialog")
        device.click(at.x, at.y)
        assertNull(device.wait(Until.findObject(By.text("Inspectra panel")), 2_000))
    }

    @Test fun panel_opens_and_returns_to_the_same_host_state() = on<MainActivity> {
        find(By.text("Tap host")).click()
        find(By.text("Taps: 1"))
        find(bubble).click()
        find(By.text("Inspectra panel"))
        assertNull("no button over its own panel", device.findObject(bubble))
        screenshot("android-panel")
        find(By.text("Close panel")).click()
        assertNotNull(find(By.text("Taps: 1")))
        find(bubble)
    }
}
