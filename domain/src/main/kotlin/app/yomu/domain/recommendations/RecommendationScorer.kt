package app.yomu.domain.recommendations

import app.yomu.domain.catalog.GenreMatcher
import java.util.Locale
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pure JVM recommendation scorer, semantic blender, diversity mixer, and shelf assembler.
 *
 * Weights:
 * - 40% manual liked genres/tags (OR matching + small intersection bonus)
 * - 35% similarity to positive works (genres, tag pairs, shared authors, anchors)
 * - 15% recent 14-day interests
 * - 10% preferred format (never standalone basis for a recommendation)
 * Absent profile parts redistribute their share proportionally.
 *
 * Semantic rerank:
 * - Top 60 candidates with description (up to 45 best by rules + up to 15 diverse)
 * - Max cosine similarity against positive examples
 * - Blended 75% base + 25% semantic when available
 *
 * Mix per 10 slots: 7 STRONG, 2 ADJACENT, 1 DISCOVERY.
 */
object RecommendationScorer {

    const val SEMANTIC_TOP_BY_RULES = 45
    const val SEMANTIC_DIVERSE_EXTRA = 15
    const val MAX_NEGATIVE_PENALTY = 0.30
    const val IMPRESSION_COOLDOWN_MS = 7L * 24L * 60L * 60L * 1000L

    fun scoreAndAssemble(
        profile: TasteProfile,
        candidates: List<RecommendationCandidate>,
        dayKey: String,
        nowMs: Long,
        recentImpressionsMs: Map<String, Long> = emptyMap(),
        bookmarkedWorkIdentities: Set<String> = emptySet(),
        offlineMode: Boolean = false,
        skippedUntaggedCount: Int = 0,
        candidateEmbeddings: Map<String, FloatArray> = emptyMap(),
        positiveExampleEmbeddings: Map<String, FloatArray> = emptyMap(),
        activeGenreFilter: String? = null,
    ): RecommendationFeedSnapshot {
        val coveredSourceIds = candidates
            .flatMap { it.variants }
            .filter { !it.isLocal }
            .map { it.sourceId }
            .toSet()

        val filteredByActiveGenre = if (activeGenreFilter != null) {
            val targetCanonical = TasteProfileBuilder.canonicalizeTag(activeGenreFilter)
            candidates.filter { c ->
                c.mergedGenres.any { TasteProfileBuilder.canonicalizeTag(it) == targetCanonical } ||
                    c.primaryVariant.fromSearchFilterTag?.let { TasteProfileBuilder.canonicalizeTag(it) == targetCanonical } == true
            }
        } else {
            candidates
        }

        val libraryCandidates = filteredByActiveGenre.filter { it.isLibraryUnread }
        val discoveryCandidates = filteredByActiveGenre.filter { !it.isLibraryUnread }

        val isColdStart = profile.isEmpty
        val hasHistoryOnly = !profile.hasExplicitSignals && profile.hasHistorySignals

        // 1. Base scoring for all non-library candidates.
        val scoredBase = discoveryCandidates.map { candidate ->
            scoreCandidateBase(
                candidate = candidate,
                profile = profile,
                isColdStart = isColdStart,
                bookmarked = candidate.workIdentity in bookmarkedWorkIdentities,
                offlineMode = offlineMode,
            )
        }

        // 2. Optional semantic rerank on top 45 + 15 diverse candidates with description.
        val scoredWithSemantic = applySemanticRerank(
            items = scoredBase,
            profile = profile,
            candidateEmbeddings = candidateEmbeddings,
            positiveExampleEmbeddings = positiveExampleEmbeddings,
        )

        // 3. Apply 7-day impression cooldown (soft demotion so unseen items lead).
        val orderedPool = applyDiversityAndCooldown(
            items = scoredWithSemantic,
            nowMs = nowMs,
            recentImpressionsMs = recentImpressionsMs,
            isColdStart = isColdStart,
        )

        // 4. Hero + Hero alternatives (for "Другие" shuffle).
        val hero = orderedPool.firstOrNull()
        val heroAlternatives = orderedPool.drop(1).take(5)

        // 5. Primary "For your interests" list (up to 10 items, excluding hero to avoid immediate duplicate).
        val primaryItems = orderedPool.drop(if (hero != null) 1 else 0).take(10)
        val usedIdentities = HashSet<String>().apply {
            hero?.let { add(it.workIdentity) }
            primaryItems.forEach { add(it.workIdentity) }
        }

        // 6. Up to 3 non-empty thematic shelves (>= 3 items each, no duplicates across shelves).
        val remaining = orderedPool.filter { it.workIdentity !in usedIdentities }
        val shelves = buildThematicShelves(
            profile = profile,
            remaining = remaining,
            usedIdentities = usedIdentities,
        ).toMutableList()

        // 7. Optional "Already in library" shelf for unread/unstarted/unrated local books.
        if (libraryCandidates.isNotEmpty()) {
            val libraryItems = libraryCandidates.map { c ->
                scoreCandidateBase(
                    candidate = c,
                    profile = profile,
                    isColdStart = isColdStart,
                    bookmarked = true,
                    offlineMode = offlineMode,
                    forceLibraryUnread = true,
                )
            }.sortedByDescending { it.score }
            if (libraryItems.isNotEmpty()) {
                shelves.add(
                    RecommendationShelf(
                        id = "shelf:already_in_library",
                        kind = RecommendationShelfKind.ALREADY_IN_LIBRARY,
                        titleKey = "already_in_library",
                        items = libraryItems.take(12),
                    ),
                )
            }
        }

        // 8. Stream queue (TikTok-style vertical feed): full ranked pool + library unread tail if needed.
        val streamQueue = orderedPool

        return RecommendationFeedSnapshot(
            generation = profile.generation,
            dayKey = dayKey,
            hero = hero,
            heroAlternatives = heroAlternatives,
            primaryItems = primaryItems,
            shelves = shelves,
            streamQueue = streamQueue,
            skippedUntaggedCount = skippedUntaggedCount,
            coveredSourceIds = coveredSourceIds,
            isColdStart = isColdStart,
            hasProfileSignals = !isColdStart,
            hasHistoryOnly = hasHistoryOnly,
        )
    }

