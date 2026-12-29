package app.yomu.data.catalog

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BookInfoLookupTest {

    @Test
    fun scoreCandidate_acceptsExactAndAuthorMatches_rejectsUnrelated() {
        val exact = BookInfoLookup.scoreCandidate(
            queryTitle = "Dune",
            queryAuthor = "Frank Herbert",
            candidateTitle = "Dune",
            candidateAuthors = listOf("Frank Herbert"),
        )
        val unrelated = BookInfoLookup.scoreCandidate(
            queryTitle = "Dune",
            queryAuthor = "Frank Herbert",
            candidateTitle = "Cooking with Herbs",
            candidateAuthors = listOf("Jane Doe"),
        )
        assertTrue("Exact match should score high ($exact)", exact >= 1.2f)
        assertEquals(0f, unrelated, 0.001f)
    }

    @Test
    fun normalizeAuthor_convertsInvertedGutenbergFormat() {
        assertEquals("Leo Tolstoy", BookInfoLookup.normalizeAuthor("Tolstoy, Leo, graf"))
        assertEquals("Фрэнк Герберт", BookInfoLookup.normalizeAuthor("Фрэнк Герберт"))
    }

    @Test
    fun mergeScoredInfos_combinesBestFieldsAcrossProviders() {
        val google = BookInfoLookup.ScoredInfo(
            info = BookOnlineInfo(
                provider = "Google Books",
                title = "Дюна",
                authors = listOf("Фрэнк Герберт"),
                year = 2020,
                pages = 704,
                publisher = "АСТ",
                description = "Подробное описание великого научно-фантастического романа о планете Арракис.",
                coverUrl = "https://books.google.com/thumb.jpg",
                isbn = "9785171183660",
                language = "ru",
            ),
            score = 1.3f,
            coverPriority = 1,
        )
        val apple = BookInfoLookup.ScoredInfo(
            info = BookOnlineInfo(
                provider = "Apple Books",
                title = "Дюна",
                authors = listOf("Фрэнк Герберт"),
                year = 2021,
                rating = 4.8f,
                ratingsCount = 1250,
                coverUrl = "https://is1-ssl.mzstatic.com/600x600bb.jpg",
                subjects = listOf("Фантастика"),
            ),
            score = 1.28f,
            coverPriority = 3,
        )
        val fantlab = BookInfoLookup.ScoredInfo(
            info = BookOnlineInfo(
                provider = "FantLab",
                title = "Дюна",
                authors = listOf("Фрэнк Герберт"),
                year = 1965,
                rating = 4.3f,
                ratingsCount = 9820,
                series = "Хроники Дюны",
                subjects = listOf("Роман", "Фантастика"),
            ),
            score = 1.35f,
            coverPriority = 2,
        )

        val merged = BookInfoLookup.mergeScoredInfos(listOf(google, apple, fantlab))
        assertNotNull(merged)
        merged!!
        assertEquals("FantLab · Google Books", merged.provider)
        assertEquals(1965, merged.year)
        assertEquals(704, merged.pages)
        assertEquals("АСТ", merged.publisher)
        assertEquals("Хроники Дюны", merged.series)
        assertEquals(4.3f, merged.rating)
        assertEquals(9820, merged.ratingsCount)
        assertEquals("https://is1-ssl.mzstatic.com/600x600bb.jpg", merged.coverUrl)
        assertEquals("9785171183660", merged.isbn)
        assertTrue(merged.description!!.contains("Арракис"))
        assertEquals(listOf("Роман", "Фантастика"), merged.subjects)
    }

    @Test
    fun diskCache_persistsAndHydratesNewInstance() = runBlocking {
        val tmp = File.createTempFile("book_meta_test", ".json")
        tmp.delete()
        try {
            val infoJson = """
                [{"key":"dune|frank herbert","info":{"provider":"Google Books","title":"Dune","year":1965,"pages":688},"atMs":${System.currentTimeMillis()}}]
            """.trimIndent()
            tmp.writeText(infoJson)

            val lookup = BookInfoLookup(client = { OkHttpClient() }, cacheFile = tmp)
            val result = lookup.lookup("Dune", "Frank Herbert")
            assertNotNull(result)
            assertEquals("Dune", result!!.title)
            assertEquals(1965, result.year)
            assertEquals(688, result.pages)
            // Synchronous peek now hits memory cache immediately
            assertEquals(result, lookup.peek("Dune", "Frank Herbert"))
            assertNull(lookup.peek("Nonexistent Book", "Nobody"))
        } finally {
            tmp.delete()
        }
    }
}
