package app.yomu.core.ui.components

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.key
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import app.yomu.core.ui.theme.isDarkScheme
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

@Immutable
class NavResumeAction(val title: String, val onResume: () -> Unit, val onDetails: () -> Unit, val progress: Float? = null)

/** One destination of the navigation bar or rail; [badge] puts a small dot on its icon (an update in Settings). */
@Immutable
data class NavItem(val label: String, val icon: ImageVector, val selectedIcon: ImageVector, val badge: Boolean = false, val tab: NavTab? = null)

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
fun NavTab.item(): NavItem = NavItem(stringResource(label), icon, selectedIcon, tab = this)

/**
 * A floating pill above the system navigation. Its box is transparent: on the top-level screens the content runs on
 * under it (see [LocalNavBarInset]). Equal slots keep the icons still during selection.
 * [showLabels] gives names extra room. Touch feedback runs independently of whether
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
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val imeOpen by remember(density, ime) { androidx.compose.runtime.derivedStateOf { ime.getBottom(density) > 0 } }
    BoxWithConstraints(
        modifier
            .then(if (imeOpen) Modifier.clearAndSetSemantics {} else Modifier)
            .fillMaxWidth().windowInsetsPadding(windowInsets).padding(top = Dimens.xs, bottom = Dimens.m),
        contentAlignment = Alignment.Center,
    ) {

        val glass = backdrop?.let { GlassBackdrop.Capture(it) }
            ?: if (translucentFallback) GlassBackdrop.AlreadyBlurred else GlassBackdrop.Solid
        val group = if (supportsGlassMaterial()) LocalGlassSurfaces.current else null
        val tint = palette.dockTint.copy(alpha = palette.dockTint.alpha * incognitoLevel)
        val dock = rememberGlassMaterial(group, glass, tint)
        val action = rememberGlassMaterial(group, glass)
        if (group != null) Spacer(Modifier.matchParentSize().joinedGlass(group, glass))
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
                modifier = Modifier.weight(1f).glassDockPull(dock),
            ) {
                Box {
                    Spacer(
                        Modifier.matchParentSize().unjoinedGlass(dock).glassFinish(
                            GlassFinishRole.Dock, CircleShape, glass, tintOverlay = tint,
                            rimTint = palette.rim.copy(alpha = incognitoLevel),
                        ),
                    )
                    NavBarItems(
                        items = items,
                        selected = selected,
                        showLabels = showLabels,
                        onSelect = onSelect,
                        onPress = onPress,
                        incognitoLevel = incognitoLevel,
                        modifier = Modifier
                            .height(FloatingNavBarDefaults.pillHeight(showLabels))
                            .padding(horizontal = if (compact) 0.dp else 6.dp, vertical = 0.dp),
                    )
                }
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
                        inDock = true,
                        material = action,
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
    inDock: Boolean = false,
    material: GlassMaterial? = null,
    backdrop: HazeState? = null,
    diameter: androidx.compose.ui.unit.Dp = 48.dp,
    translucentFallback: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(R.string.nav_continue_reading_content_description, action.title)
    val reduceResume = LocalReduceMotion.current
    var tapped by remember { mutableStateOf(false) }
    val impulse by animateFloatAsState(
        if (tapped) 1f else 0f, motionSpec(tween(80)), label = "resume-forward",
        finishedListener = { tapped = false },
    )
    val interaction = remember { MutableInteractionSource() }
    val fraction = action.progress?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    val locale = LocalConfiguration.current.locales[0]
    val percent = remember(locale, fraction) {
        fraction?.let { java.text.NumberFormat.getPercentInstance(locale).format(it) }
    }
    val rail = if (!inDock) Modifier.controlPaint(
        interaction, GlassFinishRole.Dock.base(colors.background, colors.surfaceContainerHigh, isDarkScheme()),
        CircleShape, enabled = true,
    ) else null
    val shape = CircleShape
    var companionOpen by remember { mutableStateOf(false) }
    val haptic = rememberHaptic()

    Box {
        Surface(
            modifier = rail?.surface ?: Modifier.dockActionPull(interaction, material),
            shape = shape,
            color = Color.Transparent,
            contentColor = colors.onSurface,
        ) {
            Box(
                Modifier.size(diameter)
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = if (LocalReduceMotion.current) LocalIndication.current else null,
                        role = Role.Button,
                        onClick = { tapped = !reduceResume; action.onResume() },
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
                if (rail?.joined != true) Spacer(
                    Modifier.matchParentSize().unjoinedGlass(material).glassFinish(
                        GlassFinishRole.Dock, shape,
                        backdrop?.let { GlassBackdrop.Capture(it) }
                            ?: if (translucentFallback) GlassBackdrop.AlreadyBlurred else GlassBackdrop.Solid,
                    ),
                )
                if (fraction != null) {
                    val sweep = key(action.title) { animateMotionFloat(fraction, "resume-progress") }
                    Spacer(Modifier.size(diameter - 6.dp).drawBehind {
                        val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(colors.onSurface.copy(alpha = 0.10f), style = stroke)
                        drawArc(colors.primary, -90f, 360f * sweep.value, false, style = stroke)
                    })
                }
                Icon(
                    ResumeGlyph, null,
                    Modifier.size(minOf(24.dp, diameter - 26.dp)).graphicsLayer { translationX = impulse * 1.dp.toPx() },
                    tint = colors.onSurface,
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

/** Used by the isolated planQa benchmark to compare the original dock with the moving one. */
val LocalAnimatedDock = androidx.compose.runtime.staticCompositionLocalOf { true }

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
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val lastTab = remember { intArrayOf(selected) }
    val direction = remember(selected) {
        val sign = if ((selected < lastTab[0]) != rtl) -1 else 1
        lastTab[0] = selected
        sign
    }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val haptic = rememberHaptic()
    val colors = MaterialTheme.colorScheme
    val selectedInk = lerp(colors.onSurface, incognitoPalette().selectedInk, incognitoLevel)
    val muted = selectedInk.copy(alpha = 0.63f)
    val badgeText = stringResource(R.string.nav_badge)
    val labelStyle = if (showLabels) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall
    val iconSize = FloatingNavBarDefaults.iconSize(showLabels)
    val animatedDock = LocalAnimatedDock.current
    Row(
        modifier = modifier.let { m ->
            if (items.size <= 1) m else m.pointerInput(items.size, rtl) {
                var lastIndex = currentSelected
                detectHorizontalDragGestures(
                    onDragStart = { lastIndex = currentSelected },
                    onHorizontalDrag = { change, _ ->
                        // A pull beyond the dock should stretch it without selecting an edge tab.
                        if (change.position.y !in 0f..size.height.toFloat() ||
                            change.position.x !in 0f..size.width.toFloat()
                        ) return@detectHorizontalDragGestures
                        val slot = (size.width.toFloat() / items.size).coerceAtLeast(1f)
                        val x = if (rtl) size.width - change.position.x else change.position.x
                        val idx = (x / slot).toInt().coerceIn(0, items.lastIndex)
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
    ) {
        items.forEachIndexed { i, item ->
            val chosen = i == selected
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight()
                    .selectable(
                        selected = chosen,
                        onClick = {
                            if (!chosen) haptic.perform()
                            onSelect(i)
                        },
                        role = Role.Tab,
                        interactionSource = interactions[i],
                        indication = if (reduce) LocalIndication.current else null,
                    )
                    .semantics { text = AnnotatedString(if (item.badge) "${item.label}, $badgeText" else item.label) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                Box(
                    Modifier.size(iconSize)
                        .then(if (item.badge) Modifier.badgeDot(colors.error, colors.surfaceContainerHigh) else Modifier),
                ) {
                    if (!animatedDock) {
                        val weight by animateFloatAsState(
                            if (chosen) 1f else 0f, motionSpec(tween(130, easing = GlassEase)), label = "dock-baseline",
                        )
                        Icon(item.icon, null, Modifier.size(iconSize).graphicsLayer { alpha = 1f - weight }, tint = muted)
                        Icon(item.selectedIcon, null, Modifier.size(iconSize).graphicsLayer { alpha = weight }, tint = selectedInk)
                    } else key(item.tab) {
                        DockIcon(item, chosen, selectedInk, Modifier.size(iconSize), direction, muted)
                    }
                }
                if (!iconsOnly) {
                    val emphasis = animateMotionFloat(if (chosen) 1f else 0f, "dock-label")
                    val maxFont = labelStyle.fontSize
                    val minFont = if (showLabels) 9.sp else 8.5.sp
                    var fontSize by remember(item.label, labelStyle) { mutableStateOf(maxFont) }
                    var tightSpacing by remember(item.label, labelStyle) { mutableStateOf(false) }
                    Text(
                        item.label,
                        style = labelStyle.copy(
                            fontSize = fontSize,
                            letterSpacing = if (tightSpacing) 0.sp else labelStyle.letterSpacing,
                        ),
                        color = selectedInk,
                        maxLines = if (showLabels) 2 else 1,
                        softWrap = showLabels,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { result ->
                            val overflows = result.didOverflowWidth ||
                                result.hasVisualOverflow ||
                                (result.lineCount > 0 && result.isLineEllipsized(result.lineCount - 1))
                            if (overflows) {
                                if (!tightSpacing && labelStyle.letterSpacing > 0.sp) {
                                    tightSpacing = true
                                } else if (fontSize > minFont) {
                                    fontSize = (fontSize.value - 0.5f).coerceAtLeast(minFont.value).sp
                                }
                            }
                        },
                        modifier = Modifier
                            .padding(horizontal = 1.dp)
                            .clearAndSetSemantics {}
                            .graphicsLayer {
                                val t = emphasis.value
                                alpha = .63f + .37f * t
                                translationY = -1.5.dp.toPx() * 4f * t * (1f - t)
                            },
                    )
                }
            }
        }
    }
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
    val centers = remember(items.map { it.tab }) { mutableStateMapOf<Int, Float>() }
    var origin by remember { mutableStateOf(0f) }
    val position = animateFloatAsState(selected.toFloat(), motionSpec(tween(300, easing = GlassEase)), label = "rail-position")
    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier.fillMaxHeight()) {
        Spacer(Modifier.height(Dimens.m))
        Column(
            Modifier.onGloballyPositioned { origin = it.positionInRoot().y }.drawBehind {
                if (selected !in items.indices) return@drawBehind
                val pos = position.value.coerceIn(0f, items.lastIndex.toFloat())
                val low = pos.toInt()
                val fraction = pos - low
                val start = centers[low] ?: return@drawBehind
                val end = centers[low + 1] ?: start
                val y = start + (end - start) * fraction - origin
                val h = 32.dp.toPx() + (end - start) * fraction * (1f - fraction)
                val w = 56.dp.toPx().coerceAtMost(size.width)
                drawRoundRect(indicatorColor, Offset(center.x - w / 2, y - h / 2), Size(w, h), CornerRadius(h / 2))
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items.forEachIndexed { index, item ->
                val isSelected = index == selected
                NavigationRailItem(
                    selected = isSelected,
                    onClick = { onSelect(index) },
                    interactionSource = interactions[index],
                    icon = {
                        BadgedBox(badge = { if (item.badge) Badge() }) {
                            key(item.tab) {
                                DockIcon(
                                    item, isSelected, androidx.compose.material3.LocalContentColor.current,
                                    Modifier.size(24.dp).onGloballyPositioned {
                                        centers[index] = it.positionInRoot().y + it.size.height / 2f
                                    },
                                )
                            }
                        }
                    },
                    label = { Text(item.label) },
                    colors = NavigationRailItemDefaults.colors(
                        indicatorColor = Color.Transparent,
                        selectedIconColor = selectedInk,
                        selectedTextColor = selectedInk,
                    ),
                )
            }
        }
        if (resume != null) {
            Spacer(Modifier.height(Dimens.s))
            NavResumeButton(resume)
        }
    }
}