    /**
     * Recomputes ONLY the tail of the Stream queue after [currentIndex] when the user taps
     * "More like this", keeping the current card and already-passed cards untouched.
     */
    fun recomputeStreamTail(
        currentQueue: List<RecommendationItem>,
        currentIndex: Int,
        updatedProfile: TasteProfile,
        candidatesByIdentity: Map<String, RecommendationCandidate>,
        bookmarkedWorkIdentities: Set<String>,
        offlineMode: Boolean,
    ): List<RecommendationItem> {
        if (currentQueue.isEmpty() || currentIndex < 0 || currentIndex >= currentQueue.lastIndex) {
            return currentQueue
        }
        val head = currentQueue.subList(0, currentIndex + 1)
        val tailIdentities = currentQueue.subList(currentIndex + 1, currentQueue.size)
            .map { it.workIdentity }
        val rescoredTail = tailIdentities.mapNotNull { id ->
            val candidate = candidatesByIdentity[id] ?: return@mapNotNull null
            scoreCandidateBase(
                candidate = candidate,
                profile = updatedProfile,
                isColdStart = updatedProfile.isEmpty,
                bookmarked = id in bookmarkedWorkIdentities,
                offlineMode = offlineMode,
            )
        }.sortedWith(compareByDescending<RecommendationItem> { it.score }.thenBy { it.workIdentity })
        return head + rescoredTail
    }

