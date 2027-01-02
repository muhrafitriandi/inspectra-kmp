package io.github.muhrafitriandi.inspectra

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IosToolStorageTest {
    private val run = Random.nextInt(1_000_000)

    private fun storage(toolId: String) = IosToolStorage("test-$run-$toolId")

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

    @Test
    @OptIn(ExperimentalForeignApi::class)
    fun no_backup_takes_it_along() {
        storage("a").write("x", "private")
        val folder = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String
        val values = NSURL.fileURLWithPath("$folder/inspectra").resourceValuesForKeys(listOf(NSURLIsExcludedFromBackupKey), error = null)
        assertEquals(true, values?.get(NSURLIsExcludedFromBackupKey))
    }
}
