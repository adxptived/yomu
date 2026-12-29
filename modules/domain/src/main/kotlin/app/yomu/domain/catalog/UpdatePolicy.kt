package app.yomu.domain.catalog

/** What the user allows the automatic check to look at. A title outside every restriction is still checked. */
enum class UpdateRestriction {
    /** Titles the reader started (reading, on hold, dropped with progress). */
    STARTED,

    /** Titles with unread chapters. */
    UNREAD,

    /** Titles the reader has not started yet (nothing read). */
    UNSTARTED,

    /** Finished titles, for extra chapters or side stories (the reader's own status). */
    COMPLETED,

    /** Titles whose publication ended at the source. An unknown source status never matches. */
    PUBLICATION_ENDED,
}

/** What the source says about the work; [UNKNOWN] is kept apart instead of guessed as "ended". */
enum class PublicationStatus { ONGOING, ENDED, UNKNOWN }

/** Why a title was not asked this time. */
enum class UpdateSkip {
    /** The configured interval has not passed since the last successful check. */
    INTERVAL,

    /** The source of the title is gone or disabled. */
    NO_SOURCE,

    /** One of the title's shelves is excluded from updates. */
    EXCLUDED_SHELF,

    /** The user excluded this title itself from automatic updates. */
    EXCLUDED_TITLE,

    /** The title is outside the chosen restrictions. */
    RESTRICTION,
}

/** What the policy needs to know about one library title. */
data class UpdateTitleState(
    /** ReadingStatus name (NEW, READING, FINISHED, ON_HOLD, DROPPED, PLAN_TO_READ). */
    val status: String,
    val unreadChapters: Int,
    val chapterCount: Int,
    val shelfIds: Set<Long>,
    /** Last check that was attempted, whether it failed or not; 0 = never. */
    val lastAttemptAt: Long = 0,
    /** Last check that actually reached the source; 0 = never. */
    val lastSuccessAt: Long = 0,
    /** The title's own interval, set by the user; null = the app-wide interval. */
    val intervalOverrideHours: Int? = null,
    /** The user asked for this title to be left out of every automatic check. */
    val excludedFromUpdates: Boolean = false,
    /** What the source says about the work; unknown stays unknown and never matches "publication ended". */
    val publication: PublicationStatus = PublicationStatus.UNKNOWN,
)

/** The answer of [UpdatePolicy]: ask now, or wait until [nextCheckAt] for [reason]. */
data class UpdateDecision(
    val eligible: Boolean,
    val reason: UpdateSkip? = null,
    val nextCheckAt: Long? = null,
)

/**
 * When an automatic update check should ask a source about a title.
 *
 * The decision is pure: a clock, the settings and the title's own history go in, an answer comes out. Two facts are kept
 * apart on purpose — the last *attempt* (which may have failed) and the last *success*: a failing source is retried on
 * the next pass, a healthy one waits for its interval.
 *
 * A title's own upload rhythm narrows the interval: if it publishes every two weeks, asking every six hours changes
 * nothing. The estimate never goes below the configured interval and never above [MAX_PREDICTED_HOURS], and with too
 * few valid dates the configured interval is used unchanged — a guess is not worth a request.
 */
object UpdatePolicy {
    const val MIN_PREDICTED_HOURS = 1L
    const val MAX_PREDICTED_HOURS = 24L * 30

