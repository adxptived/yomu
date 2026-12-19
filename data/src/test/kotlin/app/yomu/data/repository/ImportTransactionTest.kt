package app.yomu.data.repository

import android.database.sqlite.SQLiteFullException
import androidx.room.Room
import app.yomu.core.database.YomuDatabase
import app.yomu.domain.model.Highlight
import app.yomu.domain.model.Locator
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
class ImportTransactionTest {
    @Test
    fun fullDiskRollsBackPreviousBatchAndRetryDeduplicatesPerBook() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), YomuDatabase::class.java).build()
        try {
            val repo = AnnotationRepositoryImpl(db)
            val row = Highlight(bookId = 1L, locator = Locator(), text = "example")
            val failure = runCatching {
                repo.importTransaction {
                    repo.importHighlights(listOf(row))
                    throw SQLiteFullException("second batch")
                }
            }.exceptionOrNull()
            assertTrue(failure is SQLiteFullException)
            assertTrue(db.annotations().allHighlights().isEmpty())
            repo.importTransaction {
                assertEquals(1, repo.importHighlights(listOf(row, row)))
                assertEquals(1, repo.importHighlights(listOf(row, row.copy(bookId = 2))))
            }
            assertEquals(setOf(1L, 2L), db.annotations().allHighlights().map { it.bookId }.toSet())
        } finally {
            db.close()
        }
    }
}
