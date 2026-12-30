package app.yomu.domain.recommendations

import app.yomu.domain.catalog.GenreMatcher
import app.yomu.domain.model.RatingScale
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

/**
 * Pure JVM builder for [TasteProfile] implementing all interest, rating, tier,
 * audio/reading activity, reset boundary, and disabled-interval rules.
 */
object TasteProfileBuilder {

    const val HISTORY_WINDOW_MS: Long = 180L * 24L * 60L * 60L * 1000L
    const val RECENT_WINDOW_MS: Long = 14L * 24L * 60L * 60L * 1000L
    const val AUDIO_MIN_ACTIVE_DAY_MS: Long = 5L * 60L * 1000L

    private val standardTiers = linkedMapOf(
        "S" to TierInfluence.STRONGLY_LIKE,
        "A" to TierInfluence.LIKE,
        "B" to TierInfluence.SLIGHTLY_LIKE,
        "C" to TierInfluence.NEUTRAL,
        "D" to TierInfluence.DISLIKE,
    )

    fun build(
        generation: Long,
        nowMs: Long,
        tagPreferences: List<TagPreference>,
        works: List<ProfileInputWork>,
        sessions: List<ProfileInputSession>,
        tiers: List<ProfileInputTier>,
        tierOverrides: Map<Long, TierInfluence>,
        anchoredWorkIdentities: Set<String>,
        excludedFromAnalysisIdentities: Set<String>,
        hiddenWorkIdentities: Set<String>,
        useHistory: Boolean,
        resetBoundaryMs: Long = 0L,
        signalSnapshots: Map<String, SignalSnapshotRecord> = emptyMap(),
        disabledIntervals: List<DisabledInterval> = emptyList(),
    ): TasteProfile {
        val likedTags = tagPreferences
            .filter { it.state == TagPreferenceState.LIKED }
            .map { canonicalizeTag(it.tagKey) }
            .toSet()
        val excludedTags = tagPreferences
            .filter { it.state == TagPreferenceState.EXCLUDED }
            .map { canonicalizeTag(it.tagKey) }
            .toSet()

        val tierPreferences = resolveTierPreferences(tiers, tierOverrides)
        val tierNameById = tiers.associate { it.id to it.name }

        // 1. Aggregate reading & audio sessions per work within 180d window, honoring resetBoundary & disabledIntervals.
        val historyCutoff = maxOf(nowMs - HISTORY_WINDOW_MS, resetBoundaryMs)
        val recentCutoff = maxOf(nowMs - RECENT_WINDOW_MS, resetBoundaryMs)

        val validSessions = if (useHistory) {
            sessions.filter { s ->
                s.startedAtMs >= historyCutoff &&
                    s.startedAtMs <= nowMs + 60_000L &&
                    disabledIntervals.none { it.overlaps(s.startedAtMs, s.startedAtMs + s.durationMs.coerceAtLeast(1L)) }
            }.distinctBy { it.sessionId }
        } else {
            emptyList()
        }

        val activeDaysByWork = computeActiveDaysByWork(validSessions)
        val recentActiveWorks = computeActiveDaysByWork(validSessions.filter { it.startedAtMs >= recentCutoff })
            .filterValues { it >= 1 }
            .keys

        // 2. Compute one combined contribution per work.
        val positiveExamples = ArrayList<TasteWorkContribution>()
        val negativeExamples = ArrayList<TasteWorkContribution>()
        val conflicts = ArrayList<TasteConflict>()
        val effectiveAnchors = HashSet<String>()

        var hasExplicitSignals = likedTags.isNotEmpty()
        var hasHistorySignals = false

        for (work in works) {
            val id = work.workIdentity
            if (id in hiddenWorkIdentities) continue
            if (id in excludedFromAnalysisIdentities) continue

            val canonicalGenres = GenreMatcher.extractCanonicalKeys(work.genres)

            // Exclude examples carrying a currently forbidden tag while the exclusion is active.
            if (excludedTags.isNotEmpty() && canonicalGenres.any { it in excludedTags }) {
                continue
            }

            // Anchors ("More like this") override all other signals with +1.0 until removed.
            if (id in anchoredWorkIdentities) {
                hasExplicitSignals = true
                effectiveAnchors.add(id)
                positiveExamples.add(
                    TasteWorkContribution(
                        workIdentity = id,
                        title = work.title,
                        author = work.author,
                        genres = canonicalGenres,
                        content = work.content,
                        weight = 1.0,
                        sources = setOf(TasteSignalSource.ANCHOR),
                        description = work.description,
                    ),
                )
                continue
            }

            val snapshot = signalSnapshots[id]
            val effectiveScore100 = resolveEffectiveScore100(work)
            val ratingChangedSinceReset = resetBoundaryMs == 0L ||
                (snapshot == null && work.updatedAtMs > resetBoundaryMs) ||
                (snapshot != null && snapshot.score100 != effectiveScore100)
            val tierChangedSinceReset = resetBoundaryMs == 0L ||
                (snapshot == null && work.updatedAtMs > resetBoundaryMs) ||
                (snapshot != null && snapshot.tierId != work.tierId)
            val favoriteChangedSinceReset = resetBoundaryMs == 0L ||
                (snapshot == null && work.updatedAtMs > resetBoundaryMs) ||
                (snapshot != null && snapshot.isLocalFavorite != work.isLocalFavorite)

            val ratingContribution = if (effectiveScore100 > 0 && ratingChangedSinceReset) {
                normalizeScore100(effectiveScore100)
            } else {
                null
            }

            val tierOverride = work.tierId?.let { tierOverrides[it] }
            val tierContribution = if (work.tierId != null && tierChangedSinceReset && tierOverride?.ignored != true) {
                tierPreferences[work.tierId]?.weight
            } else {
                null
            }

            // Check conflict between explicit rating and tier.
            if (ratingContribution != null && tierContribution != null &&
                ((ratingContribution > 0.1 && tierContribution < -0.1) ||
                    (ratingContribution < -0.1 && tierContribution > 0.1))
            ) {
                conflicts.add(
                    TasteConflict(
                        workIdentity = id,
                        title = work.title,
                        ratingScore100 = effectiveScore100,
                        tierName = tierNameById[work.tierId].orEmpty(),
                        ratingContribution = ratingContribution,
                        tierContribution = tierContribution,
                    ),
                )
                continue
            }

            val sources = LinkedHashSet<TasteSignalSource>()
            var combinedWeight: Double? = when {
                ratingContribution != null && tierContribution != null -> {
                    sources.add(TasteSignalSource.EXPLICIT_RATING)
                    sources.add(TasteSignalSource.TIER)
                    (ratingContribution + tierContribution) / 2.0
                }
                ratingContribution != null -> {
                    sources.add(TasteSignalSource.EXPLICIT_RATING)
                    ratingContribution
                }
                tierContribution != null -> {
                    sources.add(TasteSignalSource.TIER)
                    tierContribution
                }
                else -> null
            }

            if (combinedWeight != null) {
                hasExplicitSignals = true
            } else {
                // Implicit signals when no explicit rating or tier exists.
                var implicit = 0.0
                val activeDays = activeDaysByWork[id] ?: 0
                if (activeDays > 0) {
                    val dayScore = when {
                        activeDays >= 3 -> 0.70
                        activeDays == 2 -> 0.45
                        else -> 0.15
                    }
                    implicit += dayScore
                    sources.add(if (work.isAudio) TasteSignalSource.AUDIO_HISTORY else TasteSignalSource.READING_HISTORY)
                    hasHistorySignals = true
                }
                if (work.isCompleted && (activeDays > 0 || resetBoundaryMs == 0L)) {
                    implicit += 0.25
                    hasHistorySignals = true
                }
                if (work.isLocalFavorite && favoriteChangedSinceReset) {
                    implicit += 0.40
                    sources.add(TasteSignalSource.FAVORITE_LOCAL)
                    hasExplicitSignals = true
                }
                if ((work.isOnlineSaved || work.isPlanToRead) && !work.isDropped && resetBoundaryMs == 0L) {
                    implicit += 0.10
                    sources.add(TasteSignalSource.LIBRARY_PLAN)
                }
                if (work.isDropped && (activeDays > 0 || resetBoundaryMs == 0L)) {
                    // Explicitly dropped works without a rating provide a mild negative preference signal.
                    combinedWeight = -0.35
                } else if (implicit > 0.0) {
                    combinedWeight = implicit.coerceAtMost(0.85)
                }
            }

            if (combinedWeight == null || abs(combinedWeight) < 0.05) continue

            val contribution = TasteWorkContribution(
                workIdentity = id,
                title = work.title,
                author = work.author,
                genres = canonicalGenres,
                content = work.content,
                weight = combinedWeight,
                sources = sources,
                tierName = work.tierId?.let { tierNameById[it] },
                description = work.description,
            )

            if (combinedWeight > 0.0) {
                positiveExamples.add(contribution)
            } else {
                negativeExamples.add(contribution)
            }
        }

        // 3. Aggregate IDF-adjusted genre weights, tag pairs, author weights, format weights, and recent weights.
        val docFreq = HashMap<String, Int>()
        for (ex in positiveExamples + negativeExamples) {
            for (g in ex.genres) {
                docFreq[g] = (docFreq[g] ?: 0) + 1
            }
        }
        val totalExamples = (positiveExamples.size + negativeExamples.size).coerceAtLeast(1)

        val genreWeights = HashMap<String, Double>()
        val tagPairWeights = HashMap<Pair<String, String>, Double>()
        val authorWeights = HashMap<String, Double>()
        val formatWeights = HashMap<String, Double>()
        val recentGenreWeights = HashMap<String, Double>()
        val recentAuthorWeights = HashMap<String, Double>()

        for (ex in positiveExamples) {
            val isRecent = ex.workIdentity in recentActiveWorks
            for (g in ex.genres) {
                val idf = idfFactor(docFreq[g] ?: 1, totalExamples)
                val delta = ex.weight * idf
                genreWeights[g] = (genreWeights[g] ?: 0.0) + delta
                if (isRecent) {
                    recentGenreWeights[g] = (recentGenreWeights[g] ?: 0.0) + delta
                }
            }
            // Tag pairs (e.g. fantasy + detective).
            val sorted = ex.genres.sorted()
            for (i in sorted.indices) {
                for (j in i + 1 until sorted.size) {
                    val pair = sorted[i] to sorted[j]
                    tagPairWeights[pair] = (tagPairWeights[pair] ?: 0.0) + ex.weight
                }
            }
            val normAuthor = WorkIdentityResolver.normalizeAuthor(ex.author)
            if (normAuthor.isNotEmpty()) {
                authorWeights[normAuthor] = (authorWeights[normAuthor] ?: 0.0) + ex.weight
                if (isRecent) {
                    recentAuthorWeights[normAuthor] = (recentAuthorWeights[normAuthor] ?: 0.0) + ex.weight
                }
            }
            val fmt = ex.content?.uppercase(Locale.ROOT).orEmpty()
            if (fmt.isNotEmpty()) {
                formatWeights[fmt] = (formatWeights[fmt] ?: 0.0) + ex.weight
            }
        }

        // Negative examples mildly attenuate tag pairs (e.g. fantasy + harem) without wiping out the whole genre.
        for (ex in negativeExamples) {
            val sorted = ex.genres.sorted()
            for (i in sorted.indices) {
                for (j in i + 1 until sorted.size) {
                    val pair = sorted[i] to sorted[j]
                    tagPairWeights[pair] = (tagPairWeights[pair] ?: 0.0) + ex.weight
                }
            }
        }

        return TasteProfile(
            generation = generation,
            likedTags = likedTags,
            excludedTags = excludedTags,
            genreWeights = normalizePositiveMap(genreWeights),
            tagPairWeights = tagPairWeights,
            authorWeights = normalizePositiveMap(authorWeights),
            formatWeights = normalizePositiveMap(formatWeights),
            positiveExamples = positiveExamples.sortedByDescending { it.weight },
            negativeExamples = negativeExamples.sortedBy { it.weight },
            recentGenreWeights = normalizePositiveMap(recentGenreWeights),
            recentAuthorWeights = normalizePositiveMap(recentAuthorWeights),
            conflicts = conflicts,
            anchoredWorks = effectiveAnchors,
            hasExplicitSignals = hasExplicitSignals,
            hasHistorySignals = hasHistorySignals,
        )
    }

