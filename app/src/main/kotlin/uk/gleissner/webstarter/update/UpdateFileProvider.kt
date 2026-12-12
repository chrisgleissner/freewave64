package uk.gleissner.webstarter.update

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

class UpdateFileProvider : ContentProvider() {
    override fun onCreate() = true

    private fun file(uri: Uri): File {
        require(uri.encodedPath == "/$APK_NAME")
        return File(requireNotNull(context).filesDir, APK_NAME)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException()
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val apk = file(uri)
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns, 1).apply {
            addRow(columns.map {
                when (it) {
                    OpenableColumns.DISPLAY_NAME -> APK_NAME
                    OpenableColumns.SIZE -> apk.length()
                    else -> null
                }
            })
        }
    }

    override fun getType(uri: Uri): String { file(uri); return MIME_TYPE }
    override fun insert(uri: Uri, values: ContentValues?): Nothing = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Nothing =
        throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Nothing =
        throw UnsupportedOperationException()

    companion object {
        const val APK_NAME = "FreeWave64-update.apk"
        const val MIME_TYPE = "application/vnd.android.package-archive"
    }
}
