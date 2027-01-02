package io.github.muhrafitriandi.inspectra

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import io.github.muhrafitriandi.inspectra.core.PickedFile
import io.github.muhrafitriandi.inspectra.core.SharedContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/** Files on their way to another app. Android may clear the folder, and every start of the app does. */
internal fun sharedFolder(context: Context) = File(context.cacheDir, "inspectra")

internal suspend fun Context.share(content: SharedContent) {
    val send = withContext(Dispatchers.IO) { sendIntent(this@share, content) }
    try {
        startActivity(Intent.createChooser(send, null))
    } catch (e: ActivityNotFoundException) {
        Log.w("Inspectra", "This device can't share", e)
    }
}

/** Writes the files too. */
internal fun sendIntent(context: Context, content: SharedContent): Intent {
    content.text?.let { return Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, it) }
    val uris = content.files.map { file ->
        File(sharedFolder(context).apply { mkdirs() }, file.name).writeText(file.text)
        Uri.Builder().scheme("content").authority("${context.packageName}.inspectra").appendPath(file.name).build()
    }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    // The permission to read goes with the clip, to the one app that gets chosen.
    intent.clipData = ClipData("Inspectra", arrayOf(FILE_TYPE), ClipData.Item(uris.first())).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    return intent.setType(FILE_TYPE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

/** Every chat and mail app takes this one. The name of the file says the rest. */
internal const val FILE_TYPE = "text/plain"

/** The file that someone picked, which can come from another app and be anything. */
internal fun Context.read(uri: Uri): PickedFile {
    val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    val text = try {
        contentResolver.openInputStream(uri)?.use { stream ->
            // The size that an app names can be wrong, so read one byte more than allowed.
            val bytes = ByteArrayOutputStream()
            val part = ByteArray(64 * 1024)
            while (bytes.size() <= PickedFile.MAX_SIZE) {
                val count = stream.read(part)
                if (count < 0) break
                bytes.write(part, 0, count)
            }
            if (bytes.size() > PickedFile.MAX_SIZE) null else bytes.toByteArray().decodeToString(throwOnInvalidSequence = true)
        }
    } catch (e: Exception) {
        // Whatever the other app throws, and a text that isn't UTF-8.
        Log.w("Inspectra", "Can't read the file", e)
        null
    }
    return PickedFile(name ?: uri.lastPathSegment ?: "File", text)
}
