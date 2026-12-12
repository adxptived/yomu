package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.roundToInt

/** One destination inside [YomuSegmentedTabs]. */
data class YomuSegmentedTab(
    val key: String,
    val label: String,
    val count: Int? = null,
    val icon: ImageVector? = null,
)

private val SegmentedIndicatorSpring = spring<Float>(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow * 1.4f)

/** An index of -1 means that a custom value is active outside the preset list. */
@Composable
fun YomuOptions(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    YomuSegmentedTabs(
        tabs = labels.mapIndexed { index, label -> YomuSegmentedTab(index.toString(), label) },
        selectedKey = selectedIndex.toString(),
        onSelect = { onSelect(it.toInt()) },
        modifier = modifier,
        contentPadding = PaddingValues(0.dp),
    )
}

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
    val selectedIndex = tabs.indexOfFirst { it.key == selectedKey }
    val reduce = LocalReduceMotion.current
    val scrollState = rememberScrollState()
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val indicatorColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val indicatorPos = remember(tabs.size) { Animatable(selectedIndex.coerceAtLeast(0).toFloat()) }
    LaunchedEffect(selectedIndex, reduce, tabs.size) {
        if (selectedIndex < 0) return@LaunchedEffect
        val target = selectedIndex.toFloat()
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
                .drawBehind {
                    val inset = 4.dp.toPx()
                    val height = size.height - inset * 2
                    drawRoundRect(trackColor, Offset(0f, inset), Size(size.width, height), CornerRadius(height / 2))
                }
                .horizontalScroll(scrollState)
                .padding(horizontal = 3.dp),
            propagateMinConstraints = true,
        ) {
            SegmentedTabsLayout(
                tabs = tabs,
                selectedIndex = selectedIndex,
                indicatorPosition = { indicatorPos.value },
                indicatorColor = if (selectedIndex < 0) androidx.compose.ui.graphics.Color.Transparent else indicatorColor,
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
    val inset = with(androidx.compose.ui.platform.LocalDensity.current) { 7.dp.roundToPx() }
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
        val available = (constraints.minWidth - gapPx * (tabs.size - 1)).coerceAtLeast(0)
        // Reserve space for long labels first, then split the rest evenly among shorter options.
        val widths = tabMeasurables.map { it.maxIntrinsicWidth(constraints.maxHeight).coerceAtLeast(Dimens.touch.roundToPx()) }
            .toIntArray()
        var remaining = available
        widths.indices.sortedByDescending { widths[it] }.forEachIndexed { rank, index ->
            widths[index] = maxOf(widths[index], remaining / (tabs.size - rank))
            remaining -= widths[index]
        }
        val tabPlaceables: List<Placeable> = tabMeasurables.mapIndexed { index, tab ->
            tab.measure(constraints.copy(minWidth = widths[index], minHeight = minHeightPx))
        }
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
        val indicatorPlaceable = indicatorMeasurables.firstOrNull()?.measure(Constraints.fixed(indW, (totalHeight - 2 * inset).coerceAtLeast(0)))

        layout(totalWidth.coerceAtLeast(constraints.minWidth), totalHeight) {
            indicatorPlaceable?.placeRelative(indX, inset)
            tabPlaceables.forEachIndexed { i, p ->
                p.placeRelative(lefts[i], (totalHeight - p.height) / 2)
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
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_MOVE_MS, easing = GlassEase)),
        label = "seg-tab-fg",
    )
    val spoken = tab.count?.let { "${tab.label} ($it)" } ?: tab.label
    Row(
        modifier = Modifier
            .then(if (selected) Modifier.bringIntoViewRequester(requester).onPlaced { placed = true } else Modifier)
            .heightIn(min = Dimens.touch)
            .clip(CircleShape)
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
            }
            .padding(horizontal = 5.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        tab.icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(16.dp), tint = fg) }
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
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
