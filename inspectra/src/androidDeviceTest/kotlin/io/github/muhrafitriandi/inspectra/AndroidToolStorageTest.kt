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
    fun texts_survive_a_restart() {
        assertNull(storage("new").read("x"))
        assertEquals(emptyList<String>(), storage("new").names())
        storage("a").write("x", "{\n\"é\": 1}")
        storage("a").write("x", "short")
        storage("a").write("y-2", "é".repeat(1_000_000))
        storage("b").write("x", "other")
        assertEquals("short", storage("a").read("x"))
        assertEquals("é".repeat(1_000_000), storage("a").read("y-2"))
        assertEquals("other", storage("b").read("x"))
        assertEquals(listOf("x", "y-2"), storage("a").names().sorted())
        storage("a").delete("x")
        assertEquals(listOf("y-2"), storage("a").names())
    }
}
