package app.yomu.data.source

import app.yomu.data.source.tsundoku.TsundokuCompat
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionPhase3Test {
    @Test
    fun `ExtensionCrashGuard quarantines after threshold within window and rethrows cancellation`() = runBlocking {
        var now = 1_000L
        val guard = ExtensionCrashGuard(threshold = 3, windowMs = 60_000L, clock = { now })

        // CancellationException never counts as a crash.
        val cancelErr = runCatching {
            guard.guard("ext.cancel") { throw CancellationException("cancelled") }
        }.exceptionOrNull()
        assertTrue(cancelErr is CancellationException)
        assertFalse(guard.isQuarantined("ext.cancel"))

        // 2 crashes do not quarantine yet.
        repeat(2) {
            assertTrue(runCatching { guard.guard("ext.bad") { error("boom $it") } }.isFailure)
            assertFalse(guard.isQuarantined("ext.bad"))
            now += 1_000L
        }

        // 3rd crash within window quarantines the extension.
        val third = runCatching { guard.guard("ext.bad") { error("boom 3") } }.exceptionOrNull()
        assertTrue(third is ExtensionQuarantinedException)
        assertTrue(guard.isQuarantined("ext.bad"))
        assertEquals(3, guard.quarantined.value["ext.bad"]?.crashCount)

        // Subsequent calls fail fast without running the extension.
        var executed = false
        val fastFail = runCatching {
            guard.guard("ext.bad") { executed = true; "ok" }
        }.exceptionOrNull()
        assertTrue(fastFail is ExtensionQuarantinedException)
        assertFalse(executed)

        // Unquarantine restores execution.
        guard.unquarantine("ext.bad")
        assertFalse(guard.isQuarantined("ext.bad"))
        assertEquals("recovered", guard.guard("ext.bad") { "recovered" })
    }

    @Test
    fun `ExtensionInstallMode parses safely with PRIVATE fallback`() {
        assertEquals(ExtensionInstallMode.PRIVATE, ExtensionInstallMode.of(null))
        assertEquals(ExtensionInstallMode.PRIVATE, ExtensionInstallMode.of("unknown"))
        assertEquals(ExtensionInstallMode.PACKAGE_INSTALLER, ExtensionInstallMode.of("package_installer"))
        assertEquals(ExtensionInstallMode.SHIZUKU, ExtensionInstallMode.of("SHIZUKU"))
    }

    @Suppress("unused")
    class FakeTsundokuNovel(
        val url: String,
        val title: String,
        val coverUrl: String,
        val author: String,
        val genres: List<String>,
    )

    @Suppress("unused")
    class FakeTsundokuChapter(val url: String, val name: String, val chapterNumber: Float)

    @Suppress("unused")
    class FakeTsundokuSource {
        fun getId(): Long = 4242L
        fun getName(): String = "FakeTsundoku"
        fun getLang(): String = "en"
        fun getBaseUrl(): String = "https://tsundoku.example"
        fun fetchPopularNovels(page: Int): List<FakeTsundokuNovel> = listOf(
            FakeTsundokuNovel("/novel/1", "Shadow Slave", "https://img/1.jpg", "Guiltythree", listOf("Fantasy", "Action")),
        )
        fun fetchChapterList(url: String): List<FakeTsundokuChapter> = listOf(
            FakeTsundokuChapter("/novel/1/ch1", "Chapter 1: Nightmare", 1f),
        )
        fun fetchChapterContent(url: String): String = "<p>The spell whispered softly in the dark.</p>"
    }

    @Test
    fun `TsundokuSourceAdapter maps novel listing chapters and content under CrashGuard`() = runBlocking {
        val guard = ExtensionCrashGuard(threshold = 2)
        val source = TsundokuCompat.adapt("org.tsundoku.fake", FakeTsundokuSource(), guard)
        assertEquals(4242L, source.id)
        assertEquals("FakeTsundoku", source.name)
        assertEquals(SourceContent.NOVEL, source.content)

        val listing = source.getPopular(1)
        assertEquals(1, listing.items.size)
        assertEquals("Shadow Slave", listing.items.first().title)
        assertEquals(listOf("Fantasy", "Action"), listing.items.first().genres)

        val chapters = source.getChapters(SItem("/novel/1", "Shadow Slave"))
        assertEquals(1, chapters.size)
        assertEquals("Chapter 1: Nightmare", chapters.first().name)

        val text = source.getContent(SChapter("/novel/1/ch1", "Chapter 1"))
        assertTrue(text.contains("spell whispered"))
    }
}
