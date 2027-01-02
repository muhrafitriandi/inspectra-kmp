package io.github.muhrafitriandi.inspectra

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IosToolStorageTest {
    private val run = Random.nextInt(1_000_000)

    private fun storage(toolId: String) = IosToolStorage("test-$run-$toolId")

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
