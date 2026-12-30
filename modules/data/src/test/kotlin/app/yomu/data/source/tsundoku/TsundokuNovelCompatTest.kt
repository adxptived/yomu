package app.yomu.data.source.tsundoku

import android.content.pm.ApplicationInfo
import android.content.pm.FeatureInfo
import android.content.pm.PackageInfo
import android.os.Bundle
import app.yomu.data.source.ExtensionFormat
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.tachiyomi.TachiyomiSource
import app.yomu.source.SChapter
import app.yomu.source.SourceContent
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.NovelSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter as TChapter
import eu.kanade.tachiyomi.source.model.SManga as TManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TsundokuNovelCompatTest {
    private class FakeNovelSource : CatalogueSource, NovelSource {
        override val id: Long = 42L
        override val name: String = "Fake Novel"
        override val lang: String = "en"
        override val supportsLatest: Boolean = true
        override suspend fun getPopularManga(page: Int): MangasPage = MangasPage(
            listOf(TManga.create().apply { url = "/n/1"; title = "Test Novel" }),
            false,
        )
        override suspend fun getLatestUpdates(page: Int): MangasPage = getPopularManga(page)
        override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage = getPopularManga(page)
        override suspend fun getMangaUpdate(
            manga: TManga,
            chapters: List<TChapter>,
            fetchDetails: Boolean,
            fetchChapters: Boolean,
        ): SMangaUpdate = SMangaUpdate(manga, chapters)
        override suspend fun getPageList(chapter: TChapter): List<Page> = listOf(Page(0, chapter.url))
        override suspend fun fetchPageText(page: Page): String = "<p>Chapter body for ${page.url}</p>"
    }

    @Test
    fun tachiyomiSourceDetectsNovelSourceAndFetchesChapterText() = runBlocking {
        val adapted = TachiyomiSource(FakeNovelSource(), "eu.kanade.tachiyomi.novelextension.en.fake")
        assertTrue(adapted.isNovel)
        assertEquals(SourceContent.NOVEL, adapted.content)
        val item = adapted.getPopular(1).items.single()
        assertEquals(SourceContent.NOVEL, item.type)
        val html = adapted.getContent(SChapter("/c/1", "Chapter 1"))
        assertEquals("<p>Chapter body for /c/1</p>", html)
    }

    @Test
    fun extensionManagerRecognizesNovelExtensionFeatureAndRewritesTsundokuClass() {
        val pkg = PackageInfo().apply {
            packageName = "app.tsundoku.extension.en.sample"
            reqFeatures = arrayOf(FeatureInfo().apply { name = ExtensionManager.T_NOVEL_FEATURE })
            applicationInfo = ApplicationInfo().apply {
                metaData = Bundle().apply {
                    putString(ExtensionManager.T_NOVEL_META_CLASS, ".SampleNovel")
                }
            }
        }
        assertEquals(ExtensionFormat.TACHIYOMI, ExtensionManager.formatOf(pkg))
        assertEquals(
            "eu.kanade.tachiyomi.extension.en.sample.SampleNovel",
            ExtensionManager.rewriteTsundokuClassName("app.tsundoku.extension.en.sample.SampleNovel"),
        )
        assertNull(ExtensionManager.rewriteTsundokuClassName("eu.kanade.tachiyomi.extension.en.sample.SampleNovel"))
    }
}
