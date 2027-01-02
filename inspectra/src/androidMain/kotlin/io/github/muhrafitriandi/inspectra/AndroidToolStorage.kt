package io.github.muhrafitriandi.inspectra

import android.content.Context
import android.util.AtomicFile
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** Files of their own, which Android doesn't back up: a text can be too large for the preferences. */
internal class AndroidToolStorage(
    private val context: Context,
    private val toolId: String,
) : ToolStorage {
    private val folder by lazy { File(File(context.noBackupFilesDir, "inspectra"), toolId) }

    private fun file(name: String) = AtomicFile(File(folder, name + ENDING))

    // A write that was cut off can leave only its backup, which AtomicFile reads instead.
    override fun names(): List<String> = folder.list().orEmpty().map { it.removeSuffix(".bak") }.filter { it.endsWith(ENDING) }.map { it.removeSuffix(ENDING) }.distinct()

    override fun read(name: String): String? = try {
        file(name).readFully().decodeToString()
    } catch (_: FileNotFoundException) {
        null
    }

    override fun write(name: String, text: String) {
        folder.mkdirs()
        val file = file(name)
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

    override fun delete(name: String) = file(name).delete()

    private companion object {
        const val ENDING = ".json"
    }
}