    /** Maps 1..100 score to -1.0..+1.0 with neutral midpoint at 60/100. */
    fun normalizeScore100(score100: Int): Double {
        val clamped = score100.coerceIn(0, 100)
        if (clamped == 0) return 0.0
        return if (clamped >= 60) {
            (clamped - 60) / 40.0
        } else {
            (clamped - 60) / 59.0
        }
    }

    fun resolveEffectiveScore100(work: ProfileInputWork): Int {
        if (work.score100 > 0) return work.score100.coerceIn(0, 100)
        if (work.legacyStars5 > 0) return RatingScale.fromStars5(work.legacyStars5)
        return 0
    }

    /** Custom lists can use continuous weights that have no equivalent in the picker. */
    data class TierPreference(
        val influence: TierInfluence?,
        val manual: Boolean,
        private val positionWeight: Double,
    ) {
        val weight: Double get() = influence?.weight ?: positionWeight
    }

    fun computeTierWeights(
        tiers: List<ProfileInputTier>,
        overrides: Map<Long, TierInfluence>,
    ): Map<Long, Double> = resolveTierPreferences(tiers, overrides).mapValues { it.value.weight }

    fun resolveTierPreferences(
        tiers: List<ProfileInputTier>,
        overrides: Map<Long, TierInfluence>,
    ): Map<Long, TierPreference> {
        val ordered = tiers.sortedBy { it.position }
        val names = ordered.map { it.name.trim().uppercase(Locale.ROOT) }
        val standard = names == standardTiers.keys.toList()
        val step = if (ordered.size > 1) 0.8 / (ordered.size - 1) else 0.0
        return ordered.mapIndexed { index, tier ->
            val manual = overrides[tier.id]
            val default = when {
                standard -> standardTiers.getValue(names[index])
                ordered.size == 1 -> TierInfluence.NEUTRAL
                else -> null
            }
            tier.id to TierPreference(manual ?: default, manual != null, (0.8 - index * step).coerceIn(0.0, 0.8))
        }.toMap()
    }

