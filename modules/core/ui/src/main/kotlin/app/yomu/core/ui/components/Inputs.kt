package app.yomu.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.isDarkScheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Cancel exits the search mode. The clear action only edits the current query. */
@Composable
fun CancelableSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    focusRequester: FocusRequester,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    glass: GlassBackdrop = GlassBackdrop.AlreadyBlurred,
    underlay: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    onSearch: (String) -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        SearchField(
            query, onQueryChange, placeholder, Modifier.weight(1f),
            onSearch = onSearch, focusRequester = focusRequester, trailing = trailing, glass = glass, underlay = underlay,
        )
        val reveal = LocalSearchReveal.current
        val close = if (reveal == null) Modifier else Modifier.searchRevealContent().graphicsLayer {
            val remaining = 1f - reveal.value.coerceIn(0f, 1f)
            scaleX = 1f - .35f * remaining
            scaleY = scaleX
            rotationZ = -45f * remaining
        }
        GlassIconButton(onClick = onCancel, modifier = close) {
            Icon(
                ActionIcons.Close, stringResource(R.string.close), Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (String) -> Unit = {},
    focusRequester: FocusRequester = remember { FocusRequester() },
    trailing: @Composable (() -> Unit)? = null,
    glass: GlassBackdrop = GlassBackdrop.AlreadyBlurred,
    placeholderModifier: Modifier = Modifier,
    compact: Boolean = false,
    underlay: Modifier = Modifier,
) {
    val reveal = LocalSearchReveal.current
    val colors = MaterialTheme.colorScheme
    val glassSize = remember { mutableStateOf(IntSize.Zero) }
    val expanded by remember(reveal) { derivedStateOf { reveal == null || reveal.value >= 1f } }
    val shared = glass == GlassBackdrop.AlreadyBlurred &&
        supportsGlassMaterial() && LocalGlassSurfaces.current != null
    val field = if (shared) {
        // Keep the same contact through the reveal. Replacing it at rest can miss onPlaced
        // and leave the fallback painted over the whole touch target instead of the inset glass.
        Modifier.glassMaterialPress(
            null, GlassFinishRole.Search, Color.Transparent, glassSize = glassSize, joinedOnly = !expanded,
        )
    } else Modifier.glassFieldPull(glassSize)
    Box(modifier.fillMaxWidth().then(field), contentAlignment = Alignment.Center) {
        Box(
            Modifier.matchParentSize().padding(vertical = 4.dp).onSizeChanged { glassSize.value = it }.layout { measurable, constraints ->
                val full = constraints.maxWidth
                val start = constraints.maxHeight.coerceAtMost(full)
                val progress = (reveal?.value ?: 1f).coerceIn(0f, 1f)
                val width = start + ((full - start) * progress).roundToInt()
                val child = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                // The field ends 8 dp before the close button. A 40 dp disc is centred in a 48 dp action.
                val endShift = (4.dp.toPx() * (1f - progress)).roundToInt()
                layout(full, child.height) { child.placeRelative(full - width + endShift, 0) }
            }.then(underlay).then(if (shared && expanded) Modifier else Modifier.glassFinish(GlassFinishRole.Search, CircleShape, glass)),
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch).focusRequester(focusRequester),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.onSurface),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
            decorationBox = { input ->
                val start = if (compact) 10.dp else 14.dp
                // Translate the decoration as one unit. The editor keeps its final line width and
                // selection while the moving lens and the text always retain the same gap.
                val travel = if (reveal == null) Modifier else Modifier.clipToBounds().layout { measurable, constraints ->
                    val row = measurable.measure(constraints)
                    val radius = ((row.height - 8.dp.roundToPx()).coerceIn(0, row.width)) / 2f
                    val distance = row.width - radius + 4.dp.toPx() - start.toPx() - 10.dp.toPx()
                    layout(row.width, row.height) {
                        row.placeRelative((distance * (1f - reveal.value.coerceIn(0f, 1f))).roundToInt(), 0)
                    }
                }
                Row(
                    travel.heightIn(min = Dimens.touch).padding(start = start, end = if (compact) 0.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(ActionIcons.Search, null, Modifier.size(20.dp).graphicsLayer {
                        scaleX = 1f + .2f * (1f - (reveal?.value ?: 1f))
                        scaleY = scaleX
                    }, tint = colors.onSurfaceVariant)
                    if (!compact) {
                        Box(Modifier.weight(1f).searchRevealContent().padding(horizontal = 8.dp, vertical = 6.dp), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    placeholder, modifier = placeholderModifier, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            input()
                        }
                        val reduce = LocalReduceMotion.current
                        AnimatedVisibility(
                            visible = query.isNotEmpty(),
                            enter = if (reduce) EnterTransition.None else
                                scaleIn(YomuMotion.fastSpatialSpring(), initialScale = .72f) +
                                    fadeIn(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase)),
                            exit = if (reduce) ExitTransition.None else
                                scaleOut(tween(YomuMotion.CONTENT_EXIT_MS), targetScale = .72f) +
                                    fadeOut(tween(YomuMotion.CONTENT_EXIT_MS)),
                        ) {
                            IconButton(enabled = query.isNotEmpty(), onClick = { onQueryChange("") }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Backspace, stringResource(R.string.clear), Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        trailing?.invoke()
                    }
                }
            },
        )
    }
}

data class ChipItem(val label: String, val selected: Boolean, val onClick: () -> Unit, val icon: ImageVector? = null)

@Composable
fun FilterChipsRow(items: List<ChipItem>, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(horizontal = Dimens.l)) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        items.forEach { item ->
            val reveal = remember(item.label) { BringIntoViewRequester() }
            var placed by remember(reveal) { mutableStateOf(false) }
            LaunchedEffect(item.selected, placed, reveal) {
                if (item.selected && placed) reveal.bringIntoView()
            }
            GlassPill(
                selected = item.selected,
                accent = item.selected,
                contentColor = if (item.selected) glassAccentContentColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = item.onClick,
                modifier = Modifier.bringIntoViewRequester(reveal).onPlaced { placed = true }.semantics { selected = item.selected },
            ) {
                Row(
                    Modifier.padding(horizontal = Dimens.m, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val icon = if (item.selected) ActionIcons.Check else item.icon
                    icon?.let { Icon(it, null, Modifier.size(18.dp).selectionLift(item.selected)) }
                    Text(
                        item.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (item.selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Animated dismiss action provided inside [YomuSheet] so buttons smoothly slide the sheet away. */
val LocalSheetDismiss = compositionLocalOf<(() -> Unit)?> { null }

/** True inside a [YomuSheet], allowing nested groups, chips and segmented controls to adapt to frosted glass surfaces. */
val LocalInsideSheet = compositionLocalOf { false }

// At the end of a list, Material otherwise passes the unused upward velocity
// to the already expanded sheet's spring. Keep downward drags for dismissal.
internal object SheetFlingBoundary : NestedScrollConnection {
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        Velocity(0f, available.y.coerceAtMost(0f))
}

/** Bottom sheet used instead of centred dialogs (one-handed use). */
@Composable
fun YomuSheet(
    onDismiss: () -> Unit,
    skipPartial: Boolean = true,
    previewBackground: Color? = null,
    maxHeightFraction: Float = 0.68f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartial)
    val scope = rememberCoroutineScope()
    val reduce = LocalReduceMotion.current
    val dark = isDarkScheme()
    val sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    var closing by remember { mutableStateOf(false) }
    val dismiss = remember(state, onDismiss, reduce) {
        {
            if (reduce) {
                onDismiss()
            } else {
                closing = true
                scope.launch {
                    try {
                        state.hide()
                    } finally {
                        onDismiss()
                    }
                }
            }
            Unit
        }
    }
    val blurEnabled = android.os.Build.VERSION.SDK_INT >= 31 && !reduce
    // Route scrim/back dismissals through the same animated path as the sheet's buttons. Calling [onDismiss]
    // directly removes the composable before the Material sheet can play its exit motion (and bypasses the
    // reduced-motion branch).
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = state,
        scrimColor = when {
            previewBackground != null -> Color.Transparent
            blurEnabled && dark -> Color.Black.copy(alpha = 0.42f)
            blurEnabled -> Color.Black.copy(alpha = 0.28f)
            else -> BottomSheetDefaults.ScrimColor
        },
        properties = if (previewBackground == null) {
            ModalBottomSheetDefaults.properties
        } else {
            ModalBottomSheetProperties(
                isAppearanceLightStatusBars = previewBackground.luminance() > 0.18f,
                isAppearanceLightNavigationBars = MaterialTheme.colorScheme.surfaceContainerLow.luminance() > 0.5f,
            )
        },
        shape = sheetShape,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        val windowBlurred = rememberSheetWindowBlur(
            enabled = blurEnabled && previewBackground == null,
            visible = !closing && state.targetValue != SheetValue.Hidden,
        )
        CompositionLocalProvider(
            LocalSheetDismiss provides dismiss,
            LocalInsideSheet provides true,
        ) {
            val maxSheetHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * maxHeightFraction).dp
            GlassOverlayHost {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxSheetHeight)
                        .glassSheetFinish(sheetShape, blurredWindow = windowBlurred)
                        .yomuAnimateContentSize(YomuMotion.EXPAND_MS)
                        .nestedScroll(SheetFlingBoundary)
                        .navigationBarsPadding()
                        .padding(bottom = Dimens.l),
                ) {
                    SheetDragHandle()
                    content()
                }
            }
        }
    }
}

@Composable
private fun rememberSheetWindowBlur(enabled: Boolean, visible: Boolean): Boolean {
    if (!enabled || android.os.Build.VERSION.SDK_INT < 31) return false
    val view = LocalView.current
    val density = LocalDensity.current
    val radiusPx = remember(density) { with(density) { 26.dp.roundToPx() } }
    var supported by remember(view) { mutableStateOf(false) }
    var entered by remember(view) { mutableStateOf(false) }
    LaunchedEffect(view) { entered = true }
    val fraction by animateFloatAsState(
        targetValue = if (entered && visible) 1f else 0f,
        animationSpec = tween(durationMillis = if (visible) 200 else 220, easing = FastOutSlowInEasing),
        label = "sheet-window-blur",
    )
    androidx.compose.runtime.DisposableEffect(view) {
        val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        val wm = window?.windowManager
        val canBlur = runCatching { wm?.isCrossWindowBlurEnabled == true }.getOrDefault(false)
        if (window != null && canBlur) {
            runCatching {
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply { blurBehindRadius = 0 }
                supported = true
            }
        }
        onDispose {
            if (window != null && supported) {
                runCatching {
                    window.attributes = window.attributes.apply { blurBehindRadius = 0 }
                    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                }
            }
        }
    }
    LaunchedEffect(view, supported, radiusPx, fraction) {
        if (!supported) return@LaunchedEffect
        val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: return@LaunchedEffect
        val target = (radiusPx * fraction).roundToInt().coerceIn(0, radiusPx)
        runCatching {
            if (window.attributes.blurBehindRadius != target) {
                window.attributes = window.attributes.apply { blurBehindRadius = target }
            }
        }
    }
    return supported
}

@Composable
private fun SheetDragHandle() {
    Box(
        Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 38.dp, height = 4.dp)
                .clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)),
        )
    }
}

