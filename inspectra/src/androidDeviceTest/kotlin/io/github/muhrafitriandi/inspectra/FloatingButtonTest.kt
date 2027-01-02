package io.github.muhrafitriandi.inspectra

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ShortcutManager
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import android.view.MotionEvent
import android.view.WindowInsets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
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
import io.github.muhrafitriandi.inspectra.core.PickedFile
import io.github.muhrafitriandi.inspectra.core.SharedContent
import io.github.muhrafitriandi.inspectra.core.SharedFile
import io.github.muhrafitriandi.inspectra.core.ToolStatus
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileNotFoundException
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

    private fun waitFor(what: String, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + 10_000
        while (!condition()) {
            if (SystemClock.uptimeMillis() > end) screenshot("failed-${System.currentTimeMillis()}")
            assertTrue(what, SystemClock.uptimeMillis() <= end)
            SystemClock.sleep(50)
        }
    }

    private fun screenshot(name: String) {
        device.takeScreenshot(File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png"))
    }

    private fun openAndClosePanel() {
        find(button).click()
        find(panel)
        find(By.desc("Close Inspectra")).click()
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
            TestTool.status.value = ToolStatus("3 calls", problems = 2)
            find(By.desc("Open Inspectra, MOCK, 2 problems"))
            screenshot("note")
        } finally {
            TestTool.buttonNote.value = null
            TestTool.status.value = null
        }
        find(button)
    }

    /** Android keeps the process after the last screen is gone, which the button once didn't notice. */
    @Test
    fun hidden_by_dragging_it_comes_back_when_the_app_is_opened_again() {
        on<ComposeActivity> { scenario ->
            val at = find(button).visibleCenter
            var bottom = 0
            scenario.onActivity { bottom = ViewCompat.getRootWindowInsets(it.window.decorView)!!.getInsets(WindowInsetsCompat.Type.systemBars()).bottom }
            device.drag(at.x, at.y, device.displayWidth / 2, (device.displayHeight - bottom) * 95 / 100, 40)
            assertTrue("hidden", device.wait(Until.gone(button), 5_000))
            assertNull("the place to drop it is gone too", device.findObject(By.text(HIDE_TARGET)))
            // Turning the phone creates the screen again, but doesn't open the app again.
            scenario.recreate()
            find(By.text("Tap screen"))
            assertNull("still hidden", device.wait(Until.findObject(button), 1_500))
        }
        on<ComposeActivity> { find(button) }
    }

    @Test
    fun the_settings_hide_it_for_ten_seconds() = on<ComposeActivity> {
        find(button).click()
        find(By.desc("Settings")).click()
        screenshot("settings")
        find(By.text("Hide: for 10 seconds")).click()
        find(By.text("Tap screen"))
        assertNull("hidden", device.wait(Until.findObject(button), 2_000))
        assertTrue("back", device.wait(Until.hasObject(button), 15_000))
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
        screenshot("wide")
        // A wide panel has nothing to go back to: the hub is beside the tool.
        device.setOrientationNatural()
        find(By.text("Tool content"))
        device.pressBack()
        find(By.text("Look"))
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
        find(By.desc("Close Inspectra")).click()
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

    @Test
    fun shared_files_reach_the_app_that_gets_them() = on<ComposeActivity> { scenario ->
        val content = SharedContent(listOf(SharedFile("a b.md", "é"), SharedFile("c.inspectra.json", "{}")))
        lateinit var intent: Intent
        scenario.onActivity { intent = sendIntent(it, content) }
        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertTrue("it may read them", intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val resolver = instrumentation.targetContext.contentResolver
        val files = (0 until intent.clipData!!.itemCount).map { intent.clipData!!.getItemAt(it).uri }.map { uri ->
            val name = resolver.query(uri, null, null, null, null)!!.use { cursor ->
                cursor.moveToFirst()
                cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
            }
            name to resolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        }
        assertEquals(listOf("a b.md" to "é", "c.inspectra.json" to "{}"), files)
    }

    @Test
    fun nobody_gets_a_file_outside_of_the_folder() = on<ComposeActivity> {
        val context = instrumentation.targetContext
        File(context.cacheDir, "private").writeText("x")
        val uri = Uri.parse("content://${context.packageName}.inspectra/..%2Fprivate")
        assertThrows(FileNotFoundException::class.java) { context.contentResolver.openInputStream(uri) }
    }

    /** What another app hands over, as the system does it. */
    private fun sharedUri(text: String): Uri {
        val intent = sendIntent(instrumentation.targetContext, SharedContent(listOf(SharedFile("calls.har", text))))
        return intent.clipData!!.getItemAt(0).uri
    }

    @Test
    fun a_picked_file_reaches_the_tool() = on<ComposeActivity> {
        // Answers instead of the system's screen, which looks different on every version and has no file to pick.
        val answer = Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(sharedUri("é {}")))
        val picker = instrumentation.addMonitor(IntentFilter(Intent.ACTION_OPEN_DOCUMENT).apply { addDataType("*/*") }, answer, true)
        try {
            find(button).click()
            find(panel).click()
            find(By.text("Pick a file")).click()
            find(By.text("calls.har: é {}"))
            assertEquals(1, picker.hits)
        } finally {
            instrumentation.removeMonitor(picker)
        }
        find(By.desc("Close Inspectra")).click()
    }

    @Test
    fun a_file_that_is_no_text_or_too_large_says_so() = on<ComposeActivity> {
        val context = instrumentation.targetContext
        assertEquals("x", context.read(sharedUri("x")).text)
        assertNull("too large", context.read(sharedUri("x".repeat(PickedFile.MAX_SIZE + 1))).text)
        val uri = sharedUri("x")
        File(sharedFolder(context), "calls.har").writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0xFF.toByte()))
        assertNull("no text", context.read(uri).text)
        File(sharedFolder(context), "calls.har").delete()
        assertNull("gone", context.read(uri).text)
    }

    @Test
    fun the_share_sheet_opens() = on<ComposeActivity> { scenario ->
        find(button)
        scenario.onActivity { activity -> MainScope().launch { activity.share(SharedContent(text = "Hello from the test")) } }
        // The system's own screen. On older versions of Android, the button can still be seen above it. The app is paused a
        // moment before the sheet has the focus, and until then nothing would get the press of "Back".
        waitFor("the sheet takes over") {
            val focused = instrumentation.uiAutomation.rootInActiveWindow?.packageName
            scenario.state != Lifecycle.State.RESUMED && focused != null && focused != instrumentation.targetContext.packageName
        }
        screenshot("share")
        device.pressBack()
        waitFor("the app is back") { scenario.state == Lifecycle.State.RESUMED }
    }
}
