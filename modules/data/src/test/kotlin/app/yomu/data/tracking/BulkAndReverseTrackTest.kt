package app.yomu.data.tracking

import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackTitleLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BulkAndReverseTrackTest {
    @Test
    fun `TrackSearchResult metadataSummary formats type year chapters and score`() {
        val result = TrackSearchResult(
            remoteId = 101L,
            title = "Berserk",
            altTitle = "ベルセルク",
            url = "https://anilist.co/manga/30002",
            format = "Manga",
            year = 1989,
            totalChapters = 376,
            score = 93f,
            service = TrackService.ANILIST,
        )
        assertEquals("Manga · 1989 · 376 ch · 9.3", result.metadataSummary())
    }

    @Test
    fun `BulkTrackLinker defaultRateLimitMs is positive for every service`() {
        for (service in TrackService.entries) {
            assertTrue(BulkTrackLinker.defaultRateLimitMs(service) > 0L)
        }
    }

    @Test
    fun `TrackTitleLanguage pick respects explicit and auto preferences`() {
        assertEquals(
            "Shingeki no Kyojin",
            TrackTitleLanguage.ROMAJI.pick(romaji = "Shingeki no Kyojin", english = "Attack on Titan", native = "進撃の巨人", russian = "Атака титанов"),
        )
        assertEquals(
            "Attack on Titan",
            TrackTitleLanguage.ENGLISH.pick(romaji = "Shingeki no Kyojin", english = "Attack on Titan", native = "進撃の巨人", russian = "Атака титанов"),
        )
        assertEquals(
            "進撃の巨人",
            TrackTitleLanguage.NATIVE.pick(romaji = "Shingeki no Kyojin", english = "Attack on Titan", native = "進撃の巨人", russian = "Атака титанов"),
        )
        assertEquals(
            "Атака титанов",
            TrackTitleLanguage.RUSSIAN.pick(romaji = "Shingeki no Kyojin", english = "Attack on Titan", native = "進撃の巨人", russian = "Атака титанов"),
        )
        assertEquals(
            "Атака титанов",
            TrackTitleLanguage.AUTO.pick(romaji = "Shingeki no Kyojin", russian = "Атака титанов", deviceLanguage = "ru"),
        )
        assertEquals(
            "Shingeki no Kyojin",
            TrackTitleLanguage.AUTO.pick(romaji = "Shingeki no Kyojin", russian = "Атака титанов", deviceLanguage = "en"),
        )
        assertEquals(TrackTitleLanguage.AUTO, TrackTitleLanguage.of("unknown"))
        assertEquals(TrackTitleLanguage.NATIVE, TrackTitleLanguage.of("native"))
    }
}
