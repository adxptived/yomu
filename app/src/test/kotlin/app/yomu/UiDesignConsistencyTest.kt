package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.FilterAdjustIcon
import app.yomu.core.ui.components.FilterSheetBody
import app.yomu.core.ui.components.GlassActionRow
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassOverlayHost
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.OptionTiles
import app.yomu.core.ui.components.PillTab
import app.yomu.core.ui.components.PillTabRow
import app.yomu.core.ui.components.SearchCloseMorphIcon
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SortDirectionIcon
import app.yomu.core.ui.components.TabOption
import app.yomu.core.ui.components.TargetConvergeIcon
import app.yomu.core.ui.components.TileOption
import app.yomu.core.ui.components.ToolbarPill
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuBadge
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuSectionHeader
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.YomuTab
import app.yomu.core.ui.components.glassAccentTint
import app.yomu.core.ui.theme.Accent
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import com.github.takahirom.roborazzi.captureRoboImage
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class UiDesignConsistencyTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun accentButtonsUseIdenticalHueAndLightnessAcrossContinueAddAndSave() {
        val pairs = mutableListOf<Triple<String, Color, Color>>()
        compose.setContent {
            val configs = listOf(
                ThemeConfig(mode = ThemeMode.DARK),
                ThemeConfig(mode = ThemeMode.DARK, amoled = true),
                ThemeConfig(mode = ThemeMode.LIGHT),
            )
            for (base in configs) {
                for (vivid in listOf(false, true)) {
                    for (accent in Accent.entries.take(4)) {
                        YomuTheme(base.copy(accent = accent, vividGlassButtons = vivid)) {
                            val standard = glassAccentTint(captured = false)
                            val captured = glassAccentTint(captured = true)
                            pairs += Triple("${base.mode}/amoled=${base.amoled}/$accent/vivid=$vivid", standard, captured)
                        }
                    }
                }
            }
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            "Primary Accent Consistency",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        GlassButton(
                            accent = true,
                            onClick = {},
                            modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        ) {
                            Icon(Icons.Filled.PlayArrow, null)
                            Text("Continue · Ch.1 - Secret Wars", Modifier.padding(start = 8.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                SheetTitle("Add to library", subtitle = "Choose tabs for the title (optional).")
                                FilterSheetBody(
                                    actionLabel = "Add",
                                    onAction = {},
                                ) {
                                    Text(
                                        "овлв",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                    )
                                }
                            }
                        }
                        GlassButton(
                            accent = true,
                            onClick = {},
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        // Verify RGB parity between Continue (captured=false) and Add/Save (captured=true) across all themes.
        for ((label, standard, captured) in pairs) {
            val dr = abs(standard.red - captured.red)
            val dg = abs(standard.green - captured.green)
            val db = abs(standard.blue - captured.blue)
            assertTrue(
                "Accent color drifted for $label: standard=$standard vs captured=$captured",
                dr < 0.01f && dg < 0.01f && db < 0.01f,
            )
        }
        compose.onNodeWithText("Continue · Ch.1 - Secret Wars").assertIsDisplayed()
        compose.onNodeWithText("Add").assertIsDisplayed()
        compose.onNodeWithText("Save").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/fix_accent_buttons_consistency.png")
    }

    @Test
    fun chapterSearchBarUsesLiquidGlassSearchField() {
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                var query by remember { mutableStateOf("") }
                GlassOverlayHost {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "12 chapters",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    "By chapter number",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            GlassIconButton(onClick = {}) {
                                SearchCloseMorphIcon(
                                    isClose = true,
                                    contentDescription = "Close",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            GlassIconButton(onClick = {}) { TargetConvergeIcon(trigger = 0) }
                            GlassIconButton(onClick = {}) { SortDirectionIcon(ascending = false) }
                            GlassIconButton(onClick = {}) { FilterAdjustIcon(active = false) }
                        }
                        SearchField(
                            query = query,
                            onQueryChange = { query = it },
                            placeholder = "Search chapters...",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.l, vertical = Dimens.xs),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Search chapters...").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/fix_chapter_search_bar.png")
        val input = compose.onNode(hasSetTextAction())
        input.performTextReplacement("Ch.9")
        compose.waitForIdle()
        compose.onNodeWithText("Ch.9").assertIsDisplayed()
        compose.onNodeWithContentDescription("Clear").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Search chapters...").assertIsDisplayed()
    }

    @Test
    fun metadataSheetFieldsAreSleekLiquidGlassAndCompact() {
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                var title by remember { mutableStateOf("2_5282791567713676462") }
                var authors by remember { mutableStateOf("") }
                var series by remember { mutableStateOf("") }
                var index by remember { mutableStateOf("") }
                var language by remember { mutableStateOf("en") }
                var publisher by remember { mutableStateOf("") }
                var description by remember { mutableStateOf("") }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        GlassOverlayHost {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Text(
                                    "Edit metadata",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                                    GlassTextField(
                                        value = title,
                                        onValueChange = { title = it },
                                        singleLine = true,
                                        label = { Text("Title") },
                                        onClear = { title = "" },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    GlassTextField(
                                        value = authors,
                                        onValueChange = { authors = it },
                                        singleLine = true,
                                        label = { Text("Authors (comma separated)") },
                                        onClear = { authors = "" },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                        GlassTextField(
                                            value = series,
                                            onValueChange = { series = it },
                                            singleLine = true,
                                            label = { Text("Series") },
                                            onClear = { series = "" },
                                            modifier = Modifier.weight(2.2f),
                                        )
                                        GlassTextField(
                                            value = index,
                                            onValueChange = { index = it },
                                            singleLine = true,
                                            label = { Text("#") },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                        GlassTextField(
                                            value = language,
                                            onValueChange = { language = it },
                                            singleLine = true,
                                            label = { Text("Language") },
                                            modifier = Modifier.weight(1f),
                                        )
                                        GlassTextField(
                                            value = publisher,
                                            onValueChange = { publisher = it },
                                            singleLine = true,
                                            label = { Text("Publisher") },
                                            onClear = { publisher = "" },
                                            modifier = Modifier.weight(2.2f),
                                        )
                                    }
                                    GlassTextField(
                                        value = description,
                                        onValueChange = { description = it },
                                        singleLine = false,
                                        label = { Text("Description") },
                                        minLines = 3,
                                        maxLines = 5,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                GlassActionRow(
                                    secondary = { GlassButton(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("Cancel") } },
                                    primary = { GlassButton(accent = true, onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("Save") } },
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        // Focus Series to inspect focus ring styling as in the user's screenshot.
        compose.onNodeWithText("Series").performClick()
        compose.waitForIdle()
        val langInputBounds = compose.onNodeWithText("en").getUnclippedBoundsInRoot()
        assertTrue("Single-line input with label should stay slim (<= 66dp), was ${langInputBounds.bottom - langInputBounds.top}", langInputBounds.bottom - langInputBounds.top <= 66.dp)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/fix_metadata_sheet.png")
        // Verify clear button works on Title
        compose.onNodeWithContentDescription("Clear").performClick()
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("2_5282791567713676462").fetchSemanticsNodes().isEmpty())
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun liquidGlassComponentsShowcase() {
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                var pill by remember { mutableStateOf("all") }
                var seg by remember { mutableStateOf("popular") }
                var tab by remember { mutableStateOf(0) }
                var tile by remember { mutableStateOf(0) }
                GlassOverlayHost {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        YomuSectionHeader(
                            title = "Library tabs (PillTabRow)",
                            count = 24,
                            accentBadge = true,
                        )
                        PillTabRow(
                            tabs = listOf(
                                PillTab("all", "All", count = 24),
                                PillTab("online", "Online", count = 11),
                                PillTab("manga", "Manga", count = 9),
                                PillTab("scifi", "Sci-Fi", count = 4),
                            ),
                            selected = pill,
                            onSelect = { pill = it },
                            onAdd = {},
                            addLabel = "New tab",
                        )

                        YomuSectionHeader(title = "Segmented tabs (YomuSegmentedTabs)")
                        YomuSegmentedTabs(
                            tabs = listOf(
                                YomuSegmentedTab("popular", "Popular"),
                                YomuSegmentedTab("latest", "Latest"),
                                YomuSegmentedTab("search", "Search"),
                            ),
                            selectedKey = seg,
                            onSelect = { seg = it },
                        )

                        YomuSectionHeader(title = "Scrollable tabs (YomuTab)")
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf("Highlights" to 12, "Notes" to 4, "Bookmarks" to 0).forEachIndexed { i, (label, count) ->
                                YomuTab(
                                    selected = tab == i,
                                    onClick = { tab = i },
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(label)
                                            if (count > 0) {
                                                YomuBadge(
                                                    text = count.toString(),
                                                    modifier = Modifier.padding(start = 6.dp),
                                                    containerColor = if (tab == i) {
                                                        androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.22f)
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                                    },
                                                    contentColor = androidx.compose.material3.LocalContentColor.current,
                                                )
                                            }
                                        }
                                    },
                                )
                            }
                        }

                        YomuSectionHeader(title = "Chips & toolbar pills")
                        FlowRow(
                            Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            YomuFilterChip(
                                selected = true,
                                onClick = {},
                                leadingIcon = { Icon(ActionIcons.Add, null, Modifier.size(16.dp)) },
                                label = { Text("Action") },
                            )
                            YomuFilterChip(
                                selected = false,
                                onClick = {},
                                label = { Text("Sci-Fi") },
                            )
                            YomuFilterChip(
                                selected = true,
                                destructive = true,
                                onClick = {},
                                leadingIcon = { Icon(ActionIcons.Close, null, Modifier.size(16.dp)) },
                                label = { Text("Horror") },
                            )
                            YomuAssistChip(
                                onClick = {},
                                leadingIcon = { Icon(ActionIcons.Add, null, Modifier.size(16.dp)) },
                                label = { Text("Add tag") },
                            )
                            ToolbarPill(
                                icon = Icons.Outlined.FilterList,
                                label = "Filters",
                                badge = 2,
                                onClick = {},
                            )
                        }

                        YomuSectionHeader(title = "Option tiles (Reader & Settings)")
                        OptionTiles(
                            options = listOf(
                                TileOption(0, "Paged", icon = Icons.AutoMirrored.Outlined.MenuBook),
                                TileOption(1, "Scroll", icon = Icons.Outlined.ViewAgenda),
                                TileOption(2, "Webtoon", icon = Icons.Outlined.AutoStories),
                                TileOption(3, "Audio", icon = Icons.Outlined.Headphones),
                            ),
                            selected = tile,
                            onSelect = { tile = it },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Popular").assertIsDisplayed()
        compose.onNodeWithText("Highlights").assertIsDisplayed()
        compose.onNodeWithText("Paged").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/fix_liquid_glass_components.png")
    }
}
