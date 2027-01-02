package io.github.muhrafitriandi.inspectra

import android.app.Activity
import android.content.pm.ShortcutManager
import android.view.MotionEvent
import android.view.WindowInsets
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.lang.ref.WeakReference
import java.util.regex.Pattern

@RunWith(AndroidJUnit4::class)
class FloatingButtonTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val button = By.desc("Open Inspectra")
    private val panel = By.text("Test tool")

    private fun find(selector: BySelector): UiObject2 {
        device.wait(Until.findObject(selector), 10_000)?.let { return it }
        screenshot("failed-${System.currentTimeMillis()}")
        val visible = device.findObjects(By.pkg(Pattern.compile(".*"))).mapNotNull { view -> runCatching { view.text ?: view.contentDescription }.getOrNull() }
        throw AssertionError("Not on screen: $selector. But in ${device.currentPackageName}: ${visible.distinct()}")
    }

    private inline fun <reified A : Activity> on(block: (ActivityScenario<A>) -> Unit) = ActivityScenario.launch(A::class.java).use(block)

    private fun screenshot(name: String) {
        device.takeScreenshot(File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png"))
    }

    private fun openAndClosePanel() {
        find(button).click()
        find(panel)
        find(By.text("Close")).click()
        find(button)
    }

    private fun openAppDrawer() {
        val middle = device.displayWidth / 2
        repeat(5) {
            device.pressHome()
            device.waitForIdle()
            // A flick: on a slow emulator, a slower swipe counts as a long press on the home screen.
            device.swipe(middle, (device.displayHeight * 0.75).toInt(), middle, (device.displayHeight * 0.15).toInt(), 6)
            if (device.wait(Until.hasObject(By.text("Button test")), 3_000)) return
        }
    }

    @Before
    fun softKeyboard() {
        device.executeShellCommand("settings put secure show_ime_with_hard_keyboard 1")
    }

    @After
    fun portrait() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    @Test
    fun the_app_keeps_working_under_the_button() = on<ComposeActivity> {
        find(button)
        find(By.text("Tap screen")).click()
        find(By.text("Taps: 1"))
        screenshot("button")
    }

    @Test
    fun a_plain_activity_gets_the_button_and_its_touches_are_not_obscured() = on<PlainActivity> { scenario ->
        find(button)
        find(By.text("PAY")).click()
        find(By.text("PAID"))
        val obscured = MotionEvent.FLAG_WINDOW_IS_OBSCURED or MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED
        scenario.onActivity { assertEquals(0, it.touchFlags and obscured) }
        openAndClosePanel()
    }

    @Test
    fun drag_snaps_to_the_nearest_side_in_every_activity() {
        on<ComposeActivity> {
            val start = find(button).visibleBounds
            device.drag(start.centerX(), start.centerY(), (device.displayWidth * 0.3).toInt(), device.displayHeight / 2, 40)
            device.waitForIdle()
            val end = find(button).visibleBounds
            assertTrue("ends left: $end", end.left < device.displayWidth * 0.05)
        }
        on<PlainActivity> {
            val there = find(button).visibleBounds
            assertTrue("also left: $there", there.left < device.displayWidth * 0.05)
            device.drag(there.centerX(), there.centerY(), (device.displayWidth * 0.8).toInt(), (device.displayHeight * 0.7).toInt(), 40)
            device.waitForIdle()
            val back = find(button).visibleBounds
            assertTrue("ends right: $back", back.right > device.displayWidth * 0.95)
        }
    }

    @Test
    fun the_button_shows_when_a_tool_changes_what_the_app_experiences() = on<ComposeActivity> {
        find(button)
        try {
            TestTool.buttonNote.value = "MOCK"
            find(By.desc("Open Inspectra, MOCK"))
            screenshot("note")
        } finally {
            TestTool.buttonNote.value = null
        }
        find(button)
    }

    @Test
    fun rotation_keeps_it_on_screen() = on<ComposeActivity> {
        find(button)
        device.setOrientationLeft()
        device.waitForIdle()
        val bounds = find(button).visibleBounds
        assertTrue(
            "$bounds in ${device.displayWidth}x${device.displayHeight}",
            bounds.right <= device.displayWidth && bounds.bottom <= device.displayHeight && bounds.right > device.displayWidth * 0.8,
        )
        openAndClosePanel()
    }

    @Test
    @SdkSuppress(minSdkVersion = 30)
    fun it_stays_above_the_keyboard() = on<ComposeActivity> { scenario ->
        val before = find(button).visibleBounds
        find(By.clazz("android.widget.EditText")).click()
        var keyboardTop = 0
        val shown = (1..50).any {
            Thread.sleep(200)
            scenario.onActivity { activity ->
                val insets = activity.window.decorView.rootWindowInsets
                keyboardTop = activity.window.decorView.height - insets.getInsets(WindowInsets.Type.ime()).bottom
            }
            keyboardTop < device.displayHeight * 0.8
        }
        assertTrue("the keyboard is up", shown)
        Thread.sleep(500)
        val above = find(button).visibleBounds
        screenshot("keyboard")
        assertTrue("$above ends above $keyboardTop", above.bottom <= keyboardTop)
        openAndClosePanel()
        device.pressBack()
        device.waitForIdle()
        Thread.sleep(500)
        assertEquals("back where it was", before, find(button).visibleBounds)
    }

    @Test
    fun the_panel_opens_a_tool_and_returns_to_the_same_app_state() = on<ComposeActivity> {
        find(By.text("Tap screen")).click()
        find(By.text("Taps: 1"))
        find(button).click()
        find(panel)
        assertNull("no button over its own panel", device.findObject(button))
        screenshot("panel")
        find(panel).click()
        find(By.text("Tool content"))
        device.setOrientationLeft()
        find(By.text("Tool content"))
        device.pressBack()
        find(By.text("Only looks"))
        device.pressBack()
        find(By.text("Tap screen"))
        find(button)
    }

    /** A dialog is a window of its own, in front of the button. The shortcut of the app's icon is the way in then. */
    @Test
    @SdkSuppress(minSdkVersion = 25)
    fun the_launcher_shortcut_opens_the_panel_over_a_dialog() = on<ComposeActivity> {
        val at = find(button).visibleCenter
        find(By.text("Show dialog")).click()
        find(By.text("Test dialog"))
        device.click(at.x, at.y)
        assertNull("the dialog covers the button", device.wait(Until.findObject(panel), 2_000))
        // Touching outside may have closed it.
        if (device.findObject(By.text("Test dialog")) == null) find(By.text("Show dialog")).click()

        val shortcuts = instrumentation.targetContext.getSystemService(ShortcutManager::class.java).dynamicShortcuts
        assertEquals(listOf("inspectra"), shortcuts.map { it.id })
        openAppDrawer()
        find(By.text("Button test")).longClick()
        screenshot("shortcut")
        find(By.text("Inspectra")).click()
        find(panel)
        find(By.text("Close")).click()
        find(By.text("Test dialog"))
    }

    @Test
    fun closed_activities_are_released() {
        val created = mutableListOf<WeakReference<Activity>>()
        val watcher = ActivityLifecycleCallback { activity, _ -> if (created.none { it.get() === activity }) created += WeakReference(activity) }
        instrumentation.runOnMainSync { ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(watcher) }
        repeat(2) { on<ComposeActivity> { openAndClosePanel() } }
        // The system keeps the last activity for a while: this one takes that place.
        on<PlainActivity> { find(button) }
        instrumentation.runOnMainSync { ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(watcher) }
        fun alive() = created.mapNotNull { it.get() }.filter { it !is PlainActivity && it.isDestroyed }
        assertTrue("watched ${created.size}", created.size >= 4)
        repeat(20) {
            if (alive().isEmpty()) return
            Runtime.getRuntime().gc()
            Runtime.getRuntime().runFinalization()
            Thread.sleep(500)
        }
        assertEquals(emptyList<String>(), alive().map { it.javaClass.simpleName })
    }

    private companion object {
        /** After the first screen, as in an app that creates its HTTP client late, and from a thread of its own. */
        @JvmStatic
        @BeforeClass
        fun starts_late_and_only_once() {
            ActivityScenario.launch(PlainActivity::class.java).use {
                val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
                val button = By.desc("Open Inspectra")
                assertNull("nothing shows before the start", device.wait(Until.findObject(button), 1_000))
                assertTrue(Inspectra.start(listOf(TestTool)))
                assertTrue("on the screen that is already open", device.wait(Until.hasObject(button), 10_000))
                assertTrue(Inspectra.start(emptyList()))
                assertEquals(listOf(TestTool), Inspectra.session?.tools)
            }
        }
    }
}
