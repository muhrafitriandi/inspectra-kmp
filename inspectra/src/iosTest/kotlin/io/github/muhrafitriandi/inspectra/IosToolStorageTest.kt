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

    @Test
    @OptIn(ExperimentalForeignApi::class)
    fun no_backup_takes_it_along() {
        storage("a").write("private")
        val folder = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String
        val values = NSURL.fileURLWithPath("$folder/inspectra").resourceValuesForKeys(listOf(NSURLIsExcludedFromBackupKey), error = null)
        assertEquals(true, values?.get(NSURLIsExcludedFromBackupKey))
    }
}
