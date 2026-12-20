package app.yomu.core.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class NavResumeAction(val title: String, val onResume: () -> Unit, val onDetails: () -> Unit, val progress: Float? = null)

/** One destination of the navigation bar or rail; [badge] puts a small dot on its icon (an update in Settings). */
@Immutable
data class NavItem(val label: String, val icon: ImageVector, val selectedIcon: ImageVector, val badge: Boolean = false)

/**
 * The top-level sections in their default order. In Settings → Navigation bar the user can reorder them and hide all
 * but [SETTINGS], so the settings (and with them the way back) always stay reachable.
 */
enum class NavTab(@StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector) {
    LIBRARY(R.string.nav_library, shelfGlyph(false), shelfGlyph(true)),

    /**
     * The Activity hub (formerly the reading journal and profile tab): Bento overview, history, downloads, statistics
     * and tracking. The internal name stays [HISTORY] so stored tab orders and hidden tabs keep working.
     */
    HISTORY(R.string.nav_history, activityGlyph(false), activityGlyph(true)),
    CATALOG(R.string.nav_catalog, Icons.Outlined.Explore, Icons.Rounded.Explore),
    DICTIONARY(R.string.nav_dictionary, Icons.Outlined.Translate, Icons.Rounded.Translate),
    SETTINGS(R.string.nav_settings, Icons.Outlined.Settings, Icons.Rounded.Settings),
    ;

    val canHide: Boolean get() = this != SETTINGS

    companion object {
        /** All tabs in the stored order: unknown names are dropped, tabs missing there keep their default place at the end. */
        fun ordered(order: List<String>): List<NavTab> {
            val stored = order.mapNotNull { name -> entries.firstOrNull { it.name == name } }.distinct()
            return stored + entries.filter { it !in stored }
        }

        /** The tabs shown in the bar, in order. Never empty: [SETTINGS] cannot be hidden. */
        fun visible(order: List<String>, hidden: Set<String>): List<NavTab> = ordered(order).filter { !it.canHide || it.name !in hidden }
    }
}

@Composable
fun NavTab.item(): NavItem = NavItem(stringResource(label), icon, selectedIcon)

/**
 * A floating pill above the system navigation. Its box is transparent: on the top-level screens the content runs on
 * under it (see [LocalNavBarInset]) and touches beside the pill reach that content. The selected destination is a lavender capsule with its icon and name
 * that slides and stretches to the tapped one while the neighbours make room; [showLabels] keeps the names under every
 * icon instead and only the small indicator behind the icon slides.
 *
 * Everything moves in the layout and draw phases (no recomposition per frame), so the motion stays smooth even while
 * the screen below is busy. [onPress] comes as soon as a finger is down on an item, before [onSelect] on release: the
 * app uses that moment to compose the tab (1.9.0).
 */
