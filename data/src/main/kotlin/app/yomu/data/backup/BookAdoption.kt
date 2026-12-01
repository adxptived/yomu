package app.yomu.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import app.yomu.core.common.Files
import app.yomu.core.database.BookEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.book.pdf.PdfAnnotationStore
import app.yomu.data.library.BookFiles
import app.yomu.domain.model.BookFormat
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.StandardCopyOption
import java.nio.file.Files as NioFiles

/**
 * Deliberate re-registration of a changed book file ("adopt the new version"): the new content is
 * uploaded as its own blob, the shared metadata and the merge bases are re-keyed to the new
 * identity (progress, highlights, notes, bookmarks and tracker bindings stay on the book), the
 * book index gains a replacement marker (old identity → current identity, chains collapse) and
 * the local row follows. Server blobs are never deleted.
 *
 * [follow] applies another device's marker: the marker is the commit point, so a follower also
 * finishes any interrupted remote part, re-keys its local data and installs the new file version.
 * A durable journal makes every step resumable; a partial migration is never mistaken for an
 * unrelated new book, and concurrent remote changes abort with a conflict instead of overwriting.
 * A file that changed on both devices is reported, never silently overwritten.
 *
 * The order is: the verified new version first (uploaded for [adopt], downloaded for [follow]),
 * then the shared documents, then the local row. A replacement marker therefore never points at
 * bytes that are not on the target yet. A book whose document belongs to the user (a SAF `content:`
 * URI) is never rewritten in place: the new version becomes a private copy and the row is switched
 * to it, so a failure cannot truncate the only copy of the document.
 */
