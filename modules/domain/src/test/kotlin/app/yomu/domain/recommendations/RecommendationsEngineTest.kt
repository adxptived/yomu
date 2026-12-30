package app.yomu.domain.recommendations

import app.yomu.domain.catalog.ContentPreference
import app.yomu.domain.model.RatingScale
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecommendationsEngineTest {

    @Test
    fun `standard tier labels and weights follow position even for unordered input`() {
        val tiers = listOf(" s ", "A", "B", "c", "D").mapIndexed { i, name ->
            ProfileInputTier(i.toLong(), name, i)
        }
        val prefs = TasteProfileBuilder.resolveTierPreferences(tiers.reversed(), emptyMap())
        assertEquals(
            listOf(TierInfluence.STRONGLY_LIKE, TierInfluence.LIKE, TierInfluence.SLIGHTLY_LIKE,
                TierInfluence.NEUTRAL, TierInfluence.DISLIKE),
            tiers.map { prefs.getValue(it.id).influence },
        )
        assertEquals(listOf(1.0, 0.7, 0.3, 0.0, -0.6), tiers.map { prefs.getValue(it.id).weight })
        assertTrue(prefs.values.none { it.manual })
    }

    @Test
    fun `restoring one standard tier keeps all other overrides`() {
        val tiers = listOf("S", "A", "B", "C", "D").mapIndexed { i, name -> ProfileInputTier(i.toLong(), name, i) }
        val overrides = mapOf(0L to TierInfluence.NEUTRAL, 4L to TierInfluence.LIKE)
        val edited = TasteProfileBuilder.resolveTierPreferences(tiers, overrides)
        assertEquals(0.0, edited.getValue(0L).weight)
        assertEquals(0.7, edited.getValue(4L).weight)
        val restored = TasteProfileBuilder.resolveTierPreferences(tiers, overrides - 4L)
        assertEquals(edited.getValue(0L), restored.getValue(0L))
        assertFalse(restored.getValue(4L).manual)
        assertEquals(TierInfluence.DISLIKE, restored.getValue(4L).influence)
        assertEquals(-0.6, restored.getValue(4L).weight)
    }

    @Test
    fun `custom tiers preserve continuous weights and only explicit overrides are manual`() {
        val tiers = listOf("Best", "Okay", "Other").mapIndexed { i, name -> ProfileInputTier(i.toLong(), name, i) }
        val automatic = TasteProfileBuilder.resolveTierPreferences(tiers, emptyMap())
        assertEquals(listOf(0.8, 0.4, 0.0), tiers.map { automatic.getValue(it.id).weight })
        assertTrue(automatic.values.all { it.influence == null })
        val edited = TasteProfileBuilder.resolveTierPreferences(tiers, mapOf(1L to TierInfluence.IGNORE))
        assertEquals(TierInfluence.IGNORE, edited.getValue(1L).influence)
        assertTrue(edited.getValue(1L).manual)
        assertEquals(automatic.getValue(0L), edited.getValue(0L))
        val single = TasteProfileBuilder.resolveTierPreferences(tiers.take(1), emptyMap())
        assertEquals(TierInfluence.NEUTRAL, single.getValue(0L).influence)
        assertEquals(0.0, single.getValue(0L).weight)
    }

    private val nowMs = 1_800_000_000_000L
    private val dayMs = 24L * 60L * 60L * 1000L

    @Test
    fun `different tastes on identical pool produce different top picks and accurate reasons`() {
        val pool = listOf(
            candidate("det1", "Midnight Clue", "A. Doyle", listOf("Detective", "Mystery")),
            candidate("rom1", "Spring Letters", "J. Austen", listOf("Romance", "Drama")),
            candidate("sci1", "Orbital Drift", "I. Asimov", listOf("Sci-Fi")),
        )

        val detectiveProfile = TasteProfileBuilder.build(
            generation = 1,
            nowMs = nowMs,
            tagPreferences = listOf(TagPreference("detective", TagPreferenceState.LIKED)),
            works = emptyList(),
            sessions = emptyList(),
            tiers = emptyList(),
            tierOverrides = emptyMap(),
            anchoredWorkIdentities = emptySet(),
            excludedFromAnalysisIdentities = emptySet(),
            hiddenWorkIdentities = emptySet(),
            useHistory = true,
        )

        val romanceProfile = TasteProfileBuilder.build(
            generation = 1,
            nowMs = nowMs,
            tagPreferences = listOf(TagPreference("romance", TagPreferenceState.LIKED)),
            works = emptyList(),
            sessions = emptyList(),
            tiers = emptyList(),
            tierOverrides = emptyMap(),
            anchoredWorkIdentities = emptySet(),
            excludedFromAnalysisIdentities = emptySet(),
            hiddenWorkIdentities = emptySet(),
            useHistory = true,
        )

        val detFeed = RecommendationScorer.scoreAndAssemble(detectiveProfile, pool, "2026-12-26", nowMs)
        val romFeed = RecommendationScorer.scoreAndAssemble(romanceProfile, pool, "2026-12-26", nowMs)

        assertEquals("catalog:1:det1", detFeed.hero?.workIdentity)
        assertEquals("catalog:1:rom1", romFeed.hero?.workIdentity)
        assertTrue(detFeed.hero!!.reasons.any { it.kind == RecommendationReasonKind.MANUAL_GENRE && it.detail == "detective" })
        assertTrue(romFeed.hero!!.reasons.any { it.kind == RecommendationReasonKind.MANUAL_GENRE && it.detail == "romance" })
    }

    @Test
    fun `rating scales 5-5, 10-10, 100-100 are equivalent and rating vs tier conflict is excluded`() {
        assertEquals(100, RatingScale.fromStars5(5))
        assertEquals(100, RatingScale.fromScore10(10))
        assertEquals(1.0, TasteProfileBuilder.normalizeScore100(100), 1e-6)
        assertEquals(0.0, TasteProfileBuilder.normalizeScore100(60), 1e-6)
        assertTrue(TasteProfileBuilder.normalizeScore100(20) < -0.5)

        val tiers = listOf(
            ProfileInputTier(1, "S", 0),
            ProfileInputTier(2, "A", 1),
            ProfileInputTier(3, "B", 2),
            ProfileInputTier(4, "C", 3),
            ProfileInputTier(5, "D", 4),
        )
        val works = listOf(
            // Conflict: 100/100 score (+1.0) vs D tier (-0.6)
            ProfileInputWork(
                workIdentity = "local:conflict",
                title = "Conflicted Book",
                author = "Author",
                genres = listOf("Fantasy"),
                content = "BOOK",
                score100 = 100,
                tierId = 5,
            ),
            // Legacy 5-star book without work_ratings row
            ProfileInputWork(
                workIdentity = "local:legacy5",
                title = "Legacy Five Star",
                author = "Author 2",
                genres = listOf("Sci-Fi"),
                content = "BOOK",
                score100 = 0,
                legacyStars5 = 5,
            ),
        )

        val profile = TasteProfileBuilder.build(
            generation = 1,
            nowMs = nowMs,
            tagPreferences = emptyList(),
            works = works,
            sessions = emptyList(),
            tiers = tiers,
            tierOverrides = emptyMap(),
            anchoredWorkIdentities = emptySet(),
            excludedFromAnalysisIdentities = emptySet(),
            hiddenWorkIdentities = emptySet(),
            useHistory = true,
        )

        assertEquals(1, profile.conflicts.size)
        assertEquals("local:conflict", profile.conflicts.first().workIdentity)
        assertFalse(profile.positiveExamples.any { it.workIdentity == "local:conflict" })
        assertTrue(profile.positiveExamples.any { it.workIdentity == "local:legacy5" && it.weight == 1.0 })
    }

    @Test
    fun `audio 2 days x 10 min with zero pages counts while single 2 min session does not`() {
        val works = listOf(
            ProfileInputWork("local:audio_good", "Good Audio", "Narrator", listOf("Fantasy"), "AUDIO", isAudio = true),
            ProfileInputWork("local:audio_short", "Short Audio", "Narrator", listOf("Horror"), "AUDIO", isAudio = true),
        )
        val sessions = listOf(
            ProfileInputSession(1, "local:audio_good", nowMs - 3 * dayMs, 10 * 60_000L, pages = 0, chars = 0, isAudio = true),
            ProfileInputSession(2, "local:audio_good", nowMs - 1 * dayMs, 10 * 60_000L, pages = 0, chars = 0, isAudio = true),
            ProfileInputSession(3, "local:audio_short", nowMs - 1 * dayMs, 2 * 60_000L, pages = 0, chars = 0, isAudio = true),
        )

        val profile = TasteProfileBuilder.build(
            generation = 1,
            nowMs = nowMs,
            tagPreferences = emptyList(),
            works = works,
            sessions = sessions,
            tiers = emptyList(),
            tierOverrides = emptyMap(),
            anchoredWorkIdentities = emptySet(),
            excludedFromAnalysisIdentities = emptySet(),
            hiddenWorkIdentities = emptySet(),
            useHistory = true,
        )

        assertTrue(profile.positiveExamples.any { it.workIdentity == "local:audio_good" })
        assertFalse(profile.positiveExamples.any { it.workIdentity == "local:audio_short" })
    }

    @Test
    fun `disabled intervals and reset boundary snapshots block pre-reset signals until changed`() {
        val resetAt = nowMs - 5 * dayMs
        val works = listOf(
            ProfileInputWork("w:old", "Old Rated", "A", listOf("Fantasy"), "NOVEL", score100 = 100, updatedAtMs = resetAt - dayMs),
            ProfileInputWork("w:changed", "Re-rated", "B", listOf("Sci-Fi"), "NOVEL", score100 = 90, updatedAtMs = nowMs - dayMs),
        )
        val snapshots = mapOf(
            "w:old" to SignalSnapshotRecord("w:old", score100 = 100, tierId = null, isLocalFavorite = false),
            "w:changed" to SignalSnapshotRecord("w:changed", score100 = 80, tierId = null, isLocalFavorite = false),
        )
        val sessions = listOf(
            // Session during a disabled interval -> must be ignored!
            ProfileInputSession(10, "w:old", nowMs - 2 * dayMs, 15 * 60_000L, pages = 20, chars = 0, isAudio = false),
        )
        val disabledIntervals = listOf(DisabledInterval(startMs = nowMs - 3 * dayMs, endMs = nowMs - 1 * dayMs))

        val profile = TasteProfileBuilder.build(
            generation = 2,
            nowMs = nowMs,
            tagPreferences = emptyList(),
            works = works,
            sessions = sessions,
            tiers = emptyList(),
            tierOverrides = emptyMap(),
            anchoredWorkIdentities = emptySet(),
            excludedFromAnalysisIdentities = emptySet(),
            hiddenWorkIdentities = emptySet(),
            useHistory = true,
            resetBoundaryMs = resetAt,
            signalSnapshots = snapshots,
            disabledIntervals = disabledIntervals,
        )

        assertFalse(profile.positiveExamples.any { it.workIdentity == "w:old" })
        assertTrue(profile.positiveExamples.any { it.workIdentity == "w:changed" })
    }

    @Test
    fun `eligibility enforces strict untagged gating, excluded tags, OPDS nav, NSFW, and volume ordering`() {
        val variants = listOf(
            variant("v1", "Good Fantasy", genres = listOf("Fantasy")),
            variant("v2", "Magic + Sea", genres = listOf("Magic", "Sea Travel")),
            variant("v3", "Untagged Work", genres = emptyList()),
            variant("v4", "OPDS Folder", genres = listOf("Fantasy"), isNavigation = true),
            variant("v5", "Adult Title", genres = listOf("Fantasy"), isNsfw = true),
            variant("v6", "Series Vol 2", genres = listOf("Fantasy"), seriesKey = "chronicles", volumeNumber = 2f),
        )

        val policy = EligibilityPolicy(
            contentPreference = ContentPreference.SAFE,
            excludedTags = setOf("sea travel"),
            earliestUnreadVolumeBySeries = mapOf("chronicles" to 1f),
        )

        val result = EligibilityFilter.filterVariants(variants, policy)
        assertEquals(listOf("catalog:1:v1"), result.eligibleVariants.map { it.workIdentity })
        assertEquals(1, result.skippedUntaggedCount)
    }

    @Test
    fun `edition grouper merges confirmed translations but never merges manga with novel or different volumes`() {
        val vRu = variant("ru1", "Salt of Skies", author = "Mira Vey", sourceId = 1, lang = "ru", content = "NOVEL", externalIds = listOf(ExternalLinkId("anilist", "42")))
        val vEn = variant("en1", "Salt of Skies", author = "Mira Vey", sourceId = 2, lang = "en", content = "NOVEL", externalIds = listOf(ExternalLinkId("anilist", "42")))
        val vManga = variant("mg1", "Salt of Skies", author = "Mira Vey", sourceId = 3, lang = "en", content = "MANGA", externalIds = listOf(ExternalLinkId("anilist", "42")))
        val vVol2 = variant("ru2", "Salt of Skies", author = "Mira Vey", sourceId = 4, lang = "ru", content = "NOVEL", volumeNumber = 2f)
        val vVol1 = variant("ru1b", "Salt of Skies", author = "Mira Vey", sourceId = 5, lang = "ru", content = "NOVEL", volumeNumber = 1f)

        val grouped = WorkEditionGrouper.group(
            variants = listOf(vRu, vEn, vManga, vVol1, vVol2),
            preferredLanguages = setOf("ru"),
        )

        // vRu + vEn + vVol1 merge (novel, compatible volume), vManga stays separate, vVol2 stays separate!
        assertEquals(3, grouped.size)
        val novelGroup = grouped.first { it.content == "NOVEL" && it.variants.size >= 2 }
        assertEquals("ru", novelGroup.primaryVariant.language)
        assertTrue(grouped.any { it.content == "MANGA" && it.variants.size == 1 })
        assertTrue(grouped.any { it.volumeNumber == 2f && it.variants.size == 1 })
    }

    @Test
    fun `genre filter planner picks MangaDex Detective and skips NovelBin Mystery and LibriVox Language`() {
        val sources = listOf(
            GenreFilterSourceCandidate(
                sourceId = 1,
                sourceName = "MangaDex",
                groupKey = "g:mangadex",
                lang = "ru",
                pinned = true,
                hasCachedCards = false,
                supportsSearch = true,
                genreOptions = listOf(SourceGenreFilterOption("cb:detective_id", "Detective", "Genres")),
            ),
            GenreFilterSourceCandidate(
                sourceId = 2,
                sourceName = "NovelBin",
                groupKey = "g:novelbin",
                lang = "en",
                pinned = false,
                hasCachedCards = false,
                supportsSearch = true,
                genreOptions = listOf(SourceGenreFilterOption("sel:Genre:1:mystery", "Mystery", "Genre")),
            ),
            GenreFilterSourceCandidate(
                sourceId = 3,
                sourceName = "LibriVox",
                groupKey = "g:librivox",
                lang = "en",
                pinned = false,
                hasCachedCards = false,
                supportsSearch = true,
                genreOptions = listOf(SourceGenreFilterOption("sel:Language:1:en", "Detective", "Language")),
            ),
        )

        val plan = GenreFilterPlanner.plan("detective", sources)
        assertEquals(1, plan.targets.size)
        assertEquals("MangaDex", plan.targets.first().sourceName)
        assertEquals("cb:detective_id", plan.targets.first().filterKey)
    }

    @Test
    fun `recomputeStreamTail preserves current card and re-ranks only tail`() {
        val c1 = candidate("w1", "Current Card", "A1", listOf("Fantasy"))
        val c2 = candidate("w2", "Tail Romance", "A2", listOf("Romance"))
        val c3 = candidate("w3", "Tail Detective", "A3", listOf("Detective"))

        val initialProfile = TasteProfileBuilder.build(
            1, nowMs, emptyList(), emptyList(), emptyList(), emptyList(), emptyMap(),
            emptySet(), emptySet(), emptySet(), true,
        )
        val initialSnap = RecommendationScorer.scoreAndAssemble(initialProfile, listOf(c1, c2, c3), "2026-12-26", nowMs)
        val queue = initialSnap.streamQueue
        assertEquals(3, queue.size)

        val updatedProfile = TasteProfileBuilder.build(
            2, nowMs,
            listOf(TagPreference("detective", TagPreferenceState.LIKED)),
            emptyList(), emptyList(), emptyList(), emptyMap(),
            emptySet(), emptySet(), emptySet(), true,
        )
        val candMap = listOf(c1, c2, c3).associateBy { it.workIdentity }
        val recomputed = RecommendationScorer.recomputeStreamTail(
            currentQueue = queue,
            currentIndex = 0,
            updatedProfile = updatedProfile,
            candidatesByIdentity = candMap,
            bookmarkedWorkIdentities = emptySet(),
            offlineMode = false,
        )

        assertEquals(queue[0].workIdentity, recomputed[0].workIdentity)
        assertEquals("catalog:1:w3", recomputed[1].workIdentity)
        assertNotEquals(recomputed[1].workIdentity, recomputed[2].workIdentity)
    }

    @Test
    fun `wildcard all languages and ISO-639-2 or full language names pass eligibility`() {
        val variants = listOf(
            variant("g1", "Crime and Punishment", lang = "en", genres = listOf("Crime -- Psychological aspects -- Fiction")),
            variant("ol1", "War and Peace", lang = "rus", genres = listOf("Historical fiction")),
            variant("lv1", "Sherlock Holmes", lang = "English", genres = listOf("Crime & Mystery Fiction")),
        )

        // Default SourceManager.ALL_LANGUAGES = "*" must NOT wipe out remote candidates!
        val wildcardResult = EligibilityFilter.filterVariants(
            variants,
            EligibilityPolicy(allowedLanguages = setOf("*")),
        )
        assertEquals(3, wildcardResult.eligibleVariants.size)

        // Explicit ISO-639-1 filter ("en", "ru") must match "en", "rus", and "English".
        val explicitResult = EligibilityFilter.filterVariants(
            variants,
            EligibilityPolicy(allowedLanguages = setOf("en", "ru")),
        )
        assertEquals(3, explicitResult.eligibleVariants.size)
    }

    @Test
    fun `strict mode accepts genre-expanded items via fromSearchFilterTag and merges cross-language tags`() {
        val expanded = variant("e1", "Expanded Novel", genres = emptyList()).copy(fromSearchFilterTag = "fantasy")
        val strict = EligibilityFilter.filterVariants(
            listOf(expanded),
            EligibilityPolicy(contentPreference = ContentPreference.SAFE),
        )
        assertEquals(1, strict.eligibleVariants.size)
        assertEquals(0, strict.skippedUntaggedCount)

        val vRu = variant("ru1", "Dual Edition", author = "Author X", sourceId = 1, lang = "ru", genres = listOf("Фэнтези", "Детектив"))
        val vEn = variant("en1", "Dual Edition", author = "Author X", sourceId = 2, lang = "en", genres = listOf("Fantasy", "Psychological"))
        val grouped = WorkEditionGrouper.group(listOf(vRu, vEn), preferredLanguages = setOf("*"))
        assertEquals(1, grouped.size)
        // "Фэнтези" and "Fantasy" combine into one tag while keeping "Детектив" and "Psychological".
        assertEquals(3, grouped.single().mergedGenres.size)
    }

    @Test
    fun `shared author reason uses author name instead of tier name and cold start favors preferred content`() {
        val tiers = listOf(ProfileInputTier(1, "S", 0))
        val works = listOf(
            ProfileInputWork(
                workIdentity = "local:fav",
                title = "The Idiot",
                author = "Fyodor Dostoevsky",
                genres = listOf("Psychological", "Classics"),
                content = "BOOK",
                tierId = 1,
                description = "A deeply psychological Russian classic exploring morality, guilt, and redemption in Saint Petersburg.",
            ),
        )
        val profile = TasteProfileBuilder.build(
            generation = 1,
            nowMs = nowMs,
            tagPreferences = emptyList(),
            works = works,
            sessions = emptyList(),
            tiers = tiers,
            tierOverrides = mapOf(1L to TierInfluence.STRONGLY_LIKE),
            anchoredWorkIdentities = emptySet(),
            excludedFromAnalysisIdentities = emptySet(),
            hiddenWorkIdentities = emptySet(),
            useHistory = true,
        )
        val cSameAuthor = candidate(
            "dost1",
            "Crime and Punishment",
            "Fyodor Dostoevsky",
            listOf("Crime -- Psychological aspects -- Fiction"),
        )
        val feed = RecommendationScorer.scoreAndAssemble(profile, listOf(cSameAuthor), "2026-12-30", nowMs)
        val hero = feed.hero!!
        val sharedAuthorReason = hero.reasons.firstOrNull { it.kind == RecommendationReasonKind.SHARED_AUTHOR }
        assertTrue(sharedAuthorReason != null, "Expected SHARED_AUTHOR reason")
        assertEquals("Fyodor Dostoevsky", sharedAuthorReason!!.detail)
        assertTrue(hero.mergedGenres.isNotEmpty())

        // Cold-start prefers user's preferredContentTypes ("BOOK") over non-preferred ("MANGA")
        val emptyProfile = TasteProfileBuilder.build(
            1, nowMs, emptyList(), emptyList(), emptyList(), emptyList(), emptyMap(),
            emptySet(), emptySet(), emptySet(), true,
        )
        val bookCand = candidate("b1", "Book Pick", "Auth", listOf("Fantasy")).copy(content = "BOOK")
        val mangaCand = candidate("m1", "Manga Pick", "Auth", listOf("Fantasy")).copy(content = "MANGA")
        val coldFeed = RecommendationScorer.scoreAndAssemble(
            profile = emptyProfile,
            candidates = listOf(mangaCand, bookCand),
            dayKey = "2026-12-30",
            nowMs = nowMs,
            preferredContentTypes = setOf("BOOK"),
        )
        assertEquals(bookCand.workIdentity, coldFeed.hero?.workIdentity)
    }

    private fun variant(
        url: String,
        title: String,
        author: String? = "Author",
        genres: List<String> = listOf("Fantasy"),
        sourceId: Long = 1L,
        lang: String = "en",
        content: String = "NOVEL",
        isNsfw: Boolean = false,
        isNavigation: Boolean = false,
        seriesKey: String? = null,
        volumeNumber: Float? = null,
        externalIds: List<ExternalLinkId> = emptyList(),
    ) = EditionVariant(
        variantKey = "$sourceId:$url",
        workIdentity = WorkIdentityResolver.forCatalog(sourceId, url),
        sourceId = sourceId,
        sourceName = "Source $sourceId",
        url = url,
        title = title,
        author = author,
        language = lang,
        content = content,
        genres = genres,
        isNsfw = isNsfw,
        isNavigation = isNavigation,
        seriesKey = seriesKey,
        volumeNumber = volumeNumber,
        externalIds = externalIds,
        fetchedAtMs = nowMs,
    )

    private fun candidate(
        url: String,
        title: String,
        author: String,
        genres: List<String>,
    ): RecommendationCandidate {
        val v = variant(url = url, title = title, author = author, genres = genres)
        return RecommendationCandidate(
            workIdentity = v.workIdentity,
            primaryVariant = v,
            variants = listOf(v),
            mergedGenres = genres,
            title = title,
            author = author,
            description = "An engaging story about $title.",
            content = v.content,
        )
    }
}
