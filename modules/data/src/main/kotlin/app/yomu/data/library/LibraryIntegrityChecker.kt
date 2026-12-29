package app.yomu.data.library

import android.content.Context
import android.net.Uri
import app.yomu.core.database.YomuDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Non-destructive library integrity audit (§4.1).
 * Distinguishes permanently missing app-owned local files from temporarily unavailable external SAF / SD-card
 * documents so transient unavailability is never treated as deletion or propagated to sync.
 */
class LibraryIntegrityChecker(
    private val context: Context,
    private val db: YomuDatabase,
) {
    enum class IssueKind {
        MISSING_LOCAL,
        UNAVAILABLE_EXTERNAL,
    }

    data class Issue(
        val bookId: Long,
        val title: String,
        val kind: IssueKind,
    )

    data class Report(
        val checkedBooks: Int,
        val healthyBooks: Int,
        val missingLocalCount: Int,
        val unavailableExternalCount: Int,
        val issues: List<Issue>,
        val checkedAtMs: Long,
    ) {
        val isHealthy: Boolean get() = issues.isEmpty()
    }

    suspend fun audit(): Report = withContext(Dispatchers.IO) {
        val books = db.books().all()
        var healthy = 0
        val issues = mutableListOf<Issue>()
        for (book in books) {
            coroutineContext.ensureActive()
            val uri = runCatching { Uri.parse(book.uri) }.getOrNull()
            val scheme = uri?.scheme?.lowercase()
            val isExternal = book.isLinked || scheme == "content"
            val readable = when {
                scheme == "content" && uri != null -> isContentUriReadable(uri)
                scheme == "file" || scheme == null -> {
                    val path = if (scheme == "file") uri?.path else book.uri
                    path != null && File(path).let { it.exists() && (it.isFile || it.isDirectory) }
                }
                else -> true
            }
            if (readable) {
                healthy++
            } else {
                issues += Issue(
                    bookId = book.id,
                    title = book.title,
                    kind = if (isExternal) IssueKind.UNAVAILABLE_EXTERNAL else IssueKind.MISSING_LOCAL,
                )
            }
        }
        val missingLocal = issues.count { it.kind == IssueKind.MISSING_LOCAL }
        val unavailableExternal = issues.count { it.kind == IssueKind.UNAVAILABLE_EXTERNAL }
        Report(
            checkedBooks = books.size,
            healthyBooks = healthy,
            missingLocalCount = missingLocal,
            unavailableExternalCount = unavailableExternal,
            issues = issues,
            checkedAtMs = System.currentTimeMillis(),
        )
    }

    private fun isContentUriReadable(uri: Uri): Boolean = runCatching {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
    }.getOrDefault(false)
}
