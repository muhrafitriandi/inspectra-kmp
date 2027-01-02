@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.muhrafitriandi.inspectra

import io.github.muhrafitriandi.inspectra.core.ToolStorage
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.writeToFile

/** Files of their own, which iOS doesn't back up: a text can be too large for the user defaults. */
internal class IosToolStorage(toolId: String) : ToolStorage {
    private val files get() = NSFileManager.defaultManager
    private val root = "${NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first()}/inspectra"
    private val folder = "$root/$toolId"

    private fun path(name: String) = "$folder/$name$ENDING"

    override fun names(): List<String> = files.contentsOfDirectoryAtPath(folder, error = null).orEmpty().map {
        "$it"
    }.filter { it.endsWith(ENDING) }.map { it.removeSuffix(ENDING) }

    override fun read(name: String): String? = NSString.create(contentsOfFile = path(name), encoding = NSUTF8StringEncoding, error = null)?.toString()

    override fun write(name: String, text: String) {
        files.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
        // For all files in it. Every time, because it costs nothing and someone may have created the folder before.
        NSURL.fileURLWithPath(root).setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
        NSString.create(string = text).writeToFile(path(name), atomically = true, encoding = NSUTF8StringEncoding, error = null)
    }

    override fun delete(name: String) {
        files.removeItemAtPath(path(name), error = null)
    }

    private companion object {
        const val ENDING = ".json"
    }
}
