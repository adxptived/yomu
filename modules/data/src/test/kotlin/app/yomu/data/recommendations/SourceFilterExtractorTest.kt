package app.yomu.data.recommendations

import app.yomu.domain.recommendations.GenreFilterPlanner
import app.yomu.domain.recommendations.GenreFilterSourceCandidate
import app.yomu.source.CatalogSource
import app.yomu.source.Filter
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.SourceContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceFilterExtractorTest {

    private class FakeCatalogSource(
        override val id: Long,
        override val name: String,
        override val lang: String,
        override val content: SourceContent,
        private val filterFactory: () -> FilterList,
    ) : CatalogSource {
        override val supportsLatest: Boolean = true
        override suspend fun getPopular(page: Int): ItemsPage = ItemsPage(emptyList(), false)
        override suspend fun getLatest(page: Int): ItemsPage = ItemsPage(emptyList(), false)
        override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage = ItemsPage(emptyList(), false)
        override fun getFilterList(): FilterList = filterFactory()
    }

    @Test
    fun `extracts genre options while ignoring Language, Library, and Sort selects`() {
        val mangaDex = FakeCatalogSource(1, "MangaDex", "ru", SourceContent.MANGA) {
            FilterList(
                Filter.Select("Language", listOf("All", "Russian", "English")),
                Filter.Group(
                    "Tags",
                    listOf(
                        Filter.TriState("Detective", key = "tag-detective-uuid"),
                        Filter.TriState("Fantasy", key = "tag-fantasy-uuid"),
                    ),
                ),
            )
        }
        val novelBin = FakeCatalogSource(2, "NovelBin", "en", SourceContent.NOVEL) {
            FilterList(
                Filter.Select("Genre", listOf("All", "Fantasy", "Mystery"), keys = listOf("", "fantasy", "mystery")),
            )
        }
        val libriVox = FakeCatalogSource(3, "LibriVox", "en", SourceContent.AUDIO) {
            FilterList(
                Filter.Select("Language", listOf("All", "English", "Russian")),
            )
        }
        val audiobookshelf = FakeCatalogSource(4, "Audiobookshelf", "en", SourceContent.AUDIO) {
            FilterList(
                Filter.Select("Library", listOf("All", "Sci-Fi Library")),
            )
        }

        val mdOpts = SourceFilterExtractor.extractGenreOptions(mangaDex)
        val nbOpts = SourceFilterExtractor.extractGenreOptions(novelBin)
        val lvOpts = SourceFilterExtractor.extractGenreOptions(libriVox)
        val absOpts = SourceFilterExtractor.extractGenreOptions(audiobookshelf)

        assertEquals(2, mdOpts.size)
        assertEquals(2, nbOpts.size)
        assertTrue(lvOpts.isEmpty())
        assertTrue(absOpts.isEmpty())

        val plan = GenreFilterPlanner.plan(
            genreKey = "detective",
            sources = listOf(
                GenreFilterSourceCandidate(1, "MangaDex", "g:md", "ru", pinned = true, hasCachedCards = false, supportsSearch = true, genreOptions = mdOpts),
                GenreFilterSourceCandidate(2, "NovelBin", "g:nb", "en", pinned = false, hasCachedCards = false, supportsSearch = true, genreOptions = nbOpts),
            ),
        )
        assertEquals(1, plan.targets.size)
        val target = plan.targets.first()
        assertEquals("MangaDex", target.sourceName)

        // Verify building a fresh FilterList applies ONLY the Detective TriState filter.
        val applied = SourceFilterExtractor.buildSingleGenreFilterList(mangaDex, target.filterKey)
        assertNotNull(applied)
        val triStates = applied!!.leaves().filterIsInstance<Filter.TriState>()
        assertEquals(Filter.TriState.INCLUDE, triStates.first { it.key == "tag-detective-uuid" }.state)
        assertEquals(Filter.TriState.IGNORE, triStates.first { it.key == "tag-fantasy-uuid" }.state)
    }
}