    private fun scoreCandidateBase(
        candidate: RecommendationCandidate,
        profile: TasteProfile,
        isColdStart: Boolean,
        bookmarked: Boolean,
        offlineMode: Boolean,
        forceLibraryUnread: Boolean = false,
    ): RecommendationItem {
        val isOfflineUnavailable = offlineMode &&
            candidate.primaryVariant.availability != EditionAvailability.ON_DEVICE

        if (isColdStart) {
            val freshness = (candidate.primaryVariant.fetchedAtMs.coerceAtLeast(0L) % 1_000_000L) / 1_000_000.0
            val reason = if (forceLibraryUnread) {
                RecommendationReason(RecommendationReasonKind.LIBRARY_UNREAD, "library_unread")
            } else {
                RecommendationReason(RecommendationReasonKind.NEUTRAL_FRESH, "neutral_fresh")
            }
            return RecommendationItem(
                workIdentity = candidate.workIdentity,
                primaryVariant = candidate.primaryVariant,
                variants = candidate.variants,
                score = 0.5 + freshness * 0.1,
                baseScore = 0.5 + freshness * 0.1,
                bucket = if (forceLibraryUnread) RecommendationBucket.LIBRARY_UNREAD else RecommendationBucket.NEUTRAL,
                reasons = listOf(reason),
                isBookmarked = bookmarked,
                isAnchored = false,
                isOfflineUnavailable = isOfflineUnavailable,
            )
        }

        val canonicalGenres = candidate.mergedGenres
            .map { TasteProfileBuilder.canonicalizeTag(it) }
            .filter { it.isNotEmpty() }
            .distinct()
        val normAuthor = WorkIdentityResolver.normalizeAuthor(candidate.author)
        val fmt = candidate.content.uppercase(Locale.ROOT)

        // Component availability for weight redistribution.
        val hasManualPart = profile.likedTags.isNotEmpty()
        val hasPositivePart = profile.positiveExamples.isNotEmpty()
        val hasRecentPart = profile.recentGenreWeights.isNotEmpty() || profile.recentAuthorWeights.isNotEmpty()
        val hasFormatPart = profile.formatWeights.isNotEmpty()

        val rawWManual = if (hasManualPart) 0.40 else 0.0
        val rawWPositive = if (hasPositivePart) 0.35 else 0.0
        val rawWRecent = if (hasRecentPart) 0.15 else 0.0
        val rawWFormat = if (hasFormatPart) 0.10 else 0.0
        val weightSum = (rawWManual + rawWPositive + rawWRecent + rawWFormat).coerceAtLeast(1e-6)

        val wManual = rawWManual / weightSum
        val wPositive = rawWPositive / weightSum
        val wRecent = rawWRecent / weightSum
        val wFormat = rawWFormat / weightSum

        val reasons = ArrayList<RecommendationReason>()

        // 1. Manual genres (OR logic + small intersection bonus).
        val matchedManual = canonicalGenres.filter { it in profile.likedTags }
        val manualScore = if (matchedManual.isNotEmpty()) {
            val base = 0.72
            val intersectionBonus = ((matchedManual.size - 1) * 0.14).coerceAtMost(0.28)
            reasons.add(
                RecommendationReason(
                    kind = RecommendationReasonKind.MANUAL_GENRE,
                    labelKey = matchedManual.first(),
                    detail = matchedManual.first(),
                    weight = (base + intersectionBonus) * wManual,
                ),
            )
            (base + intersectionBonus).coerceAtMost(1.0)
        } else {
            // Weak genre-section provenance if no explicit card tags.
            val weakTag = candidate.primaryVariant.fromSearchFilterTag?.let { TasteProfileBuilder.canonicalizeTag(it) }
            if (weakTag != null && weakTag in profile.likedTags && canonicalGenres.isEmpty()) {
                reasons.add(
                    RecommendationReason(
                        kind = RecommendationReasonKind.GENRE_SECTION_WEAK,
                        labelKey = weakTag,
                        detail = weakTag,
                        weight = 0.25 * wManual,
                    ),
                )
                0.35
            } else {
                0.0
            }
        }

        // 2. Similarity to positive works (genres, tag pairs, authors, anchors).
        var positiveScore = 0.0
        if (hasPositivePart) {
            val genreSim = if (canonicalGenres.isNotEmpty()) {
                val sum = canonicalGenres.sumOf { profile.genreWeights[it] ?: 0.0 }
                (sum / canonicalGenres.size.coerceAtLeast(1).toDouble()).coerceIn(0.0, 1.0)
            } else {
                0.0
            }

            var pairBonus = 0.0
            if (canonicalGenres.size >= 2) {
                val sorted = canonicalGenres.sorted()
                for (i in sorted.indices) {
                    for (j in i + 1 until sorted.size) {
                        val pw = profile.tagPairWeights[sorted[i] to sorted[j]] ?: 0.0
                        if (pw > 0.0) pairBonus += (pw * 0.15).coerceAtMost(0.25)
                    }
                }
            }

            val authorSim = if (normAuthor.isNotEmpty()) profile.authorWeights[normAuthor] ?: 0.0 else 0.0

            // Find best matching positive example for explanation & anchor boost.
            val bestMatchExample = findBestMatchingExample(canonicalGenres, normAuthor, profile.positiveExamples)
            val anchorBoost = if (bestMatchExample != null && bestMatchExample.workIdentity in profile.anchoredWorks) {
                0.20
            } else {
                0.0
            }

            positiveScore = (genreSim * 0.65 + authorSim * 0.35 + pairBonus + anchorBoost).coerceIn(0.0, 1.0)

            if (authorSim >= 0.4 && bestMatchExample != null) {
                reasons.add(
                    RecommendationReason(
                        kind = RecommendationReasonKind.SHARED_AUTHOR,
                        labelKey = "shared_author",
                        detail = bestMatchExample.tierName ?: bestMatchExample.title,
                        weight = authorSim * wPositive + 0.1,
                        referenceWorkIdentity = bestMatchExample.workIdentity,
                    ),
                )
            } else if (bestMatchExample != null && positiveScore >= 0.25) {
                val kind = when {
                    TasteSignalSource.ANCHOR in bestMatchExample.sources -> RecommendationReasonKind.ANCHOR_SIMILAR
                    TasteSignalSource.TIER in bestMatchExample.sources -> RecommendationReasonKind.TIER_MATCH
                    TasteSignalSource.EXPLICIT_RATING in bestMatchExample.sources -> RecommendationReasonKind.RATING_MATCH
                    else -> RecommendationReasonKind.HISTORY_MATCH
                }
                reasons.add(
                    RecommendationReason(
                        kind = kind,
                        labelKey = kind.name.lowercase(Locale.ROOT),
                        detail = bestMatchExample.tierName ?: bestMatchExample.title,
                        weight = positiveScore * wPositive,
                        referenceWorkIdentity = bestMatchExample.workIdentity,
                    ),
                )
            }
        }

        // 3. Recent 14-day interests.
        val recentScore = if (hasRecentPart) {
            val rGenre = if (canonicalGenres.isNotEmpty()) {
                canonicalGenres.maxOf { profile.recentGenreWeights[it] ?: 0.0 }
            } else {
                0.0
            }
            val rAuthor = if (normAuthor.isNotEmpty()) profile.recentAuthorWeights[normAuthor] ?: 0.0 else 0.0
            max(rGenre, rAuthor).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        // 4. Preferred format (never standalone basis for a recommendation).
        val contentInterestSum = manualScore + positiveScore + recentScore
        val formatScore = if (hasFormatPart && contentInterestSum > 0.05) {
            profile.formatWeights[fmt] ?: 0.0
        } else {
            0.0
        }

        // 5. Negative example penalty (up to -0.30).
        val negativePenalty = computeNegativePenalty(canonicalGenres, normAuthor, profile.negativeExamples)

        val baseScore = (
            manualScore * wManual +
                positiveScore * wPositive +
                recentScore * wRecent +
                formatScore * wFormat -
                negativePenalty
            ).coerceIn(0.0, 1.0)

        val bucket = when {
            forceLibraryUnread -> RecommendationBucket.LIBRARY_UNREAD
            baseScore >= 0.55 -> RecommendationBucket.STRONG
            baseScore >= 0.28 -> RecommendationBucket.ADJACENT
            else -> RecommendationBucket.DISCOVERY
        }

        val finalReasons = reasons
            .sortedByDescending { it.weight }
            .distinctBy { it.kind }
            .take(2)
            .ifEmpty {
                listOf(
                    if (forceLibraryUnread) {
                        RecommendationReason(RecommendationReasonKind.LIBRARY_UNREAD, "library_unread")
                    } else {
                        RecommendationReason(RecommendationReasonKind.DISCOVERY_BRIDGE, "discovery_bridge")
                    },
                )
            }

        return RecommendationItem(
            workIdentity = candidate.workIdentity,
            primaryVariant = candidate.primaryVariant,
            variants = candidate.variants,
            score = baseScore,
            baseScore = baseScore,
            semanticScore = null,
            bucket = bucket,
            reasons = finalReasons,
            isBookmarked = bookmarked,
            isAnchored = candidate.workIdentity in profile.anchoredWorks,
            isOfflineUnavailable = isOfflineUnavailable,
        )
    }

    private fun applySemanticRerank(
        items: List<RecommendationItem>,
        profile: TasteProfile,
        candidateEmbeddings: Map<String, FloatArray>,
        positiveExampleEmbeddings: Map<String, FloatArray>,
    ): List<RecommendationItem> {
        if (candidateEmbeddings.isEmpty() || positiveExampleEmbeddings.isEmpty() || profile.positiveExamples.isEmpty()) {
            return items
        }

        val sortedByBase = items.sortedByDescending { it.baseScore }
        val withDesc = sortedByBase.filter { it.workIdentity in candidateEmbeddings }
        val top45 = withDesc.take(SEMANTIC_TOP_BY_RULES)
        val top45Ids = top45.mapTo(HashSet()) { it.workIdentity }

        // Select up to 15 diverse extra candidates across sources and genres.
        val seenSources = top45.mapTo(HashSet()) { it.primaryVariant.sourceId }
        val extra15 = withDesc
            .asSequence()
            .filter { it.workIdentity !in top45Ids }
            .sortedByDescending { if (it.primaryVariant.sourceId !in seenSources) 1 else 0 }
            .take(SEMANTIC_DIVERSE_EXTRA)
            .map { it.workIdentity }
            .toSet()

        val eligibleForSemantic = top45Ids + extra15

        return items.map { item ->
            if (item.workIdentity !in eligibleForSemantic) return@map item
            val candVec = candidateEmbeddings[item.workIdentity] ?: return@map item
            var bestSim = 0.0
            for (ex in profile.positiveExamples) {
                val exVec = positiveExampleEmbeddings[ex.workIdentity] ?: continue
                val sim = cosineSimilarity(candVec, exVec)
                if (sim > bestSim) bestSim = sim
            }
            if (bestSim <= 0.05) return@map item
            val blended = (0.75 * item.baseScore + 0.25 * bestSim).coerceIn(0.0, 1.0)
            val updatedReasons = if (bestSim >= 0.55 && item.reasons.size < 2) {
                item.reasons + RecommendationReason(
                    kind = RecommendationReasonKind.SEMANTIC_DESCRIPTION,
                    labelKey = "semantic_description",
                    weight = 0.25 * bestSim,
                )
            } else {
                item.reasons
            }
            item.copy(
                score = blended,
                semanticScore = bestSim,
                reasons = updatedReasons.take(2),
            )
        }
    }

    private fun applyDiversityAndCooldown(
        items: List<RecommendationItem>,
        nowMs: Long,
        recentImpressionsMs: Map<String, Long>,
        isColdStart: Boolean,
    ): List<RecommendationItem> {
        if (items.isEmpty()) return emptyList()

        val (seenRecently, unseen) = items.partition { item ->
            val lastSeen = recentImpressionsMs[item.workIdentity] ?: return@partition false
            (nowMs - lastSeen) in 0L..IMPRESSION_COOLDOWN_MS
        }

        val orderedUnseen = mixGroup(unseen, isColdStart)
        val orderedSeen = mixGroup(seenRecently, isColdStart)
        return orderedUnseen + orderedSeen
    }

    private fun mixGroup(items: List<RecommendationItem>, isColdStart: Boolean): List<RecommendationItem> {
        if (items.size <= 1) return items

        // Pre-normalize authors once so lookahead never allocates inside the loop.
        val authorById = HashMap<String, String>(items.size)
        for (item in items) {
            authorById[item.workIdentity] = WorkIdentityResolver.normalizeAuthor(item.primaryVariant.author)
        }

        val lookaheadLimit = 32
        val result = ArrayList<RecommendationItem>(items.size)
        val authorCounts = HashMap<String, Int>()
        var prevSourceId: Long? = null

        fun pickFrom(pool: MutableList<RecommendationItem>): RecommendationItem? {
            if (pool.isEmpty()) return null
            val limit = minOf(pool.size, lookaheadLimit)
            var chosenIdx = -1
            var fallbackIdx = -1
            for (i in 0 until limit) {
                val cand = pool[i]
                val author = authorById[cand.workIdentity].orEmpty()
                val underAuthorCap = author.isEmpty() || (authorCounts[author] ?: 0) < 2
                if (underAuthorCap) {
                    if (fallbackIdx < 0) fallbackIdx = i
                    if (prevSourceId == null || cand.primaryVariant.sourceId != prevSourceId) {
                        chosenIdx = i
                        break
                    }
                }
            }
            val idx = when {
                chosenIdx >= 0 -> chosenIdx
                fallbackIdx >= 0 -> fallbackIdx
                else -> 0
            }
            val chosen = pool.removeAt(idx)
            val author = authorById[chosen.workIdentity].orEmpty()
            if (author.isNotEmpty()) authorCounts[author] = (authorCounts[author] ?: 0) + 1
            prevSourceId = chosen.primaryVariant.sourceId
            return chosen
        }

        if (isColdStart) {
            val pool = items.sortedWith(compareByDescending<RecommendationItem> { it.score }.thenBy { it.workIdentity })
                .toMutableList()
            while (pool.isNotEmpty()) {
                pickFrom(pool)?.let { result.add(it) }
            }
            return result
        }

        val strong = items.filter { it.bucket == RecommendationBucket.STRONG }
            .sortedWith(compareByDescending<RecommendationItem> { it.score }.thenBy { it.workIdentity })
            .toMutableList()
        val adjacent = items.filter { it.bucket == RecommendationBucket.ADJACENT }
            .sortedWith(compareByDescending<RecommendationItem> { it.score }.thenBy { it.workIdentity })
            .toMutableList()
        val discovery = items.filter { it.bucket == RecommendationBucket.DISCOVERY || it.bucket == RecommendationBucket.NEUTRAL }
            .sortedWith(compareByDescending<RecommendationItem> { it.score }.thenBy { it.workIdentity })
            .toMutableList()

        // Pattern per 10 items: 7 STRONG, 2 ADJACENT, 1 DISCOVERY.
        val pattern = listOf(
            RecommendationBucket.STRONG,
            RecommendationBucket.STRONG,
            RecommendationBucket.STRONG,
            RecommendationBucket.ADJACENT,
            RecommendationBucket.STRONG,
            RecommendationBucket.STRONG,
            RecommendationBucket.ADJACENT,
            RecommendationBucket.STRONG,
            RecommendationBucket.STRONG,
            RecommendationBucket.DISCOVERY,
        )

        var step = 0
        while (strong.isNotEmpty() || adjacent.isNotEmpty() || discovery.isNotEmpty()) {
            val wanted = pattern[step % pattern.size]
            val picked = when (wanted) {
                RecommendationBucket.STRONG -> pickFrom(strong) ?: pickFrom(adjacent) ?: pickFrom(discovery)
                RecommendationBucket.ADJACENT -> pickFrom(adjacent) ?: pickFrom(strong) ?: pickFrom(discovery)
                else -> pickFrom(discovery) ?: pickFrom(adjacent) ?: pickFrom(strong)
            }
            if (picked != null) result.add(picked)
            step++
        }
        return result
    }

    private fun buildThematicShelves(
        profile: TasteProfile,
        remaining: List<RecommendationItem>,
        usedIdentities: MutableSet<String>,
    ): List<RecommendationShelf> {
        if (remaining.size < 3) return emptyList()
        val shelves = ArrayList<RecommendationShelf>(3)

        // Shelf 1: "Similar to <top positive work>"
        val topPositive = profile.positiveExamples.firstOrNull { it.genres.isNotEmpty() }
        if (topPositive != null) {
            val topGenres = topPositive.genres.toSet()
            val similarItems = remaining.filter { item ->
                item.workIdentity !in usedIdentities &&
                    item.primaryVariant.meaningfulGenres.any { TasteProfileBuilder.canonicalizeTag(it) in topGenres }
            }.take(10)
            if (similarItems.size >= 3) {
                similarItems.forEach { usedIdentities.add(it.workIdentity) }
                shelves.add(
                    RecommendationShelf(
                        id = "shelf:similar:${topPositive.workIdentity}",
                        kind = RecommendationShelfKind.SIMILAR_TO_WORK,
                        titleKey = "similar_to_work",
                        titleArg = topPositive.title,
                        items = similarItems,
                    ),
                )
            }
        }

        // Shelf 2: Genre combo from liked or top weighted genres.
        val topGenreKeys = (profile.likedTags.toList() + profile.genreWeights.entries.sortedByDescending { it.value }.map { it.key })
            .distinct()
            .take(2)
        if (topGenreKeys.isNotEmpty() && shelves.size < 3) {
            val genreSet = topGenreKeys.toSet()
            val comboItems = remaining.filter { item ->
                item.workIdentity !in usedIdentities &&
                    item.primaryVariant.meaningfulGenres.any { TasteProfileBuilder.canonicalizeTag(it) in genreSet }
            }.take(10)
            if (comboItems.size >= 3) {
                comboItems.forEach { usedIdentities.add(it.workIdentity) }
                shelves.add(
                    RecommendationShelf(
                        id = "shelf:genres:${topGenreKeys.joinToString("_")}",
                        kind = RecommendationShelfKind.GENRE_COMBO,
                        titleKey = "genre_combo",
                        titleArg = topGenreKeys.joinToString("|"),
                        items = comboItems,
                    ),
                )
            }
        }

        // Shelf 3: "Try something new" (discovery / adjacent items).
        if (shelves.size < 3) {
            val discoveryItems = remaining.filter { item ->
                item.workIdentity !in usedIdentities &&
                    (item.bucket == RecommendationBucket.DISCOVERY || item.bucket == RecommendationBucket.ADJACENT)
            }.take(10)
            if (discoveryItems.size >= 3) {
                discoveryItems.forEach { usedIdentities.add(it.workIdentity) }
                shelves.add(
                    RecommendationShelf(
                        id = "shelf:try_new",
                        kind = RecommendationShelfKind.TRY_SOMETHING_NEW,
                        titleKey = "try_something_new",
                        items = discoveryItems,
                    ),
                )
            }
        }

        return shelves
    }

    private fun findBestMatchingExample(
        candidateGenres: List<String>,
        candidateAuthor: String,
        positiveExamples: List<TasteWorkContribution>,
    ): TasteWorkContribution? {
        if (positiveExamples.isEmpty()) return null
        val genreSet = candidateGenres.toSet()
        var best: TasteWorkContribution? = null
        var bestOverlap = 0.0
        for (ex in positiveExamples) {
            val exAuthor = WorkIdentityResolver.normalizeAuthor(ex.author)
            val authorBonus = if (candidateAuthor.isNotEmpty() && candidateAuthor == exAuthor) 1.0 else 0.0
            val overlapCount = ex.genres.count { it in genreSet }
            val genreOverlap = if (ex.genres.isNotEmpty()) overlapCount.toDouble() / ex.genres.size else 0.0
            val score = (genreOverlap + authorBonus) * ex.weight
            if (score > bestOverlap) {
                bestOverlap = score
                best = ex
            }
        }
        return if (bestOverlap > 0.15) best else null
    }

    private fun computeNegativePenalty(
        candidateGenres: List<String>,
        candidateAuthor: String,
        negativeExamples: List<TasteWorkContribution>,
    ): Double {
        if (negativeExamples.isEmpty() || (candidateGenres.isEmpty() && candidateAuthor.isEmpty())) return 0.0
        val genreSet = candidateGenres.toSet()
        var total = 0.0
        for (neg in negativeExamples) {
            val negGenres = neg.genres.toSet()
            val overlap = if (negGenres.isNotEmpty()) {
                genreSet.intersect(negGenres).size.toDouble() / negGenres.size
            } else {
                0.0
            }
            val sameAuthor = candidateAuthor.isNotEmpty() &&
                candidateAuthor == WorkIdentityResolver.normalizeAuthor(neg.author)
            // Require strong overlap (>= 2 shared tags or same author) so one disliked book doesn't suppress an entire genre.
            if (genreSet.intersect(negGenres).size >= 2 || sameAuthor) {
                total += (overlap * 0.18 + if (sameAuthor) 0.15 else 0.0) * (-neg.weight).coerceIn(0.0, 1.0)
            }
        }
        return total.coerceIn(0.0, MAX_NEGATIVE_PENALTY)
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Double {
        if (a.size != b.size || a.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val av = a[i].toDouble()
            val bv = b[i].toDouble()
            if (!av.isFinite() || !bv.isFinite()) return 0.0
            dot += av * bv
            normA += av * av
            normB += bv * bv
        }
        if (normA <= 1e-12 || normB <= 1e-12) return 0.0
        return (dot / (sqrt(normA) * sqrt(normB))).coerceIn(-1.0, 1.0)
    }
}