internal class BookAdoption(
    private val context: Context,
    private val db: YomuDatabase,
    private val settings: AppSettings,
    private val backend: SyncBackend,
    private val syncId: String,
    private val recordProblem: (SyncProblemInfo) -> Unit = {},
) {
    private val json = Json { encodeDefaults = true }

    /**
     * [stage] tells a resumed run what is already done; a journal written by an older version decodes as
     * [Stage.START]. [installPath] is a verified copy of the new version that is not active yet.
     */
    @Serializable
    internal data class Journal(
        val old: String,
        val new: String,
        val sha256: String,
        val size: Long,
        val name: String,
        val at: Long,
        val stage: Stage = Stage.START,
        val installPath: String? = null,
    ) {
        enum class Stage {
            /** Only the journal exists. */
            START,

            /** The new bytes are uploaded (or downloaded and verified) and available. */
            VERSION_READY,

            /** The index marker and the shared metadata are published; only the local row is left. */
            PUBLISHED,
        }
    }

    private val files: BookFilesTransport get() = backend as? BookFilesTransport
        ?: throw IOException("The sync target does not transfer book files")

    private fun problem(p: BookFileSyncProblem): Nothing {
        recordProblem(p.record(System.currentTimeMillis()))
        throw p
    }

    /** The interrupted adoption, if any; its next run resumes instead of starting over. */
    private fun readJournal(): Journal? = try {
        val file = journalFile(context)
        if (!file.exists()) null
        else json.decodeFromString(Journal.serializer(), SyncJson.text(file.readBytes()))
    } catch (_: Exception) { null }

    private suspend fun writeJournal(journal: Journal) {
        val file = journalFile(context)
        val temp = File.createTempFile("adoption-", ".new", file.parentFile)
        try {
            temp.writeBytes(json.encodeToString(Journal.serializer(), journal).toByteArray())
            NioFiles.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (e: Exception) {
            temp.delete()
            throw IOException("Cannot write the adoption journal", e)
        }
    }

    private suspend fun clearJournal() {
        withContext(NonCancellable) { journalFile(context).delete() }
    }

    private fun digestOfFile(file: File): Digest = file.inputStream().use { BookFileSync.digest(it) }

    private fun digestOf(uri: Uri, title: String): Digest =
        try { Files.open(context, uri).use { BookFileSync.digest(it) } } catch (e: Exception) { throw IOException("Cannot read the book file: $title", e) }

    /**
     * A private, verified copy of the local file. Publication uses these exact bytes instead of reading the book
     * again: an editor save or a reader that changes the file in between cannot swap the version mid-upload.
     */
    private fun snapshotOf(uri: Uri, title: String): Pair<File, Digest> {
        val dir = File(context.cacheDir, "book-sync").apply { mkdirs() }
        val file = File.createTempFile("adopt-", ".snapshot", dir)
        return try {
            Files.open(context, uri).use { input -> file.outputStream().use { input.copyTo(it, 64 * 1024) } }
            file to digestOfFile(file)
        } catch (e: Exception) {
            file.delete()
            throw IOException("Cannot read the book file: $title", e)
        }
    }

    /**
     * Adopts the current local file as the book's new version. The book keeps its progress,
     * annotations and tracker bindings; the identity (and every record keyed by it) moves to the
     * new content identity.
     */
    suspend fun adopt(bookId: Long) {
        val book = db.books().get(bookId) ?: throw IOException("The book is no longer in the library")
        if (book.format == "FOLDER") throw IOException("Image folders use their own migration")
        val rowId = book.fileHash ?: throw IOException("The book has no file identity to adopt")
        val uri = Uri.parse(book.uri)
        val journal = readJournal()
        if (journal != null && journal.old != rowId && journal.new != rowId)
            throw IOException("Another book adoption is in progress; finish it first")
        if (journal == null && !rowId.matches(bookHashPattern))
            throw IOException("The book identity is not a file identity: ${book.title}")
        val (snapshot, digest) = snapshotOf(uri, book.title)
        try {
            val old = if (journal != null && rowId == journal.new) journal.old else rowId
            if (journal == null && digest.matchesBookHash(old)) return
            if (journal != null && (!digest.matchesBookHash(journal.new) || digest.sha256 != journal.sha256 || digest.size != journal.size)) {
                throw IOException("The file changed again during the interrupted adoption; resolve it before syncing")
            }
            val new = journal?.new ?: if (db.books().byHash(digest.bookHash) == null) digest.bookHash else digest.collisionHash
            val name = if (journal != null) journal.name else entryName(book)
            adoptIdentity(book.id, old, new, digest.sha256, digest.size, book.title, name, uri, upload = snapshot, replace = null)
        } finally {
            snapshot.delete()
        }
    }

    /** Self-modified PDFs (this device's own annotation write) adopt without user action. */
    suspend fun autoAdopt(bookId: Long) {
        val book = db.books().get(bookId) ?: return
        val old = book.fileHash ?: return
        val uri = Uri.parse(book.uri)
        val original = runCatching { digestOf(uri, book.title) }.getOrNull() ?: return
        if (original.matchesBookHash(old)) return // Already consistent.
        if (book.format != "PDF") return // Stays a recorded problem for the conflicts screen.
        if (!PdfAnnotationStore(context, db, settings).isOwnAppendage(bookId, uri, old)) return
        adopt(bookId)
    }

    /**
     * Applies another device's replacement marker to a local book. With [forced] the local file
     * changes are discarded (the conflicts screen's "take the other version"); otherwise a
     * locally changed file is reported as a conflict and nothing is modified.
     *
     * @return true when the active file is now a private copy inside the app (the user's document was left as is).
     */
    suspend fun follow(bookId: Long, forced: Boolean): Boolean {
        val book = db.books().get(bookId) ?: return false
        val old = book.fileHash ?: return false
        if (!old.matches(bookHashPattern)) return false
        val index = BookFileSync.decodeIndex(files.readBookIndex()?.bytes)
        val new = index.replaced[old] ?: return false // Nothing (or nothing left) to follow.
        val entry = index.books.firstOrNull { it.bookHash == new }
            ?: throw IOException("The replacement version is missing from the book index: ${book.title}")
        val uri = Uri.parse(book.uri)
        val local = runCatching { digestOf(uri, book.title) }.getOrNull()
        if (local != null && !local.matchesBookHash(old) && !forced) {
            problem(BookFileSyncProblem(BookFileSyncProblem.Kind.UPDATE_CONFLICT, book.title,
                "The book changed here and on another device: ${book.title}", bookId))
        }
        val replace = if (local == null || !local.matchesBookHash(new) || local.sha256 != entry.sha256) {
            ReplaceTarget(uri, entry.sha256, entry.size, entry.name, book.format)
        } else null
        return adoptIdentity(book.id, old, new, entry.sha256, entry.size, book.title, entry.name, uri, upload = null, replace = replace)
    }

    /** A version that has to be installed locally; [uri] is the book's current document or file. */
    private data class ReplaceTarget(val uri: Uri, val sha256: String, val size: Long, val name: String, val format: String)

    private sealed interface Prepared {
        /** A verified file ready to take the place of the book's own file (an app-owned `file:` URI). */
        class ReplaceFile(val staged: File, val target: File) : Prepared {
            override val path: String get() = staged.path
        }

        /** A verified private copy; the user's document stays untouched and the row is switched to this file. */
        class PrivateCopy(val file: File) : Prepared {
            override val path: String get() = file.path
        }

        val path: String
    }

    private suspend fun adoptIdentity(
        bookId: Long,
        old: String,
        new: String,
        sha: String,
        size: Long,
        title: String,
        name: String,
        sourceUri: Uri,
        upload: File?,
        replace: ReplaceTarget?,
    ): Boolean {
        // A crash between the row update and the journal cleanup: the work is done.
        if (db.books().get(bookId)?.fileHash == new) {
            clearJournal()
            return false
        }
        val mapping = mapOf(old to new)
        val pending = readJournal()?.takeIf { it.old == old && it.new == new }
        var journal = pending ?: Journal(old, new, sha, size, name, System.currentTimeMillis())
        if (pending == null) withContext(NonCancellable) { writeJournal(journal) }

        // 1. The verified new version is available before any shared document points at it.
        if (upload != null) publishBlob(upload, sha, size)
        val prepared = replace?.let { prepareReplace(bookId, it, journal) }
        if (journal.stage == Journal.Stage.START) {
            journal = journal.copy(stage = Journal.Stage.VERSION_READY, installPath = prepared?.path)
            withContext(NonCancellable) { writeJournal(journal) }
        }

        // 2. Shared documents. The index marker is the commit point for the other devices, so it is written only
        //    after the bytes are on the target.
        if (journal.stage == Journal.Stage.VERSION_READY) {
            publishIndex(old, new, sha, size, name)
            rekeyMetadata(mapping, title)
            rewriteBookFileBase(mapping)
            journal = journal.copy(stage = Journal.Stage.PUBLISHED)
            withContext(NonCancellable) { writeJournal(journal) }
        }

        // 3. The local row and, when needed, the active file. The file may already be replaced when a cancel
        //    arrives, so this last part cannot be cancelled: it either commits or leaves the journal for the retry.
        val privateCopy = withContext(NonCancellable) {
            commit(bookId, old, new, sha, size, title, sourceUri, prepared)
        }
        BookFiles.invalidate(context, bookId)
        clearJournal()
        return privateCopy
    }

    /** The index is the commit point for the other devices: it is written only for a version that exists on the target. */
    private suspend fun publishIndex(old: String, new: String, sha: String, size: Long, name: String) {
        val indexFile = files.readBookIndex()
        val index = BookFileSync.decodeIndex(indexFile?.bytes)
        val previousEntry = index.books.firstOrNull { it.bookHash == old }
        val existingNew = index.books.firstOrNull { it.bookHash == new }
        if (existingNew == null || index.replaced[old] != new || previousEntry != null) {
            val markers = LinkedHashMap<String, String>()
            for ((k, v) in index.replaced) markers[k] = if (v == old) new else v
            markers[old] = new
            val entries = index.books.filter { it.bookHash != old && it.bookHash != new } +
                (existingNew ?: BookFileEntry(new, sha, size, previousEntry?.name ?: name))
            val encoded = json.encodeToString(
                BookFileIndex.serializer(),
                BookFileIndex(version = 2, books = entries, replaced = markers),
            ).toByteArray()
            files.writeBookIndex(encoded, indexFile)
        }
    }

    /** The blob is content-addressed and immutable: reuse a verified copy, otherwise publish the snapshot. */
    private suspend fun publishBlob(snapshot: File, sha: String, size: Long) {
        val verified = runCatching { files.readBook(sha) { input -> BookFileSync.verifyStream(input, sha, size) } }.isSuccess
        if (verified) return
        val digest = digestOfFile(snapshot)
        if (digest.sha256 != sha || digest.size != size) throw IOException("The adopted file changed during upload")
        try {
            files.uploadBook(sha, snapshot)
        } catch (e: SyncConflictException) {
            // Another device published the same content between our check and write: fine.
            files.readBook(sha) { input -> BookFileSync.verifyStream(input, sha, size) }
        }
    }

    /**
     * Downloads the new version into a verified file. An app-owned `file:` document gets a staged sibling that is
     * later renamed over it (same volume); a `content:` document is a user's own file and is never written: the new
     * version becomes a private copy instead. A copy left by an interrupted run is reused after a digest check.
     */
    private suspend fun prepareReplace(bookId: Long, target: ReplaceTarget, journal: Journal): Prepared {
        val inPlace = target.uri.scheme == "file" || target.uri.scheme == null
        journal.installPath?.let { path ->
            val file = File(path)
            if (file.isFile && file.length() == target.size && runCatching { digestOfFile(file) }.getOrNull()?.sha256 == target.sha256) {
                return if (inPlace) Prepared.ReplaceFile(file, targetFile(target.uri)) else Prepared.PrivateCopy(file)
            }
            if (file.isFile) file.delete()
        }
        val dir = if (inPlace) {
            targetFile(target.uri).parentFile?.apply { mkdirs() }
        } else {
            File(context.filesDir, "synced-books").apply { mkdirs() }
        } ?: throw IOException("Cannot find a place for the new book version: ${target.name}")
        val temp = File.createTempFile("adopt-install-", ".part", dir)
        try {
            files.readBook(target.sha256) { input ->
                temp.outputStream().use { out -> BookFileSync.copyVerified(input, out, target.sha256, target.size) }
            }
            if (inPlace) return Prepared.ReplaceFile(temp, targetFile(target.uri))
            val dest = File(dir, "$bookId-${target.sha256.take(12)}.${extensionOf(target)}")
            NioFiles.move(temp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
            return Prepared.PrivateCopy(dest)
        } catch (e: IOException) {
            temp.delete()
            throw e
        } catch (e: Exception) {
            temp.delete()
            throw IOException("Cannot prepare the book version: ${target.name}", e)
        }
    }

    private fun targetFile(uri: Uri): File = File(uri.path ?: throw IOException("The book file location is not a path"))

    private fun extensionOf(target: ReplaceTarget): String {
        val extensions = runCatching { BookFormat.valueOf(target.format).extensions }.getOrDefault(emptyList())
        return extensions.firstOrNull() ?: File(target.name).extension.ifBlank { "bin" }
    }

    /**
     * Publishes the active file and the row together. An app-owned file is replaced through a hard-link rollback:
     * the previous bytes stay reachable until the row update succeeds and come back when it fails.
     */
    private suspend fun commit(
        bookId: Long,
        old: String,
        new: String,
        sha: String,
        size: Long,
        title: String,
        sourceUri: Uri,
        prepared: Prepared?,
    ): Boolean = when (prepared) {
        is Prepared.ReplaceFile -> {
            replaceKeepingPrevious(prepared.staged, prepared.target) {
                commitRow(bookId, old, new, sha, size, title, Uri.fromFile(prepared.target))
            }
            false
        }
        is Prepared.PrivateCopy -> {
            commitRow(bookId, old, new, sha, size, title, Uri.fromFile(prepared.file))
            true
        }
        null -> {
            commitRow(bookId, old, new, sha, size, title, sourceUri)
            false
        }
    }

    private suspend fun replaceKeepingPrevious(staged: File, original: File, commit: suspend () -> Unit) {
        val rollbackDir = NioFiles.createTempDirectory(original.toPath().parent, ".yomu-adopt-")
        val rollback = rollbackDir.resolve(original.name)
        // Some volumes do not support hard links; without the rollback the replacement is still a rename.
        val linked = runCatching { NioFiles.createLink(rollback, original.toPath()) }.isSuccess
        try {
            try {
                NioFiles.move(staged.toPath(), original.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                NioFiles.move(staged.toPath(), original.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            try {
                commit()
            } catch (failure: Throwable) {
                if (linked) runCatching { NioFiles.move(rollback, original.toPath(), StandardCopyOption.REPLACE_EXISTING) }
                throw failure
            }
        } finally {
            if (linked) {
                rollback.toFile().delete()
                rollbackDir.toFile().delete()
            }
        }
    }

    private suspend fun commitRow(bookId: Long, old: String, new: String, sha: String, size: Long, title: String, activeUri: Uri) {
        db.withTransaction {
            val book = db.books().get(bookId) ?: throw IOException("The book is no longer in the library")
            if (book.fileHash == new) return@withTransaction
            if (book.fileHash !in setOf(old, new)) throw IOException("The book identity changed during adoption: $title")
            val digest = digestOf(activeUri, title)
            if (digest.sha256 != sha || digest.size != size) throw IOException("The local file does not match the adopted version: $title")
            db.books().update(book.copy(uri = activeUri.toString(), fileHash = new, fileSize = size))
        }
    }

    /**
     * Re-keys the shared metadata document and the local merge base from the same read. Base
     * revisions of the book's records are recomputed from the rewritten records; a base key with
     * no record (or a deletion proof) aborts the adoption fail-closed.
     */
    private suspend fun rekeyMetadata(mapping: Map<String, String>, title: String) {
        val file = backend.read()
        val document = file?.let { SyncManager.decodeDocument(it.bytes) }
        val state = document?.state ?: SyncState(version = 2)
        val base = SyncManager.loadBase(context)
        val migrated = SyncIdentityMigration.metadata(state, base, mapping, bookHashPattern::matches, recomputeRevisions = true)
        if (migrated.state != state) {
            val encoded = when (val snapshot = document?.folderSnapshot) {
                null -> SyncCodec.encode(migrated.state).toByteArray()
                else -> FolderMetadataSnapshotCodec.encode(FolderMetadataSnapshot(state = migrated.state, revisions = snapshot.revisions))
            }
            backend.write(encoded, file)
        }
        if (base != null && migrated.base != base) SyncManager.saveBase(context, migrated.base!!)
    }

    /** The per-target file base: present and suppressed identities follow the book. */
    private suspend fun rewriteBookFileBase(mapping: Map<String, String>) {
        BookFileSync.remapBaseIdentity(context, syncId, mapping)
    }

    private fun entryName(book: BookEntity): String {
        val extensions = runCatching { BookFormat.valueOf(book.format).extensions }.getOrDefault(emptyList())
        val fallbackExt = extensions.firstOrNull() ?: "bin"
        val displayName = Files.displayName(context, Uri.parse(book.uri))?.takeIf { it.isNotBlank() } ?: book.title
        return BookFileSync.safeName(displayName, extensions, fallbackExt)
    }

    companion object {
        internal val bookHashPattern = Regex("[0-9a-f]{40}:[0-9]+")

        internal fun journalFile(context: Context) = File(File(context.filesDir, "sync").apply { mkdirs() }, "adoption-journal.json")

        /** The interrupted adoption, if any; a pending journal blocks ordinary syncs until resumed. */
        internal fun loadJournal(context: Context): Journal? = try {
            val file = journalFile(context)
            if (!file.exists()) null
            else Json { ignoreUnknownKeys = true }.decodeFromString(Journal.serializer(), SyncJson.text(file.readBytes()))
        } catch (_: Exception) { null }
    }
}