    fun decide(
        title: UpdateTitleState,
        now: Long,
        intervalHours: Int,
        restrictions: Set<UpdateRestriction> = emptySet(),
        excludedShelves: Set<Long> = emptySet(),
        uploadDates: List<Long> = emptyList(),
        sourceAvailable: Boolean = true,
        /** "Check now" ignores the interval, the prediction and the restrictions — not a broken source. */
        force: Boolean = false,
    ): UpdateDecision {
        if (!sourceAvailable) return UpdateDecision(false, UpdateSkip.NO_SOURCE)
        // An explicit exclusion is the user saying "not this one": it holds even for a manual check of everything.
        if (title.excludedFromUpdates) return UpdateDecision(false, UpdateSkip.EXCLUDED_TITLE)
        if (title.shelfIds.any { it in excludedShelves }) return UpdateDecision(false, UpdateSkip.EXCLUDED_SHELF)
        if (!force && restrictions.isNotEmpty() && !allowedBy(title, restrictions)) {
            return UpdateDecision(false, UpdateSkip.RESTRICTION)
        }
        if (force) return UpdateDecision(true)
        val configuredMs = intervalHours.coerceAtLeast(0).toLong() * 3_600_000L
        val overrideMs = title.intervalOverrideHours?.coerceAtLeast(1)?.toLong()?.times(3_600_000L)
        val base = maxOf(title.lastSuccessAt, title.lastAttemptAt)
        if (base <= 0) return UpdateDecision(true)

        // If the last attempt failed, retry after the normal interval instead of waiting a full predicted cycle.
        if (title.lastAttemptAt > title.lastSuccessAt) {
            val retryInterval = overrideMs ?: configuredMs
            val due = title.lastAttemptAt + retryInterval
            return if (now >= due) UpdateDecision(true) else UpdateDecision(false, UpdateSkip.INTERVAL, due)
        }

        // Explicit per-title override is respected verbatim without upload-rhythm stretching.
        if (overrideMs != null) {
            val due = base + overrideMs
            return if (now >= due) UpdateDecision(true) else UpdateDecision(false, UpdateSkip.INTERVAL, due)
        }

        val predictedMs = estimateIntervalMs(uploadDates, now)
            ?.coerceIn(MIN_PREDICTED_HOURS * 3_600_000L, MAX_PREDICTED_HOURS * 3_600_000L)
        if (predictedMs != null && predictedMs > configuredMs) {
            val year = 365L * 86_400_000L
            val lastUpload = uploadDates.filter { it in (now - year)..now }.maxOrNull()
            if (lastUpload != null) {
                val expectedNext = lastUpload + predictedMs
                // Switch back to the normal configured interval shortly before the expected release date.
                val windowStart = expectedNext - configuredMs
                val due = if (now >= windowStart) {
                    base + configuredMs
                } else {
                    maxOf(base + configuredMs, windowStart)
                }
                return if (now >= due) UpdateDecision(true) else UpdateDecision(false, UpdateSkip.INTERVAL, due)
            }
        }

        val due = base + configuredMs
        return if (now >= due) UpdateDecision(true) else UpdateDecision(false, UpdateSkip.INTERVAL, due)
    }

    /**
     * The period the single periodic update worker must run at so every title's own interval is reachable.
     *
     * The worker is one and its period is global, while a title may ask to be checked more often than the app-wide
     * interval. Using the app-wide value alone would make the screen promise a 3-hour check that the scheduler only
     * performs every 24 hours. The shortest per-title choice therefore pulls the window down; titles with a longer
     * choice keep it, because the policy decides per title inside the run. Zero means automatic checks are off.
     */
    fun schedulerIntervalHours(globalHours: Int, overrideHours: Collection<Int>): Int {
        if (globalHours <= 0) return 0
        val shortest = overrideHours.filter { it > 0 }.minOrNull() ?: return globalHours
        return minOf(globalHours, shortest)
    }

    /**
     * The interval actually used: the configured one, stretched to the title's upload rhythm when that rhythm is known
     * and stable. A title's own override is used as written — an explicit choice is not silently stretched by a guess.
     * Bounded so a dormant title is still checked monthly and a daily one is not checked more often than the user asked.
     */
    fun effectiveIntervalMs(
        intervalHours: Int,
        uploadDates: List<Long>,
        now: Long = System.currentTimeMillis(),
        overrideHours: Int? = null,
    ): Long {
        if (overrideHours != null) return overrideHours.coerceAtLeast(1).toLong() * 3_600_000L
        val configured = intervalHours.coerceAtLeast(0).toLong() * 3_600_000L
        val estimate = estimateIntervalMs(uploadDates, now) ?: return configured
        val predicted = estimate.coerceIn(MIN_PREDICTED_HOURS * 3_600_000L, MAX_PREDICTED_HOURS * 3_600_000L)
        return maxOf(configured, predicted)
    }

    /**
     * The typical distance between the newest upload dates, or null when there are not enough usable ones.
     *
     * Only dates in the past and at most a year old are used, sorted newest first; the median of the gaps between the
     * newest few is the estimate, so one delayed chapter does not stretch the whole rhythm.
     */
    fun estimateIntervalMs(uploadDates: List<Long>, now: Long = System.currentTimeMillis()): Long? {
        val year = 365L * 86_400_000L
        val sorted = uploadDates.filter { it in (now - year)..now }.sortedDescending().take(8)
        if (sorted.size < 3) return null
        val gaps = sorted.zipWithNext { a, b -> a - b }.filter { it > 0 }
        if (gaps.size < 2) return null
        return gaps.sorted()[gaps.size / 2]
    }

    private fun allowedBy(title: UpdateTitleState, restrictions: Set<UpdateRestriction>): Boolean =
        (UpdateRestriction.UNREAD in restrictions && title.unreadChapters > 0) ||
            (UpdateRestriction.STARTED in restrictions && title.status in setOf("READING", "ON_HOLD", "DROPPED")) ||
            (UpdateRestriction.UNSTARTED in restrictions && title.status == "NEW") ||
            (UpdateRestriction.COMPLETED in restrictions && title.status == "FINISHED") ||
            (UpdateRestriction.PUBLICATION_ENDED in restrictions && title.publication == PublicationStatus.ENDED)
}
