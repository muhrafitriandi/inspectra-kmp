@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.muhrafitriandi.inspectra

import io.github.muhrafitriandi.inspectra.core.SharedContent
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController

/** Files on their way to another app. iOS may clear the folder, and every start of the app does. */
private val sharedFolder: String get() = NSTemporaryDirectory() + "inspectra"

internal fun clearSharedFolder() {
    NSFileManager.defaultManager.removeItemAtPath(sharedFolder, error = null)
}

/** Opens the share sheet above this, so also above Inspectra's own window. */
internal suspend fun UIViewController.share(content: SharedContent) {
    val items = content.text?.let { listOf(it) } ?: withContext(Dispatchers.IO) {
        NSFileManager.defaultManager.createDirectoryAtPath(sharedFolder, withIntermediateDirectories = true, attributes = null, error = null)
        content.files.map { file ->
            val path = "$sharedFolder/${file.name}"
            NSString.create(string = file.text).writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)
            NSURL.fileURLWithPath(path)
        }
    }
    val sheet = UIActivityViewController(activityItems = items, applicationActivities = null)
    // An iPad shows it as a bubble and crashes without a place for it. In the middle, without an arrow.
    sheet.popoverPresentationController?.run {
        sourceView = view
        sourceRect = view.bounds.useContents { CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0) }
        permittedArrowDirections = 0u
    }
    presentViewController(sheet, animated = true, completion = null)
}
