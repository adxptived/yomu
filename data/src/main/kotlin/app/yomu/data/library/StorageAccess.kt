package app.yomu.data.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Persist access before publishing the selection. A transient grant is sufficient for a one-off copy. */
suspend fun prepareStorageAccess(context: Context, uris: List<Uri>, directory: Boolean): String? =
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val read = Intent.FLAG_GRANT_READ_URI_PERMISSION
        for (uri in uris) {
            ensureActive()
            try {
                resolver.takePersistableUriPermission(uri, read or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (_: SecurityException) {
                try {
                    resolver.takePersistableUriPermission(uri, read)
                } catch (denied: SecurityException) {
                    if (directory) throw denied
                }
            }
        }
        if (!directory) return@withContext null
        ensureActive()
        val folder = DocumentFile.fromTreeUri(context, uris.single())
        if (folder == null || !folder.canRead()) throw SecurityException("Folder access was denied")
        folder.name ?: folder.uri.lastPathSegment
    }
