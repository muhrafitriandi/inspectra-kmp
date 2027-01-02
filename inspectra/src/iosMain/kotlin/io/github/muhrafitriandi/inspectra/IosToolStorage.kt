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

/** A file of its own, which iOS doesn't back up: a text can be too large for the user defaults. */
internal class IosToolStorage(toolId: String) : ToolStorage {
    private val folder = "${NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first()}/inspectra"
    private val path = "$folder/$toolId.json"

    override fun read(): String? = NSString.create(contentsOfFile = path, encoding = NSUTF8StringEncoding, error = null)?.toString()

    override fun write(text: String) {
        NSFileManager.defaultManager.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
        // For all files in it. Every time, because it costs nothing and someone may have created the folder before.
        NSURL.fileURLWithPath(folder).setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
        NSString.create(string = text).writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)
    }
}
