package app.yomu.data.glossary

import android.content.Context
import app.yomu.domain.glossary.GlossaryIndex
import app.yomu.core.database.BookEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.domain.glossary.GlossaryEntry
import app.yomu.domain.glossary.GlossaryKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AuditGlossaryTest {
    private val app = RuntimeEnvironment.getApplication() as Context

    private suspend fun book(db: YomuDatabase, id: Long) = db.books().insert(
        BookEntity(
            id = id, title = "Book $id", sortTitle = "Book $id", authorsText = "", seriesName = null, seriesId = null,
            seriesIndex = null, language = "en", description = null, publisher = null, format = "EPUB",
            uri = "file:///book/$id", isLinked = false, fileSize = 1, fileHash = null, coverPath = null,
            status = "READING", isManga = false, addedAt = 1, lastReadAt = null, progress = 0f,
            readerSettingsJson = null,
        ),
    )


    @Test fun scopedReplace() = runBlocking {
        val db = YomuDatabase.build(app, true)
        try {
            val repo = GlossaryRepository(db)
            book(db, 1)
            book(db, 2)
            repo.save(GlossaryEntry(term = "Original", bookId = 1))
            val json = GlossaryIndex.export(listOf(GlossaryEntry(term = "Incoming", bookId = 2)))
            runCatching { repo.importAny(json, bookId = 1, replace = true) }
            assertTrue(repo.observe(1).first().isNotEmpty())
            assertTrue(repo.observe(2).first().isEmpty())
        } finally { db.close() }
    }

    @Test fun missingBookCannotReplaceExistingRows() = runBlocking {
        val db = YomuDatabase.build(app, true)
        try {
            val repo = GlossaryRepository(db)
            repo.save(GlossaryEntry(term = "Original"))
            val incoming = GlossaryIndex.Parsed(listOf(GlossaryEntry(term = "Unknown", bookId = 99)))
            val preview = repo.preview(incoming, null, true)
            assertTrue(runCatching { repo.confirm(preview) }.isFailure)
            assertEquals("Original", repo.all().single().term)
        } finally { db.close() }
    }

    @Test fun unrelatedText() = runBlocking {
        val db = YomuDatabase.build(app, true)
        try {
            val repo = GlossaryRepository(db)
            repo.save(GlossaryEntry(term = "Original"))
            runCatching { repo.importAny("My grocery list", replace = true) }
            assertEquals("Original", repo.all().single().term)
        } finally { db.close() }
    }

    @Test fun previewIsScopedAndCannotReplaceNewerChanges() = runBlocking {
        val db = YomuDatabase.build(app, true)
        try {
            val repo = GlossaryRepository(db)
            book(db, 1)
            book(db, 2)
            repo.save(GlossaryEntry(term = "Original", bookId = 1))
            repo.save(GlossaryEntry(term = "Other", bookId = 2))
            val parsed = GlossaryIndex.parseImport(GlossaryIndex.export(listOf(GlossaryEntry(term = "Incoming", bookId = 2))))
            val preview = repo.preview(parsed, 1, true)
            assertEquals(1, preview.conflicts)
            assertEquals(1, preview.removed)
            assertEquals("Original", repo.observe(1).first().single().term)
            repo.save(GlossaryEntry(term = "Concurrent", bookId = 1))
            assertTrue(runCatching { repo.confirm(preview) }.isFailure)
            assertEquals(2, repo.observe(1).first().size)
            val result = repo.confirm(repo.preview(parsed, 1, true))
            assertEquals(1, result.added)
            assertEquals("Incoming", repo.observe(1).first().single().term)
            assertEquals("Other", repo.observe(2).first().single().term)
        } finally { db.close() }
    }
}
