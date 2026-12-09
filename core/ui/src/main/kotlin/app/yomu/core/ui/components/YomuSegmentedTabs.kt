package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.LocalIsAmoled
import kotlin.math.roundToInt

/** One destination inside [YomuSegmentedTabs]. */
data class YomuSegmentedTab(
    val key: String,
    val label: String,
    val count: Int? = null,
    val icon: ImageVector? = null,
)

private val SegmentedIndicatorSpring = spring<Float>(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow * 1.4f)

/**
 * Shared segmented pill tabs with a clipped horizontal track, ≥48dp accessible touch targets, optional counter badges,
 * and a layout-phase sliding indicator capsule matching [FloatingNavBar].
 */
@Composable
fun YomuSegmentedTabs(
    tabs: List<YomuSegmentedTab>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = Dimens.l),
) {
    if (tabs.isEmpty()) return
    val selectedIndex = tabs.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
    val reduce = LocalReduceMotion.current
    val scrollState = rememberScrollState()
    val amoled = LocalIsAmoled.current
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
    val indicatorColor = MaterialTheme.colorScheme.primaryContainer
    val borderMod = if (amoled) {
        Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), CircleShape)
    } else {
        Modifier
    }

    val indicatorPos = remember(tabs.size) { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex, reduce, tabs.size) {
        val target = selectedIndex.toFloat().coerceIn(0f, (tabs.size - 1).toFloat())
        if (reduce) indicatorPos.snapTo(target) else indicatorPos.animateTo(target, SegmentedIndicatorSpring)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(contentPadding)
            .heightIn(min = Dimens.touch),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 42.dp)
                .clip(CircleShape)
                .background(trackColor)
                .then(borderMod)
                .horizontalScroll(scrollState)
                .padding(4.dp),
        ) {
            SegmentedTabsLayout(
                tabs = tabs,
                selectedIndex = selectedIndex,
                indicatorPosition = { indicatorPos.value },
                indicatorColor = indicatorColor,
                onSelect = onSelect,
            )
        }
    }
}

@Composable
private fun SegmentedTabsLayout(
    tabs: List<YomuSegmentedTab>,
    selectedIndex: Int,
    indicatorPosition: () -> Float,
    indicatorColor: androidx.compose.ui.graphics.Color,
    onSelect: (String) -> Unit,
) {
    val gapPx = with(androidx.compose.ui.platform.LocalDensity.current) { 2.dp.roundToPx() }
    val minHeightPx = with(androidx.compose.ui.platform.LocalDensity.current) { 36.dp.roundToPx() }
    Layout(
        contents = listOf(
            {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(indicatorColor),
                )
            },
            {
                tabs.forEachIndexed { index, tab ->
                    SegmentedTabCell(
                        tab = tab,
                        selected = index == selectedIndex,
                        onClick = { onSelect(tab.key) },
                    )
                }
            },
        ),
    ) { (indicatorMeasurables, tabMeasurables), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = minHeightPx)
        val tabPlaceables: List<Placeable> = tabMeasurables.map { it.measure(loose) }
        val totalHeight = tabPlaceables.maxOfOrNull { it.height }?.coerceAtLeast(minHeightPx) ?: minHeightPx
        val totalWidth = tabPlaceables.sumOf { it.width } + gapPx * (tabPlaceables.size - 1).coerceAtLeast(0)

        val lefts = IntArray(tabPlaceables.size)
        var x = 0
        tabPlaceables.forEachIndexed { i, p ->
            lefts[i] = x
            x += p.width + gapPx
        }

        val pos = indicatorPosition().coerceIn(0f, (tabPlaceables.size - 1).coerceAtLeast(0).toFloat())
        val low = pos.toInt().coerceIn(0, (tabPlaceables.size - 1).coerceAtLeast(0))
        val high = (low + 1).coerceAtMost((tabPlaceables.size - 1).coerceAtLeast(0))
        val frac = pos - low
        val indX = (lefts[low] + (lefts[high] - lefts[low]) * frac).roundToInt()
        val indW = (tabPlaceables[low].width + (tabPlaceables[high].width - tabPlaceables[low].width) * frac)
            .roundToInt()
            .coerceAtLeast(0)
        val indicatorPlaceable = indicatorMeasurables.firstOrNull()?.measure(Constraints.fixed(indW, totalHeight))

        layout(totalWidth.coerceAtLeast(constraints.minWidth), totalHeight) {
            indicatorPlaceable?.place(indX, 0)
            tabPlaceables.forEachIndexed { i, p ->
                p.place(lefts[i], (totalHeight - p.height) / 2)
            }
        }
    }
}

@Composable
private fun SegmentedTabCell(
    tab: YomuSegmentedTab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val requester = remember(tab.key) { BringIntoViewRequester() }
    var placed by remember(tab.key) { mutableStateOf(false) }
    LaunchedEffect(selected, placed) {
        if (selected && placed) requester.bringIntoView()
    }
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = motionSpec(tween(180)),
        label = "seg-tab-fg",
    )
    val spoken = tab.count?.let { "${tab.label} ($it)" } ?: tab.label
    Row(
        modifier = Modifier
            .then(if (selected) Modifier.bringIntoViewRequester(requester).onPlaced { placed = true } else Modifier)
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
            }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        tab.icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(16.dp), tint = fg) }
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 160.dp),
        )
        tab.count?.let { count ->
            val badgeBg = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.primary
            }
            val badgeFg = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onPrimary
            }
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.SemiBold,
                color = badgeFg,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeBg)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}
