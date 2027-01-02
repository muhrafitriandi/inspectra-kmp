package io.github.muhrafitriandi.inspectra

import android.content.Context
import android.util.AtomicFile
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** A file of its own, which Android doesn't back up: a text can be too large for the preferences. */
internal class AndroidToolStorage(
    private val context: Context,
    toolId: String,
) : ToolStorage {
    private val file by lazy { AtomicFile(File(File(context.noBackupFilesDir, "inspectra"), "$toolId.json")) }

    override fun read(): String? = try {
        file.readFully().decodeToString()
    } catch (_: FileNotFoundException) {
        null
    }

    override fun write(text: String) {
        file.baseFile.parentFile?.mkdirs()
        val stream = file.startWrite()
        try {
            stream.write(text.encodeToByteArray())
            file.finishWrite(stream)
        } catch (e: IOException) {
            // Keeps what was there before.
            file.failWrite(stream)
            throw e
        }
    }
}
