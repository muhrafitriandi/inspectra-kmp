package io.github.muhrafitriandi.inspectra

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import io.github.muhrafitriandi.inspectra.core.SharedContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
