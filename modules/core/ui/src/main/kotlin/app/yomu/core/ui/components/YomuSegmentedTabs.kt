package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.isDarkScheme
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** One destination inside [YomuSegmentedTabs]. */
data class YomuSegmentedTab(
    val key: String,
    val label: String,
    val count: Int? = null,
    val icon: ImageVector? = null,
)

/** An index of -1 means that a custom value is active outside the preset list. */
@Composable
fun YomuOptions(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    // Disable inside a scrolling sheet to avoid pulling the parent down to this row on open.
    revealSelection: Boolean = true,
) {
    YomuSegmentedTabs(
        tabs = labels.mapIndexed { index, label -> YomuSegmentedTab(index.toString(), label) },
        selectedKey = selectedIndex.toString(),
        onSelect = { onSelect(it.toInt()) },
        modifier = modifier,
        contentPadding = PaddingValues(0.dp),
        glass = true,
        revealSelection = revealSelection,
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
    transparent: Boolean = false,
    glass: Boolean = !transparent,
    revealSelection: Boolean = true,
) {
    if (tabs.isEmpty()) return
    val selectedIndex = tabs.indexOfFirst { it.key == selectedKey }
    val reduce = LocalReduceMotion.current
    val scrollState = rememberScrollState()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val trackSize = remember { mutableStateOf(IntSize.Zero) }
    val useGlass = glass && !transparent
    val shared = useGlass && supportsGlassMaterial() && LocalGlassSurfaces.current != null
    val trackColor = if (transparent || useGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh
    val indicatorColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val indicatorPos = remember(tabs.size) { Animatable(selectedIndex.coerceAtLeast(0).toFloat()) }
    var draggingPos by remember(tabs.size) { mutableStateOf<Float?>(null) }
    val dragging by remember(tabs.size) { derivedStateOf { draggingPos != null } }
    val tabLefts = remember(tabs.size) { IntArray(tabs.size) }
    val tabWidths = remember(tabs.size) { IntArray(tabs.size) }
    val currentTabs by rememberUpdatedState(tabs)
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(selectedIndex, dragging, reduce, tabs.size) {
        if (dragging || selectedIndex < 0) return@LaunchedEffect
        val target = selectedIndex.toFloat()
        if (reduce) indicatorPos.snapTo(target) else indicatorPos.animateTo(target, YomuMotion.segmentedSpring())
    }

    val scrubEnabled = tabs.size > 1 && scrollState.maxValue == 0
    val scrubModifier = if (!scrubEnabled) {
        Modifier
    } else {
        Modifier.pointerInput(tabs.size, rtl, scrubEnabled, reduce) {
            var lastIndex = currentSelected
            fun resolve(pointerX: Float, totalW: Int): Pair<Int, Float> {
                val n = currentTabs.size
                val relX = if (rtl) totalW - pointerX else pointerX
                var idx = 0
                var bestDist = Float.MAX_VALUE
                for (i in 0 until n) {
                    val left = tabLefts[i].toFloat()
                    val w = tabWidths[i].toFloat().coerceAtLeast(1f)
                    if (relX in left..(left + w)) {
                        idx = i
                        break
                    }
                    val dist = abs(relX - (left + w / 2f))
                    if (dist < bestDist) {
                        bestDist = dist
                        idx = i
                    }
                }
                val firstCenter = tabLefts[0] + tabWidths[0] / 2f
                val lastCenter = tabLefts[n - 1] + tabWidths[n - 1] / 2f
                val cont = when {
                    relX <= firstCenter -> 0f
                    relX >= lastCenter -> (n - 1).toFloat()
                    else -> {
                        var p = idx.toFloat()
                        for (i in 0 until n - 1) {
                            val c0 = tabLefts[i] + tabWidths[i] / 2f
                            val c1 = tabLefts[i + 1] + tabWidths[i + 1] / 2f
                            if (relX in c0..c1 && c1 > c0) {
                                p = i + (relX - c0) / (c1 - c0)
                                break
                            }
                        }
                        p
                    }
                }
                return idx to cont
            }

            fun finishDrag(commit: Boolean) {
                val endPos = draggingPos
                if (commit && endPos != null && lastIndex != currentSelected) currentOnSelect(currentTabs[lastIndex].key)
                scope.launch {
                    if (!reduce && endPos != null) indicatorPos.snapTo(endPos)
                    draggingPos = null
                }
            }

            detectHorizontalDragGestures(
                onDragStart = { offset ->
                    lastIndex = currentSelected
                    val (idx, cont) = resolve(offset.x, size.width)
                    draggingPos = cont
                    if (idx != lastIndex) {
                        lastIndex = idx
                        haptic.tick()
                    }
                },
                onDragEnd = { finishDrag(true) },
                onDragCancel = { finishDrag(false) },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    val (idx, cont) = resolve(change.position.x, size.width)
                    draggingPos = cont
                    if (idx != lastIndex) {
                        lastIndex = idx
                        haptic.tick()
                    }
                },
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(contentPadding)
            .heightIn(min = Dimens.touch)
            .then(if (shared) Modifier.glassTrack(trackSize) else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (useGlass) {
            Box(
                Modifier.matchParentSize().padding(vertical = 4.dp).onSizeChanged { trackSize.value = it }
                    .then(if (shared) Modifier else Modifier.glassFinish(GlassFinishRole.Search, CircleShape, GlassBackdrop.AlreadyBlurred)),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val inset = 4.dp.toPx()
                    val height = size.height - inset * 2
                    drawRoundRect(trackColor, Offset(0f, inset), Size(size.width, height), CornerRadius(height / 2))
                }
                .clip(CircleShape)
                .horizontalScroll(scrollState)
                .padding(horizontal = 3.dp),
            propagateMinConstraints = true,
        ) {
            SegmentedTabsLayout(
                tabs = tabs,
                selectedIndex = selectedIndex,
                indicatorPosition = { draggingPos ?: indicatorPos.value },
                indicatorColor = if (selectedIndex < 0 && !dragging) Color.Transparent else indicatorColor,
                tabLefts = tabLefts,
                tabWidths = tabWidths,
                modifier = scrubModifier,
                revealSelection = revealSelection,
                onSelect = onSelect,
            )
        }
    }
}

@Composable
private fun SegmentedTabsLayout(
    tabs: List<YomuSegmentedTab>,
    selectedIndex: Int,
    revealSelection: Boolean,
    indicatorPosition: () -> Float,
    indicatorColor: Color,
    tabLefts: IntArray,
    tabWidths: IntArray,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val gapPx = with(LocalDensity.current) { 2.dp.roundToPx() }
    val inset = with(LocalDensity.current) { 7.dp.roundToPx() }
    val minHeightPx = with(LocalDensity.current) { 36.dp.roundToPx() }
    Layout(
        modifier = modifier,
        contents = listOf(
            {
                val dark = isDarkScheme()
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(indicatorColor)
                        .then(
                            if (indicatorColor != Color.Transparent) {
                                Modifier.glassReflection(GlassFinishRole.Tool, CircleShape, dark)
                            } else {
                                Modifier
                            },
                        ),
                )
            },
            {
                tabs.forEachIndexed { index, tab ->
                    SegmentedTabCell(
                        tab = tab,
                        selected = index == selectedIndex,
                        revealSelection = revealSelection,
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

        var x = 0
        tabPlaceables.forEachIndexed { i, p ->
            tabLefts[i] = x
            tabWidths[i] = p.width
            x += p.width + gapPx
        }

        val indicator = indicatorMeasurables.single()
        val indicatorHeight = (totalHeight - 2 * inset).coerceAtLeast(0)
        layout(totalWidth.coerceAtLeast(constraints.minWidth), totalHeight) {
            // Read the spring or finger position only during placement. Moving the capsule must
            // not trigger another intrinsic-width pass and sort of all labels on every frame.
            val pos = indicatorPosition().coerceIn(0f, tabWidths.lastIndex.toFloat())
            val low = pos.toInt()
            val high = (low + 1).coerceAtMost(tabWidths.lastIndex)
            val frac = pos - low
            val stretch = if (reduceMotion) 0 else
                (minOf(tabWidths[low], tabWidths[high]) * frac * (1f - frac)).roundToInt()
            val indX = (tabLefts[low] + (tabLefts[high] - tabLefts[low]) * frac).roundToInt() - stretch / 2
            val indW = (tabWidths[low] + (tabWidths[high] - tabWidths[low]) * frac + stretch).roundToInt()
            indicator.measure(Constraints.fixed(indW, indicatorHeight)).placeRelative(indX, inset)
            tabPlaceables.forEachIndexed { i, p ->
                p.placeRelative(tabLefts[i], (totalHeight - p.height) / 2)
            }
        }
    }
}

@Composable
private fun SegmentedTabCell(
    tab: YomuSegmentedTab,
    selected: Boolean,
    revealSelection: Boolean,
    onClick: () -> Unit,
) {
    val requester = remember(tab.key) { BringIntoViewRequester() }
    var placed by remember(tab.key) { mutableStateOf(false) }
    val interaction = remember(tab.key) { MutableInteractionSource() }
    LaunchedEffect(selected, placed, revealSelection) {
        if (revealSelection && selected && placed) requester.bringIntoView()
    }
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_MOVE_MS, easing = GlassEase)),
        label = "seg-tab-fg",
    )
    val spoken = tab.count?.let { "${tab.label} ($it)" } ?: tab.label
    Box(
        modifier = Modifier
            .then(if (selected) Modifier.bringIntoViewRequester(requester).onPlaced { placed = true } else Modifier)
            .heightIn(min = Dimens.touch)
            .glassCardPress(interaction)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .padding(vertical = 7.dp)
                .heightIn(min = 34.dp)
                .clip(CircleShape)
                .indication(interaction, LocalIndication.current)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        ) {
            tab.icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(16.dp).selectionLift(selected), tint = fg) }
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
                    yomuAccentContainerColor()
                }
                val badgeFg = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    yomuAccentContentColor()
                }
                AnimatedCounter(
                    count = count,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = badgeFg,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeBg)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
    }
}
