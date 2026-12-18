@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package app.yomu

import app.yomu.feature.catalog.TitleTags
import app.yomu.feature.catalog.toggleFavoriteTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import app.yomu.core.datastore.CatalogSearchPreset
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.data.catalog.SearchTagItem
import app.yomu.domain.catalog.GenreMatcher
import app.yomu.domain.catalog.SearchTagsLayout
import app.yomu.feature.catalog.CatalogFiltersSheet
import app.yomu.feature.catalog.GenreFilterRow
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class CatalogTagVisualTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-xhdpi")
    fun dark() = exercise("dark", narrow = false)

    @Test
    @Config(qualifiers = "ru-w320dp-h640dp-xhdpi")
    fun narrow() = exercise("narrow", narrow = true)

    @Test
    @Config(qualifiers = "en-w320dp-h640dp-xhdpi")
    fun mixedSelectionCollapsesAndRemovesOnlyTheTappedTag() {
        val tags = mutableStateOf(setOf("action", "adventure", "− comedy", "− romance"))
        compose.setContent {
            YomuTheme(forceDark = true, reduceMotionOverride = true) {
                GenreFilterRow(tags.value, { tags.value = tags.value - it })
            }
        }
        compose.onNodeWithText("Action").assertDoesNotExist()
        compose.onNodeWithText("Included · 2").assertIsDisplayed()
        compose.onNodeWithText("Excluded · 2").performClick()
        compose.onNodeWithText("Romance").performClick()
        compose.runOnIdle { assertTrue(tags.value == setOf("action", "adventure", "− comedy")) }
        compose.onNodeWithContentDescription("Close").performClick()
        listOf("Action", "Adventure", "Comedy").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-xhdpi")
    fun titleCanSaveATagAndSearchSeveralWithoutUsingTheTitleQuery() {
        val favorites = mutableStateOf(emptySet<String>())
        var requested = emptySet<String>()
        compose.setContent {
            YomuTheme(forceDark = true, reduceMotionOverride = true) {
                TitleTags(
                    listOf("Action", "Adventure", "Time loop"),
                    favorites = favorites.value,
                    onFavorite = { favorites.value = toggleFavoriteTag(favorites.value, it) },
                    onSearchTags = { requested = it },
                )
            }
        }
        compose.onNodeWithText("Action").performClick()
        compose.onNodeWithContentDescription("Save Adventure to favorites").performClick()
        compose.onNodeWithContentDescription("Remove Adventure from favorites").assertIsDisplayed()
        compose.onNode(hasText("Time loop") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Search · 2").performClick()
        compose.runOnIdle {
            assertTrue(favorites.value == setOf("adventure"))
            assertTrue(requested == setOf("action", "Time loop"))
        }
    }

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-xhdpi")
    fun favoritesWorkWithExclusionsAndHiddenTagsStayHidden() {
        val favorites = mutableStateOf(setOf("adventure", "Moonlight"))
        var applied = emptySet<String>()
        compose.setContent {
            YomuTheme(forceDark = true, reduceMotionOverride = true) {
                CatalogFiltersSheet(
                    showGenres = true, showOptions = false, hideAdult = true,
                    options = {}, selected = setOf("− action"), favorites = favorites.value,
                    onFavorite = { favorites.value = toggleFavoriteTag(favorites.value, it) },
                    onClear = {}, onDismiss = {}, onApply = { applied = it },
                )
            }
        }
        compose.onNodeWithContentDescription("Favorite tags").performClick()
        compose.onNodeWithText("Moonlight").assertDoesNotExist()
        compose.onNodeWithContentDescription("Save Action to favorites").performClick()
        compose.onAllNodesWithText("Adventure").let { it[it.fetchSemanticsNodes().lastIndex].performClick() }
        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Apply · 2").performClick()
        compose.runOnIdle {
            assertTrue("action" in favorites.value)
            assertTrue(applied == setOf("− action", "adventure"))
        }
    }

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-xhdpi")
    fun longPressExcludesAndTapRemovesInEveryLayout() {
        val layout = mutableStateOf(SearchTagsLayout.GROUPS)
        var applied = emptySet<String>()
        compose.setContent {
            YomuTheme(forceDark = true, reduceMotionOverride = true) {
                CatalogFiltersSheet(
                    showGenres = true, showOptions = true, allowPresets = false,
                    hideAdult = true, concealAdult = false, options = {}, selected = emptySet(),
                    tagsLayout = layout.value, onClear = {}, onDismiss = {}, onApply = { applied = it },
                )
            }
        }
        for (mode in SearchTagsLayout.entries) {
            compose.runOnIdle { layout.value = mode }
            compose.onNodeWithText("Action").performTouchInput { longClick() }
            compose.onNodeWithText("Apply", substring = true).performClick()
            compose.runOnIdle { assertTrue(applied == setOf(GenreMatcher.EXCLUDE + "action")) }
            compose.onAllNodesWithText("Action")[0].performClick()
            compose.onNodeWithText("Action").assertIsDisplayed()
        }
    }

    private fun exercise(prefix: String, narrow: Boolean) {
        val layout = mutableStateOf(SearchTagsLayout.GROUPS)
        val safe = mutableStateOf(false)
        val conceal = mutableStateOf(false)
        val tags = listOf(
            SearchTagItem("Time loop"),
            SearchTagItem("Moonlight", adult = true),
            SearchTagItem("Very long source tag with multiple words", adult = true),
        )
        compose.setContent {
            YomuTheme(forceDark = !narrow, reduceMotionOverride = true) {
                CatalogFiltersSheet(
                    showGenres = true, showOptions = true, allowPresets = true,
                    hideAdult = safe.value, concealAdult = conceal.value,
                    presets = listOf(CatalogSearchPreset("Weekend", setOf("Moonlight", GenreMatcher.EXCLUDE + "action"))),
                    options = {}, selected = emptySet(), tagItems = tags,
                    tagsLayout = layout.value, onSelectTagsLayout = { layout.value = it },
                    onClear = {}, onDismiss = {}, onApply = {},
                )
            }
        }
        fun shot(name: String) {
            compose.waitForIdle()
            compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/tags_${prefix}_$name.png")
        }
        fun click(text: String) = compose.onNodeWithText(text).performClick()
        shot("groups")
        if (!narrow) {
            listOf("Groups", "Grid", "Chips", "List").forEach {
                compose.onNodeWithContentDescription(it).performClick()
            }
            compose.onNodeWithContentDescription("Groups").assertIsDisplayed()
        }
        compose.onNodeWithText(if (narrow) "Экшен" else "Action").performTouchInput { longClick() }
        for (mode in SearchTagsLayout.entries) {
            compose.runOnIdle { layout.value = mode }
            shot("excluded_${mode.name}")
        }
        compose.runOnIdle { conceal.value = true }
        shot("conceal")
        compose.onNodeWithText("Moonlight").assertDoesNotExist()
        click("18+")
        shot("adult")
        compose.onNodeWithText("Moonlight").assertIsDisplayed()
        click(if (narrow) "Мои" else "Saved")
        shot("saved")
        compose.onNodeWithText("Moonlight", substring = true).assertDoesNotExist()
        click("Weekend")
        compose.runOnIdle { safe.value = true }
        shot("safe")
        compose.onNodeWithText("Moonlight").assertDoesNotExist()
    }
}
