package io.github.muhrafitriandi.inspectra

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidToolStorageTest {
    private val run = System.nanoTime()

    private fun storage(toolId: String) = AndroidToolStorage(InstrumentationRegistry.getInstrumentation().targetContext, "test-$run-$toolId")

    @Test
    fun a_text_survives_a_restart() {
        assertNull(storage("new").read())
        storage("a").write("{\n\"é\": 1}")
        storage("a").write("short")
        storage("b").write("other")
        assertEquals("short", storage("a").read())
        storage("a").write("é".repeat(1_000_000))
        assertEquals("é".repeat(1_000_000), storage("a").read())
        assertEquals("other", storage("b").read())
    }
}
