package app.yomu.feature.catalog

import app.yomu.domain.recommendations.RecommendationFeedSnapshot
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecommendationLoadingTest {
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
