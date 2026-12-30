package app.yomu.feature.catalog

import app.yomu.domain.recommendations.RecommendationFeedSnapshot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecommendationLoadingTest {
    @Test
    fun genreSearchRanksExactAndPrefixMatchesAcrossAliasesAndSeparators() {
        val tags = listOf(
            GenreEditorItem("dark fantasy", "Dark fantasy", false, null),
            GenreEditorItem("fantasy_world", "Fantasy-world", false, null),
            GenreEditorItem("fantasy", "Фэнтези", true, null),
        )
        assertEquals(listOf(tags[2], tags[1], tags[0]), tags.matchingTags("  FANTASY "))
        assertEquals(listOf(tags[1]), tags.matchingTags("fantasy world"))
        assertEquals(listOf(tags[2]), tags.matchingTags("фэнтези"))
        assertEquals(tags, tags.matchingTags(""))
        assertTrue(tags.matchingTags("no such tag").isEmpty())
    }

    @Test
    fun onboardingRequiresConfirmedColdStart() {
        val state = RecommendationsUiState(loading = false)
        assertFalse(state.showFirstRunOnboarding)
        val cold = RecommendationFeedSnapshot(
            generation = 1, dayKey = "today", hero = null, heroAlternatives = emptyList(),
            primaryItems = emptyList(), shelves = emptyList(), streamQueue = emptyList(),
            skippedUntaggedCount = 0, coveredSourceIds = emptySet(), isColdStart = true,
            hasProfileSignals = false, hasHistoryOnly = false,
        )
        val firstRun = state.copy(snapshot = cold)
        assertTrue(firstRun.showFirstRunOnboarding)
        assertFalse(firstRun.copy(profileSummary = state.profileSummary.copy(anchoredWorksCount = 1)).showFirstRunOnboarding)
        assertFalse(firstRun.copy(incognito = true).showFirstRunOnboarding)
        assertFalse(state.copy(snapshot = cold.copy(hasProfileSignals = true)).showFirstRunOnboarding)
    }
}