@Composable
fun FloatingNavBar(
    items: List<NavItem>,
    selected: Int,
    showLabels: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
    onPress: (Int) -> Unit = {},
    backdrop: HazeState? = null,
    resume: NavResumeAction? = null,
    translucentFallback: Boolean = false,
) {
    val incognito = LocalIncognito.current
    val incognitoLevel by animateFloatAsState(
        targetValue = if (incognito) 1f else 0f,
        animationSpec = motionSpec(tween(if (incognito) 260 else 180, easing = GlassEase)),
        label = "incognito-dock",
    )
    val palette = incognitoPalette()
    BoxWithConstraints(
        modifier.fillMaxWidth().windowInsetsPadding(windowInsets).padding(top = Dimens.xs, bottom = Dimens.m),
        contentAlignment = Alignment.Center,
    ) {

        val compact = resume != null && maxWidth < 368.dp
        val margin = FloatingNavBarDefaults.sideMargin(maxWidth, resume != null)
        Row(
            Modifier.padding(horizontal = margin).widthIn(max = FloatingNavBarDefaults.maxWidth).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(FloatingNavBarDefaults.actionGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            ) {
                NavBarItems(
                    items = items,
                    selected = selected,
                    showLabels = showLabels,
                    onSelect = onSelect,
                    onPress = onPress,
                    incognitoLevel = incognitoLevel,
                    modifier = Modifier.glassFinish(
                        GlassFinishRole.Dock,
                        CircleShape,
                        backdrop?.let { GlassBackdrop.Capture(it) }
                            ?: if (translucentFallback) GlassBackdrop.AlreadyBlurred else GlassBackdrop.Solid,
                        tintOverlay = if (incognitoLevel > 0f) palette.dockTint.copy(alpha = palette.dockTint.alpha * incognitoLevel) else Color.Transparent,
                        rimTint = if (incognitoLevel > 0f) palette.rim.copy(alpha = incognitoLevel) else Color.Transparent,
                    )
                        .height(FloatingNavBarDefaults.pillHeight(showLabels))
                        .padding(horizontal = if (compact) 0.dp else 6.dp, vertical = 6.dp),
                )
            }
            var lastResume by remember { mutableStateOf(resume) }
            if (resume != null) lastResume = resume
            val reduce = LocalReduceMotion.current
            AnimatedVisibility(
                visible = resume != null,
                enter = if (reduce) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(240, easing = GlassEase)) +
                        scaleIn(tween(240, easing = GlassEase), initialScale = 0.85f) +
                        expandHorizontally(tween(240, easing = GlassEase), expandFrom = Alignment.End)
                },
                exit = if (reduce) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(180, easing = GlassEase)) +
                        scaleOut(tween(180, easing = GlassEase), targetScale = 0.85f) +
                        shrinkHorizontally(tween(180, easing = GlassEase), shrinkTowards = Alignment.End)
                },
            ) {
                lastResume?.let {
                    NavResumeButton(
                        it,
                        backdrop = backdrop,
                        diameter = FloatingNavBarDefaults.pillHeight(showLabels),
                        translucentFallback = translucentFallback,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NavResumeButton(
    action: NavResumeAction,
    backdrop: HazeState? = null,
    diameter: androidx.compose.ui.unit.Dp = 48.dp,
    translucentFallback: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(R.string.nav_continue_reading_content_description, action.title)
    val interaction = remember { MutableInteractionSource() }
    val fraction = action.progress?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    val locale = LocalConfiguration.current.locales[0]
    val percent = remember(locale, fraction) {
        fraction?.let { java.text.NumberFormat.getPercentInstance(locale).format(it) }
    }
    val pressed by interaction.collectIsPressedAsState()
    val push by animateMotionFloat(if (pressed && !LocalReduceMotion.current) 1f else 0f, "resume-push")
    val shape = CircleShape
    var companionOpen by remember { mutableStateOf(false) }
    val haptic = rememberHaptic()

    Box {
        Surface(
            shape = shape,
            color = Color.Transparent,
            contentColor = colors.onSurface,
        ) {
            Box(
                Modifier.size(diameter).glassPress(interaction)
                    .glassFinish(
                        GlassFinishRole.Dock,
                        shape,
                        backdrop?.let { GlassBackdrop.Capture(it) }
                            ?: if (translucentFallback) GlassBackdrop.AlreadyBlurred else GlassBackdrop.Solid,
                    )
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = action.onResume,
                        onLongClickLabel = stringResource(R.string.nav_open_details),
                        onLongClick = {
                            haptic.perform()
                            companionOpen = true
                        },
                    ).semantics {
                        contentDescription = description
                        if (percent != null) stateDescription = percent
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (fraction != null) {
                    val sweep by animateMotionFloat(fraction, "resume-progress")
                    Spacer(Modifier.size(diameter - 16.dp).drawBehind {
                        val stroke = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(colors.onSurface.copy(alpha = 0.07f), style = stroke)
                        drawArc(colors.primary.copy(alpha = 0.65f), -90f, 360f * sweep, false, style = stroke)
                    })
                }
                Icon(
                    ResumeGlyph, null,
                    Modifier.size(minOf(30.dp, diameter - 22.dp)).graphicsLayer {
                        translationX = 2.dp.toPx() * push
                    },
                    tint = lerp(colors.onSurfaceVariant, colors.primary, 0.28f),
                )
            }
        }
        ExpressiveMenu(
            expanded = companionOpen,
            onDismissRequest = { companionOpen = false },
            items = listOf(
                ExpressiveMenuItem(stringResource(R.string.nav_continue_action), ResumeGlyph) { action.onResume() },
                ExpressiveMenuItem(stringResource(R.string.nav_open_details), Icons.Filled.Info) { action.onDetails() },
            ),
        )
    }
}

@Composable
private fun NavBarItems(
    items: List<NavItem>,
    selected: Int,
    showLabels: Boolean,
    onSelect: (Int) -> Unit,
    onPress: (Int) -> Unit,
    modifier: Modifier,
    incognitoLevel: Float = 0f,
) {
    val reduce = LocalReduceMotion.current
    val configuration = LocalConfiguration.current
    val iconsOnly = configuration.screenWidthDp < 520 && configuration.fontScale >= 1.35f
    val interactions = rememberPressReports(items.size, onPress)
    val pressScales = items.indices.map { i ->
        key(i) {
            val pressed by interactions[i].collectIsPressedAsState()
            animateFloatAsState(
                targetValue = if (pressed && !reduce) 0.95f else 1f,
                animationSpec = motionSpec(
                    if (pressed) tween(YomuMotion.PRESS_DOWN_MS, easing = GlassEase) else YomuMotion.pressReturnSpring(),
                ),
                label = "nav-tab-press-$i",
            )
        }
    }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val haptic = rememberHaptic()
    val colors = MaterialTheme.colorScheme
    // How "selected" each item is, from 0 to 1: its width, the indicator, the icon and the name all follow this value.
    val progress =
        remember(items.map { it.label }) { List(items.size) { i -> Animatable(if (i == selected) 1f else 0f) } }
    LaunchedEffect(progress, selected, reduce) {
        val spec = YomuMotion.navBarSpring<Float>()
        progress.fastForEachIndexed { i, a ->
            val target = if (i == selected) 1f else 0f
            if (a.value != target) {
                launch { if (reduce) a.snapTo(target) else a.animateTo(target, spec) }
            }
        }
    }
    val e: (Int) -> Float = { i -> progress[i].value.coerceIn(0f, 1f) }
    val palette = incognitoPalette()
    val normalSelection = lerp(colors.surfaceContainerHigh, colors.primary, 0.23f)
    val normalSelectedInk = lerp(colors.onSurface, colors.primary, 0.36f)
    val selection = if (incognitoLevel > 0f) lerp(normalSelection, palette.selectionFill, incognitoLevel) else normalSelection
    val selectedInk = if (incognitoLevel > 0f) lerp(normalSelectedInk, palette.selectedInk, incognitoLevel) else normalSelectedInk
    val badgeText = stringResource(R.string.nav_badge)
    val labelStyle = if (showLabels) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge
    val iconSize = FloatingNavBarDefaults.iconSize(showLabels)

    Layout(
        contents = listOf(
            // 0: touch targets with the ripple, one per item, as wide as the item; under everything else
            {
                items.forEachIndexed { i, item ->
                    val isSelected = i == selected
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .selectable(
                                selected = isSelected,
                                onClick = {
                                    if (!isSelected) haptic.perform()
                                    onSelect(i)
                                },
                                role = Role.Tab,
                                interactionSource = interactions[i],
                                indication = LocalIndication.current,
                            )
                            .semantics { text = AnnotatedString(if (item.badge) "${item.label}, $badgeText" else item.label) },
                    )
                }
            },
            // 1: outlined icons, under the capsule: it covers them while it slides past instead of washing them out
            {
                items.forEachIndexed { i, item ->
                    Icon(
                        item.icon,
                        null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(iconSize).clearAndSetSemantics {}.graphicsLayer {
                            dockIconMotion(e(i), false, pressScales[i].value, !reduce)
                        }
                            .then(if (item.badge) Modifier.badgeDot(colors.error, colors.surfaceContainerHigh) else Modifier),
                    )
                }
            },
            // 2: the sliding indicator
            {
                Box(Modifier.clip(CircleShape).background(selection))
            },
            // 3: filled icons on the capsule; each fades in as its item becomes selected
            {
                items.forEachIndexed { i, item ->
                    Icon(
                        item.selectedIcon,
                        null,
                        tint = selectedInk,
                        modifier = Modifier.size(iconSize).clearAndSetSemantics {}.graphicsLayer {
                            dockIconMotion(e(i), true, pressScales[i].value, !reduce)
                        }
                            .then(if (item.badge) Modifier.badgeDot(colors.error, selection) else Modifier),
                    )
                }
            },
            // 4: names
            {
                items.forEachIndexed { i, item ->
                    if (iconsOnly) {
                        Box(Modifier)
                    } else if (showLabels) {
                        Text(
                            item.label,
                            style = labelStyle,
                            color = if (i == selected) selectedInk else colors.onSurface,
                            maxLines = 2,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clearAndSetSemantics {}.graphicsLayer {
                                val s = pressScales[i].value
                                scaleX = s
                                scaleY = s
                            },
                        )
                    } else {
                        // Keep the word intact and anchored to its icon as the capsule opens.
                        Text(
                            item.label,
                            style = labelStyle,
                            color = selectedInk,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.clearAndSetSemantics {}.graphicsLayer {
                                val fraction = e(i)
                                alpha = ((fraction - 0.78f) / 0.22f).coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(0f, 0.5f)
                                val scale = fraction * pressScales[i].value
                                scaleX = scale
                                scaleY = scale
                            },
                        )
                    }
                }
            },
        ),
        modifier = modifier.let { m ->
            if (items.size <= 1) m else m.pointerInput(items.size) {
                var lastIndex = currentSelected
                detectHorizontalDragGestures(
                    onDragStart = { lastIndex = currentSelected },
                    onHorizontalDrag = { change, _ ->
                        val slot = (size.width.toFloat() / items.size).coerceAtLeast(1f)
                        val idx = (change.position.x / slot).toInt().coerceIn(0, items.lastIndex)
                        if (idx != lastIndex) {
                            lastIndex = idx
                            haptic.tick()
                            currentOnPress(idx)
                            currentOnSelect(idx)
                        }
                    },
                )
            }
        },
    ) { (targets, icons, indicator, filledIcons, labels), constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val n = items.size
        if (n == 0 || width <= 0) return@Layout layout(width, height) {}
        val fractions = FloatArray(n) { e(it) }
        val total = fractions.sum()

        val slotLeft = FloatArray(n)
        val slotWidth = FloatArray(n)
        val iconPlaceables = arrayOfNulls<Placeable>(n)
        val filledPlaceables = arrayOfNulls<Placeable>(n)
        val labelPlaceables = arrayOfNulls<Placeable>(n)
        val iconX = IntArray(n)
        val iconY = IntArray(n)
        val labelX = IntArray(n)
        val labelY = IntArray(n)
        var indicatorLeft = 0f
        var indicatorTop = 0
        var indicatorWidth = 0f
        val indicatorHeight: Int

        if (iconsOnly) {
            val slot = width.toFloat() / n
            indicatorHeight = height
            indicatorWidth = slot
            for (i in 0 until n) {
                slotLeft[i] = i * slot
                slotWidth[i] = slot
                val icon = icons[i].measure(Constraints())
                iconPlaceables[i] = icon
                filledPlaceables[i] = filledIcons[i].measure(Constraints())
                iconX[i] = (slotLeft[i] + (slot - icon.width) / 2f).roundToInt()
                iconY[i] = (height - icon.height) / 2
                if (total > 0f) indicatorLeft += fractions[i] * slotLeft[i] / total
            }
        } else if (showLabels) {
            // Equal slots; a 56×30 pill behind the icon, the name under it.
            val slot = width.toFloat() / n
            val pillW = minOf(56.dp.toPx(), slot - 4.dp.toPx())
            val pillH = 30.dp.roundToPx()
            indicatorHeight = pillH
            for (i in 0 until n) {
                slotLeft[i] = slot * i
                slotWidth[i] = slot
                val icon = icons[i].measure(Constraints())
                val label = labels[i].measure(Constraints(maxWidth = (slot - 4.dp.toPx()).roundToInt().coerceAtLeast(0)))
                iconPlaceables[i] = icon
                filledPlaceables[i] = filledIcons[i].measure(Constraints())
                labelPlaceables[i] = label
                val gap = 2.dp.roundToPx()
                val top = (height - (pillH + gap + label.height)) / 2
                indicatorTop = top
                iconX[i] = (slotLeft[i] + (slot - icon.width) / 2f).roundToInt()
                iconY[i] = top + (pillH - icon.height) / 2
                labelX[i] = (slotLeft[i] + (slot - label.width) / 2f).roundToInt()
                labelY[i] = top + pillH + gap
            }
            if (total > 0f) {
                var center = 0f
                for (i in 0 until n) center += fractions[i] * (slotLeft[i] + slotWidth[i] / 2f)
                center /= total
                indicatorLeft = center - pillW / 2f
                indicatorWidth = pillW
            }
        } else {
            // The selected item is as wide as its capsule (padding, icon, gap, name); the others share the rest.
            // While two items trade places, each one's extra width follows its progress, so the widths always add up.
            val padH = 16.dp.toPx()
            val gap = 8.dp.toPx()
            val minSlot = 48.dp.toPx()
            val base = width.toFloat() / n
            val maxCapsule = width - (n - 1) * minSlot
            val labelRoom = FloatArray(n)
            val extraFull = FloatArray(n)
            for (i in 0 until n) {
                val icon = icons[i].measure(Constraints())
                iconPlaceables[i] = icon
                filledPlaceables[i] = filledIcons[i].measure(Constraints())
                val natural = labels[i].maxIntrinsicWidth(height).toFloat()
                // Keep the complete name or centre the icon when five tabs share a narrow dock.
                val contentWidth = icon.width + gap + natural
                val fits = contentWidth + 12.dp.toPx() <= maxCapsule
                val capsule = if (fits) minOf(2 * padH + contentWidth, maxCapsule) else base
                labelRoom[i] = if (fits) natural else 0f
                extraFull[i] = if (n > 1) ((capsule - base) * n / (n - 1)).coerceAtLeast(0f) else 0f
            }
            var extraSum = 0f
            for (i in 0 until n) extraSum += fractions[i] * extraFull[i]
            val share = (width - extraSum) / n
            var x = 0f
            for (i in 0 until n) {
                slotLeft[i] = x
                slotWidth[i] = share + fractions[i] * extraFull[i]
                x += slotWidth[i]
                val icon = iconPlaceables[i]!!
                val f = fractions[i]
                val labelWidth = labelRoom[i].roundToInt()
                val label = labels[i].measure(Constraints.fixedWidth(labelWidth).copy(minHeight = 0, maxHeight = height))
                labelPlaceables[i] = label
                val labelGap = if (labelRoom[i] > 0f) gap else 0f
                val content = icon.width + f * (labelGap + labelRoom[i])
                val start = slotLeft[i] + (slotWidth[i] - content) / 2f
                iconX[i] = start.roundToInt()
                iconY[i] = (height - icon.height) / 2
                labelX[i] = (start + icon.width + f * labelGap).roundToInt()
                labelY[i] = (height - label.height) / 2
            }
            indicatorHeight = height
            if (total > 0f) {
                for (i in 0 until n) {
                    indicatorLeft += fractions[i] * slotLeft[i]
                    indicatorWidth += fractions[i] * slotWidth[i]
                }
                indicatorLeft /= total
                indicatorWidth /= total
            }
        }

        val indicatorPlaceable = indicator.firstOrNull()?.measure(Constraints.fixed(indicatorWidth.roundToInt().coerceAtLeast(0), indicatorHeight))
        val targetPlaceables = targets.mapIndexed { i, m: Measurable ->
            val left = slotLeft[i].roundToInt()
            val right = (slotLeft[i] + slotWidth[i]).roundToInt()
            m.measure(Constraints.fixed((right - left).coerceAtLeast(0), height))
        }
        // Drawn in placing order: ripples, outlined icons, the capsule, then what sits on the capsule.
        layout(width, height) {
            targetPlaceables.forEachIndexed { i, p -> p.place(slotLeft[i].roundToInt(), 0) }
            for (i in 0 until n) iconPlaceables[i]?.place(iconX[i], iconY[i])
            indicatorPlaceable?.placeWithLayer(indicatorLeft.roundToInt(), indicatorTop) { alpha = total.coerceIn(0f, 1f) }
            for (i in 0 until n) {
                filledPlaceables[i]?.place(iconX[i], iconY[i])
                labelPlaceables[i]?.place(labelX[i], labelY[i])
            }
        }
    }
}

private fun androidx.compose.ui.graphics.GraphicsLayerScope.dockIconMotion(
    fraction: Float, filled: Boolean, pressScale: Float, motionEnabled: Boolean,
) {
    alpha = if (filled) fraction else 1f - fraction
    val lift = if (motionEnabled) 4f * fraction * (1f - fraction) else 0f
    translationY = -2.dp.toPx() * lift
    scaleX = pressScale * (1f + 0.09f * lift)
    scaleY = scaleX
}

/** A dot on the icon's top end corner, ringed in the colour under it so it stands off the glyph. */
private fun Modifier.badgeDot(dot: Color, ring: Color): Modifier = drawWithContent {
    drawContent()
    val r = 3.dp.toPx()
    val center = Offset(size.width - r, r)
    drawCircle(ring, r + 1.5.dp.toPx(), center)
    drawCircle(dot, r, center)
}

/**
 * One interaction source per item that reports a press to [onPress] as soon as it starts (a finger down), before the
 * click that follows on release.
 */
@Composable
private fun rememberPressReports(count: Int, onPress: (Int) -> Unit): List<MutableInteractionSource> {
    val sources = remember(count) { List(count) { MutableInteractionSource() } }
    val report by rememberUpdatedState(onPress)
    LaunchedEffect(sources) {
        sources.forEachIndexed { i, source ->
            launch { source.interactions.collect { if (it is PressInteraction.Press) report(i) } }
        }
    }
    return sources
}

/** Rail for wide windows, in the same colours as the floating bar. */
@Composable
fun YomuNavRail(
    items: List<NavItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onPress: (Int) -> Unit = {},
    resume: NavResumeAction? = null,
) {
    val interactions = rememberPressReports(items.size, onPress)
    val incognito = LocalIncognito.current
    val palette = incognitoPalette()
    val indicatorColor = if (incognito) palette.selectionFill else MaterialTheme.colorScheme.glassSelection()
    val selectedInk = if (incognito) palette.selectedInk else MaterialTheme.colorScheme.onSurface
    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier.fillMaxHeight()) {
        Spacer(Modifier.height(Dimens.m))
        items.forEachIndexed { index, item ->
            val isSelected = index == selected
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelect(index) },
                interactionSource = interactions[index],
                icon = {
                    BadgedBox(badge = { if (item.badge) Badge() }) { Icon(if (isSelected) item.selectedIcon else item.icon, contentDescription = null) }
                },
                label = { Text(item.label) },
                colors = NavigationRailItemDefaults.colors(
                    indicatorColor = indicatorColor,
                    selectedIconColor = selectedInk,
                    selectedTextColor = selectedInk,
                ),
            )
        }
        if (resume != null) {
            Spacer(Modifier.height(Dimens.s))
            NavResumeButton(resume)
        }
    }
}
