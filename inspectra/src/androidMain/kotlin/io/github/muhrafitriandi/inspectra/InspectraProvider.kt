package io.github.muhrafitriandi.inspectra

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/**
 * Android creates it before the app's own code runs, so nobody has to hand Inspectra the application. Only in the app's main
 * process.
 *
 * It also provides the files that someone shares. androidx has a class for that, but it needs an XML resource, and would clash with
 * an app that uses the class itself.
 */
internal class InspectraProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        val application = context?.applicationContext as? Application ?: return false
        button = ButtonAttacher(application).also(application::registerActivityLifecycleCallbacks)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor? {
        val file = fileOf(uri) ?: return null
        val columns = (projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).filter { it == OpenableColumns.DISPLAY_NAME || it == OpenableColumns.SIZE }
        return MatrixCursor(columns.toTypedArray()).apply { addRow(columns.map { if (it == OpenableColumns.SIZE) file.length() else file.name }) }
    }

    override fun getType(uri: Uri) = FILE_TYPE

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = fileOf(uri)
        if (file == null || mode != "r") throw FileNotFoundException("$uri")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    /** Looked up in the folder, so that no name can lead out of it. */
    private fun fileOf(uri: Uri): File? = context?.let { sharedFolder(it) }?.listFiles()?.firstOrNull { it.name == uri.lastPathSegment }

    override fun insert(uri: Uri, values: ContentValues?) = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<String>?,
    ) = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?,
    ) = 0

    companion object {
        /** Null in a unit test, and in the app's other processes. */
        var button: ButtonAttacher? = null
            private set
    }
}
