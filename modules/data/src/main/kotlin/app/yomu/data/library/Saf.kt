package app.yomu.data.library

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.CancellationException
import java.io.IOException

data class SafFile(val uri: Uri, val name: String, val mime: String, val size: Long, val path: String, val lastModified: Long = 0L) {
    val isDirectory: Boolean get() = mime == DocumentsContract.Document.MIME_TYPE_DIR
}

/** Fast recursive listing of a SAF tree using DocumentsContract queries. */
object SafTree {
    fun walk(
        context: Context,
        treeUri: Uri,
        maxDepth: Int = 8,
        includeDirs: Boolean = true,
        requireRoot: Boolean = false,
        checkActive: () -> Unit = {},
    ): List<SafFile> {
        val out = mutableListOf<SafFile>()
        val visited = hashSetOf<String>()
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        fun list(docId: String, path: String, depth: Int) {
            checkActive()
            if (depth > maxDepth || !visited.add(docId)) return
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val cols = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            val dirs = mutableListOf<Pair<String, String>>()
            try {
                val cursor = context.contentResolver.query(children, cols, null, null, null)
                    ?: throw IOException("Folder provider unavailable")
                cursor.use { c ->
                    while (c.moveToNext()) {
                        checkActive()
                        val id = c.getString(0) ?: continue
                        val name = c.getString(1) ?: continue
                        val mime = c.getString(2).orEmpty()
                        val size = if (c.isNull(3)) 0L else c.getLong(3)
                        val modified = if (c.isNull(4)) 0L else c.getLong(4)
                        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                        val f = SafFile(uri, name, mime, size, "$path$name", modified)
                        if (f.isDirectory) {
                            if (!name.startsWith(".")) dirs += id to "$path$name/"
                            if (includeDirs) out += f
                        } else {
                            out += f
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Missing subtrees should not hide readable siblings. A missing root is not an empty library.
                if (requireRoot && depth == 0) throw e
            }
            dirs.forEach { (id, p) -> list(id, p, depth + 1) }
        }
        list(rootId, "", 0)
        return out
    }
}
