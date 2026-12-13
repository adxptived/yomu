package app.yomu.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.YomuMotion
import app.yomu.feature.settings.SettingsLinks
import app.yomu.feature.settings.SettingsScreen
import app.yomu.feature.settings.SettingsSection
import org.koin.androidx.compose.koinViewModel

/** Window width from which Settings shows the section list beside the selected section. */
internal const val TWO_PANE_MIN_WIDTH_DP = 840

@Immutable
private data class PaneSelection(
    val section: SettingsSection,
    val pick: Int,
    val anchor: String?,
)

/**
 * The settings root (with its search) on the left, the selected section on the right. A search result opens its section
 * scrolled to the option.
 */
@Composable
internal fun SettingsTwoPane(selected: SettingsSection, onSelect: (SettingsSection) -> Unit, links: SettingsLinks) {
    var anchor by remember { mutableStateOf<String?>(null) }
    // Picking the same result again must scroll and flash again, so every pick gets a fresh right pane.
    var pick by remember { mutableIntStateOf(0) }
    val reduce = LocalReduceMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentPane = PaneSelection(selected, pick, anchor)
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(360.dp).fillMaxSize()) {
            SettingsScreen(
                viewModel = koinViewModel(),
                links = links,
                onSelectSection = { section, a -> anchor = a; pick++; onSelect(section) },
            )
        }
        VerticalDivider()
        // A section is a screen of its own, so each selection gets a fresh one (its inner navigation starts over).
        if (reduce) {
            key(currentPane) {
                Box(Modifier.weight(1f).fillMaxSize()) {
                    SettingsScreen(
                        viewModel = koinViewModel(),
                        links = links,
                        initialSection = currentPane.section,
                        initialAnchor = currentPane.anchor,
                    )
                }
            }
        } else {
            val shiftPx = with(LocalDensity.current) { 8.dp.roundToPx() }
            val dir = if (rtl) -1 else 1
            AnimatedContent(
                targetState = currentPane,
                modifier = Modifier.weight(1f).fillMaxSize(),
                transitionSpec = {
                    (slideInHorizontally(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase)) { dir * shiftPx } +
                        fadeIn(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase))) togetherWith
                        fadeOut(tween(YomuMotion.CONTENT_EXIT_MS, easing = GlassEase))
                },
                label = "settings-two-pane",
            ) { pane ->
                val isCurrent = pane == currentPane
                Box(
                    if (isCurrent) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.fillMaxSize().clearAndSetSemantics {}.pointerInput(pane) {
                            awaitPointerEventScope {
                                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                            }
                        }
                    },
                ) {
                    SettingsScreen(
                        viewModel = koinViewModel(),
                        links = links,
                        initialSection = pane.section,
                        initialAnchor = pane.anchor,
                    )
                }
            }
        }
    }
}