    private fun computeActiveDaysByWork(sessions: List<ProfileInputSession>): Map<String, Int> {
        if (sessions.isEmpty()) return emptyMap()
        val textDays = HashMap<String, MutableSet<Long>>()
        val audioDayDurations = HashMap<Pair<String, Long>, Long>()

        for (s in sessions) {
            val dayBucket = Instant.ofEpochMilli(s.startedAtMs).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
            if (s.isAudio) {
                val key = s.workIdentity to dayBucket
                audioDayDurations[key] = (audioDayDurations[key] ?: 0L) + s.durationMs.coerceAtLeast(0L)
            } else if (s.isKnownFormat && (s.pages > 0 || s.chars > 0L)) {
                textDays.getOrPut(s.workIdentity) { HashSet() }.add(dayBucket)
            }
        }

        val result = HashMap<String, Int>()
        for ((workId, days) in textDays) {
            result[workId] = (result[workId] ?: 0) + days.size
        }
        for ((key, totalMs) in audioDayDurations) {
            if (totalMs >= AUDIO_MIN_ACTIVE_DAY_MS) {
                result[key.first] = (result[key.first] ?: 0) + 1
            }
        }
        return result
    }

    private fun idfFactor(df: Int, totalDocs: Int): Double {
        if (totalDocs <= 2) return 1.0
        return (1.0 + ln((totalDocs + 1.0) / (df + 1.0))).coerceIn(0.6, 1.5)
    }

    private fun normalizePositiveMap(raw: Map<String, Double>): Map<String, Double> {
        val maxVal = raw.values.maxOrNull()?.takeIf { it > 0.0 } ?: return emptyMap()
        return raw.filterValues { it > 0.0 }.mapValues { (_, v) -> (v / maxVal).coerceIn(0.0, 1.0) }
    }

    fun canonicalizeTag(raw: String): String {
        val clean = GenreMatcher.tagName(raw).trim()
        if (clean.isEmpty()) return ""
        return GenreMatcher.findGenre(clean)?.key ?: GenreMatcher.normalize(clean)
    }
}