@Composable
fun SheetTitle(
    text: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    showClose: Boolean = LocalInsideSheet.current && trailing == null,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else if (showClose) {
            LocalSheetDismiss.current?.let { dismiss ->
                GlassIconButton(onClick = dismiss) {
                    Icon(ActionIcons.Close, stringResource(R.string.close))
                }
            }
        }
    }
}

@Composable
fun SheetEmptyState(
    icon: ImageVector,
    message: String,
    modifier: Modifier = Modifier,
) {
    androidx.compose.material3.Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f),
        border = yomuCardBorder(),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Dimens.xl, vertical = Dimens.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Box(
                Modifier.size(44.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun SheetAction(
    icon: ImageVector,
    label: String,
    destructive: Boolean = false,
    subtitle: String? = null,
    showChevron: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val settingsStyle = LocalSettingsStyle.current
    val insideSheet = LocalInsideSheet.current
    val useGlassBadge = settingsStyle || insideSheet
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val badgeTint = if (destructive) MaterialTheme.colorScheme.error.copy(alpha = 0.14f) else Color.Transparent
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = if (useGlassBadge) 4.dp else 0.dp)
            .clip(RoundedCornerShape(16.dp))
            .heightIn(min = if (useGlassBadge) 58.dp else Dimens.touch)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (useGlassBadge) Dimens.s else Dimens.l, vertical = Dimens.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (useGlassBadge) Dimens.m else Dimens.l),
    ) {
        if (useGlassBadge) {
            Box(
                Modifier.size(36.dp).glassFinish(GlassFinishRole.Tool, CircleShape, tintOverlay = badgeTint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp).actionIconPress(interaction), tint = color)
            }
        } else {
            Icon(icon, contentDescription = null, modifier = Modifier.actionIconPress(interaction), tint = color)
        }
        Column(Modifier.weight(1f)) {
            Text(
                label,
                color = color,
                style = if (useGlassBadge) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (showChevron && !destructive) {
            Icon(
                ActionIcons.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(16.dp).actionChevronPress(interaction),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Secondary-ink section label inside a bottom sheet (matches the Yomu Glass options sheets). */
@Composable
fun SheetSectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = Dimens.xl, vertical = Dimens.xs),
    )
}

/** Subtle inset hairline separating flush rows inside a [SettingsGroup] or [SheetListCard]. */
@Composable
fun SheetRowDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = Dimens.l),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f),
    )
}

