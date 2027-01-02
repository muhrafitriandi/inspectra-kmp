package io.github.muhrafitriandi.inspectra

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri

/**
 * Not a provider of anything: Android creates it before the app's own code runs, so nobody has to hand Inspectra the application.
 * Only in the app's main process.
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
    ) = null

    override fun getType(uri: Uri) = null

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