/** Single-clip tonal card for scrollable or lazy lists inside a [YomuSheet]. */
@Composable
fun SheetListCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val insideSheet = LocalInsideSheet.current
    val dark = isDarkScheme()
    val shape = MaterialTheme.shapes.large
    val color = if (insideSheet) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.065f else 0.042f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Surface(
        shape = shape,
        color = color,
        border = if (insideSheet) null else yomuCardBorder(),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l, vertical = Dimens.xs + Dimens.xxs)
            .then(if (insideSheet) Modifier.glassSheetCardRim(shape, dark) else Modifier),
        content = content,
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    YomuAlertDialog(
        title = title,
        onDismiss = onDismiss,
        text = text?.let { body -> { Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        confirmButton = { requestClose ->
            GlassButton(accent = !destructive, destructive = destructive, onClick = { requestClose(onConfirm) }) { Text(confirmLabel) }
        },
        dismissButton = { requestClose ->
            YomuSecondaryButton(onClick = requestClose) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String = "",
    label: String? = null,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    YomuAlertDialog(
        title = title,
        onDismiss = onDismiss,
        text = {
            if (singleLine) {
                GlassTextField(value, { value = it }, Modifier.fillMaxWidth(), label = label?.let { { Text(it) } }, keyboardOptions = keyboardOptions)
            } else GlassTextField(
                singleLine = false,
                value = value,
                onValueChange = { value = it },
                label = label?.let { { Text(it) } },
                minLines = 4,
                keyboardOptions = keyboardOptions,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { requestClose ->
            GlassButton(onClick = { requestClose { onConfirm(value.trim()) } }, enabled = value.isNotBlank(), accent = true) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { requestClose ->
            YomuSecondaryButton(onClick = requestClose) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
fun <T> ChoiceDialog(title: String, options: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit, onDismiss: () -> Unit, message: String? = null) {
    YomuAlertDialog(
        title = title,
        onDismiss = onDismiss,
        text = {
            val hide = LocalSheetDismiss.current ?: onDismiss
            Column {
                if (message != null) {
                    Text(
                        message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = Dimens.s),
                    )
                }
                // Long lists (translation languages, TTS voices, chapters) must be scrollable: with a plain Column the
                // items below the dialog edge were unreachable.
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(options) { (value, label) ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 4.dp).clip(MaterialTheme.shapes.medium)
                                .heightIn(min = Dimens.touch)
                                .selectable(selected = value == selected, role = Role.RadioButton, onClick = { onSelect(value); hide() })
                                .padding(horizontal = Dimens.s),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            YomuRadioButton(selected = value == selected, onClick = null)
                            Text(label, modifier = Modifier.padding(start = Dimens.m))
                        }
                    }
                }
            }
        },
        confirmButton = { requestClose ->
            YomuSecondaryButton(onClick = { requestClose(null) }) { Text(stringResource(R.string.close)) }
        },
    )
}

/** Shows a snackbar with an Undo action; [onUndo] runs when the user taps it. */
suspend fun SnackbarHostState.showUndo(message: String, undoLabel: String, onUndo: () -> Unit) {
    val r = showSnackbar(message, actionLabel = undoLabel, withDismissAction = true, duration = SnackbarDuration.Long)
    if (r == SnackbarResult.ActionPerformed) onUndo()
}

// ---- Preference items (settings screens, reader sheets) ----

/** Opt in from the settings detail pane. Reader overlays retain their compact native layout. */
val LocalSettingsStyle = compositionLocalOf { false }

@Composable
private fun preferenceTitleStyle() =
    if (LocalSettingsStyle.current) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge

@Composable
fun PreferenceHeader(text: String) {
    Text(
        text,
        style = if (LocalSettingsStyle.current) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
        fontWeight = if (LocalSettingsStyle.current) FontWeight.SemiBold else null,
        color = if (LocalSettingsStyle.current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            start = if (LocalSettingsStyle.current) Dimens.xl else Dimens.l,
            end = Dimens.l,
            top = Dimens.l,
            bottom = Dimens.xs,
        ).semantics { heading() },
    )
}

/** Shared leading column for settings and collapsible groups. */
@Composable
fun PrefIcon(icon: ImageVector, enabled: Boolean = true, modifier: Modifier = Modifier) {
    if (LocalSettingsStyle.current) {
        Box(Modifier.size(36.dp).glassFinish(GlassFinishRole.Tool, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f))
        }
        return
    }
    Icon(
        icon,
        contentDescription = null,
        modifier = modifier.size(24.dp),
        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.84f else 0.38f),
    )
}

@Composable
fun PreferenceItem(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    showChevron: Boolean = true,
    iconModifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (LocalSettingsStyle.current) 4.dp else 0.dp)
            .clip(RoundedCornerShape(16.dp))
            .heightIn(min = if (LocalSettingsStyle.current) 60.dp else 56.dp)
            .then(if (onClick != null && enabled) Modifier.clickable(interaction, LocalIndication.current, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = if (LocalSettingsStyle.current) Dimens.s else Dimens.l, vertical = Dimens.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (LocalSettingsStyle.current) Dimens.m else Dimens.l),
    ) {
        if (icon != null) {
            val glyph = if (enabled && onClick != null) iconModifier.actionIconPress(interaction) else iconModifier
            PrefIcon(icon, enabled, glyph)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = preferenceTitleStyle(), color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
            if (!summary.isNullOrBlank()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) {
            trailing()
        } else if (LocalSettingsStyle.current && onClick != null && showChevron) {
            Icon(
                ActionIcons.ChevronRight,
                null,
                Modifier.size(16.dp).then(if (enabled) Modifier.actionChevronPress(interaction) else Modifier),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PreferenceSwitch(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, summary: String? = null, icon: ImageVector? = null, enabled: Boolean = true) {
    val haptic = rememberHaptic()
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (LocalSettingsStyle.current) 4.dp else 0.dp)
            .clip(RoundedCornerShape(16.dp))
            .heightIn(min = if (LocalSettingsStyle.current) 60.dp else 56.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interaction,
                indication = LocalIndication.current,
            ) { haptic.toggle(it); onCheckedChange(it) }
            .padding(horizontal = if (LocalSettingsStyle.current) Dimens.s else Dimens.l, vertical = Dimens.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (LocalSettingsStyle.current) Dimens.m else Dimens.l),
    ) {
        if (icon != null) PrefIcon(icon, enabled, Modifier.selectionLift(checked).actionIconPress(interaction))
        Column(Modifier.weight(1f)) {
            Text(title, style = preferenceTitleStyle(), color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.4f))
            if (!summary.isNullOrBlank()) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.5f))
            }
        }
        YomuSwitch(checked = checked, onCheckedChange = null, enabled = enabled, interactionSource = interaction)
    }
}

@Composable
fun PreferenceSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    valueLabel: (Float) -> String,
    steps: Int = 0,
    icon: ImageVector? = null,
    summary: String? = null,
) {
    val settingsStyle = LocalSettingsStyle.current
    Column(Modifier.fillMaxWidth().padding(horizontal = if (settingsStyle) Dimens.m else Dimens.l, vertical = Dimens.s)) {
        // The thumb follows the finger in local state; the setting is written once, when the finger lifts. Writing on
        // every frame used to hit DataStore and re-layout the reader for each movement.
        var local by remember(value) { androidx.compose.runtime.mutableFloatStateOf(value) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (settingsStyle) Dimens.m else Dimens.l)) {
            if (icon != null) PrefIcon(icon)
            Text(title, style = preferenceTitleStyle(), modifier = Modifier.weight(1f))
            Text(valueLabel(local), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        if (!summary.isNullOrBlank()) {
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val haptic = rememberHaptic()
        ExpressiveSlider(
            value = local,
            onValueChange = { v -> local = v; if (steps > 0 && v != value) haptic.tick() },
            onValueChangeFinished = { onValueChange(local) },
            valueRange = range,
            valueLabel = valueLabel,
            steps = steps,
        )
    }
}

@Composable
fun <T> PreferenceChoice(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    icon: ImageVector? = null,
    summary: String? = null,
    optionIcons: Map<T, ImageVector> = emptyMap(),
) {
    var open by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == selected }?.second
    // A description replaces the value under the title, so the value moves to the end of the row.
    val trailing = if (summary != null && current != null) {
        @Composable {
            Text(current, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
    } else {
        null
    }
    if (options.size <= 4) {
        Box {
            PreferenceItem(title, summary ?: current, icon, onClick = { open = true }, trailing = trailing)
            YomuDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (value, label) ->
                    YomuMenuItem(
                        text = label,
                        icon = optionIcons[value],
                        selected = value == selected,
                        onClick = {
                            open = false
                            onSelect(value)
                        },
                    )
                }
            }
        }
    } else {
        PreferenceItem(title, summary ?: current, icon, onClick = { open = true }, trailing = trailing)
        if (open) ChoiceDialog(title, options, selected, onSelect, onDismiss = { open = false })
    }
}
