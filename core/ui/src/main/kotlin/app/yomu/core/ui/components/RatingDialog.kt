package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** UI mirror of the user's chosen primary rating scale (decoupled from `:domain`). */
enum class UiRatingScale { TIER, STARS_5, SCORE_10, SCORE_100 }

@Immutable
data class TierPlacementInfo(
    val tierName: String,
    val tierColorArgb: Int,
    val rankInTier: Int,
)

@Immutable
data class WorkRatingInfo(
    val score100: Int = 0,
    val tier: TierPlacementInfo? = null,
)

@Stable
interface AppRatingController {
    val primaryScale: UiRatingScale

    @Composable
    fun observeWork(workKey: String, fallbackStars5: Int): WorkRatingInfo

    fun setScore100(workKey: String, bookId: Long?, catalogItemId: Long?, score100: Int)

    fun openTierList(workKey: String? = null)
}

val LocalRatingController = staticCompositionLocalOf<AppRatingController?> { null }

internal fun score100ToStars5(score100: Int): Int {
    val s = score100.coerceIn(0, 100)
    return if (s == 0) 0 else ((s + 10) / 20).coerceIn(1, 5)
}

internal fun score100ToScore10(score100: Int): Int {
    val s = score100.coerceIn(0, 100)
    return if (s == 0) 0 else ((s + 5) / 10).coerceIn(1, 10)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdaptiveWorkRatingRow(
    label: String,
    workKey: String,
    bookId: Long?,
    catalogItemId: Long?,
    title: String,
    fallbackStars5: Int,
    onFallbackStars5: (Int) -> Unit,
    onOpenStarDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val controller = LocalRatingController.current
    val scale = controller?.primaryScale ?: UiRatingScale.STARS_5
    val info = controller?.observeWork(workKey, fallbackStars5) ?: WorkRatingInfo(score100 = fallbackStars5 * 20)
    val haptic = rememberHaptic()
    var pickerOpen by remember { mutableStateOf(false) }

    fun applyScore100(score100: Int) {
        val clamped = score100.coerceIn(0, 100)
        controller?.setScore100(workKey, bookId, catalogItemId, clamped)
        onFallbackStars5(score100ToStars5(clamped))
    }

    when (scale) {
        UiRatingScale.STARS_5 -> {
            val currentStars = score100ToStars5(info.score100).takeIf { info.score100 > 0 } ?: fallbackStars5
            Column(
                modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenStarDialog)
                    .padding(horizontal = Dimens.m, vertical = Dimens.s),
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(label, style = MaterialTheme.typography.titleSmall)
                    if (currentStars > 0) {
                        Text(
                            "$currentStars/5",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                RatingStars(
                    current = currentStars,
                    onRate = { star ->
                        haptic.confirm()
                        val next = if (star == currentStars) 0 else star
                        applyScore100(next * 20)
                    },
                )
            }
        }
        UiRatingScale.TIER -> {
            val tier = info.tier
            PreferenceItem(
                title = label,
                summary = if (tier != null) {
                    stringResource(CoreR.string.rating_tier_place, tier.tierName, tier.rankInTier)
                } else {
                    stringResource(CoreR.string.rating_tier_open)
                },
                icon = Icons.Outlined.AutoAwesome,
                onClick = {
                    haptic.tick()
                    controller?.openTierList(workKey)
                },
                trailing = if (tier != null) {
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        ) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(tier.tierColorArgb)),
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    null
                },
            )
        }
        UiRatingScale.SCORE_10 -> {
            val score10 = score100ToScore10(info.score100)
            PreferenceItem(
                title = label,
                summary = if (score10 > 0) "$score10/10" else stringResource(CoreR.string.rating_rate_10),
                icon = if (score10 > 0) YomuStar else YomuStarOutline,
                onClick = {
                    haptic.tick()
                    pickerOpen = true
                },
            )
        }
        UiRatingScale.SCORE_100 -> {
            val score100 = info.score100.coerceIn(0, 100)
            PreferenceItem(
                title = label,
                summary = if (score100 > 0) "$score100/100" else stringResource(CoreR.string.rating_rate_100),
                icon = if (score100 > 0) YomuStar else YomuStarOutline,
                onClick = {
                    haptic.tick()
                    pickerOpen = true
                },
            )
        }
    }

    if (pickerOpen && (scale == UiRatingScale.SCORE_10 || scale == UiRatingScale.SCORE_100)) {
        ScorePickerSheet(
            title = title,
            scale = scale,
            current100 = info.score100,
            onSave100 = { next -> applyScore100(next) },
            onDismiss = { pickerOpen = false },
        )
    }
}

/**
 * Compact adaptive rating control for inline action rows (e.g. TitleScreen alongside status picker).
 * Renders 5 stars or a lightweight [YomuTextButton] matching neighboring inline controls.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdaptiveWorkRating(
    workKey: String,
    bookId: Long?,
    catalogItemId: Long?,
    title: String,
    fallbackStars5: Int,
    onFallbackStars5: (Int) -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") compact: Boolean = false,
) {
    val controller = LocalRatingController.current
    val scale = controller?.primaryScale ?: UiRatingScale.STARS_5
    val info = controller?.observeWork(workKey, fallbackStars5) ?: WorkRatingInfo(score100 = fallbackStars5 * 20)
    val haptic = rememberHaptic()
    var pickerOpen by remember { mutableStateOf(false) }

    fun applyScore100(score100: Int) {
        val clamped = score100.coerceIn(0, 100)
        controller?.setScore100(workKey, bookId, catalogItemId, clamped)
        onFallbackStars5(score100ToStars5(clamped))
    }

    when (scale) {
        UiRatingScale.STARS_5 -> {
            val currentStars = score100ToStars5(info.score100).takeIf { info.score100 > 0 } ?: fallbackStars5
            RatingStars(
                current = currentStars,
                onRate = { star ->
                    haptic.confirm()
                    val next = if (star == currentStars) 0 else star
                    applyScore100(next * 20)
                },
                modifier = modifier,
            )
        }
        UiRatingScale.TIER -> {
            val tier = info.tier
            YomuTextButton(
                onClick = {
                    haptic.tick()
                    controller?.openTierList(workKey)
                },
                modifier = modifier,
            ) {
                if (tier != null) {
                    Box(
                        Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(tier.tierColorArgb)),
                    )
                    Spacer(Modifier.width(Dimens.s))
                    Text(
                        stringResource(CoreR.string.rating_tier_place, tier.tierName, tier.rankInTier),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(Dimens.xs))
                    Text(
                        stringResource(CoreR.string.rating_tier_open),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp))
            }
        }
        UiRatingScale.SCORE_10 -> {
            val score10 = score100ToScore10(info.score100)
            YomuTextButton(
                onClick = { haptic.tick(); pickerOpen = true },
                modifier = modifier,
            ) {
                Icon(
                    if (score10 > 0) YomuStar else YomuStarOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(Dimens.xs))
                Text(
                    text = if (score10 > 0) "$score10/10" else stringResource(CoreR.string.rating_rate_10),
                    maxLines = 1,
                )
            }
        }
        UiRatingScale.SCORE_100 -> {
            val score100 = info.score100.coerceIn(0, 100)
            YomuTextButton(
                onClick = { haptic.tick(); pickerOpen = true },
                modifier = modifier,
            ) {
                Icon(
                    if (score100 > 0) YomuStar else YomuStarOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(Dimens.xs))
                Text(
                    text = if (score100 > 0) "$score100/100" else stringResource(CoreR.string.rating_rate_100),
                    maxLines = 1,
                )
            }
        }
    }

    if (pickerOpen && (scale == UiRatingScale.SCORE_10 || scale == UiRatingScale.SCORE_100)) {
        ScorePickerSheet(
            title = title,
            scale = scale,
            current100 = info.score100,
            onSave100 = { next -> applyScore100(next) },
            onDismiss = { pickerOpen = false },
        )
    }
}

/** Formats the active scale's score badge for card headers (e.g. `4/5`, `8/10`, `87/100`, or `S · #1`). */
@Composable
fun adaptiveRatingLabel(workKey: String, fallbackStars5: Int): String? {
    val controller = LocalRatingController.current
    val scale = controller?.primaryScale ?: UiRatingScale.STARS_5
    val info = controller?.observeWork(workKey, fallbackStars5) ?: WorkRatingInfo(score100 = fallbackStars5 * 20)
    return when (scale) {
        UiRatingScale.STARS_5 -> {
            val s = score100ToStars5(info.score100).takeIf { info.score100 > 0 } ?: fallbackStars5
            if (s > 0) "$s/5" else null
        }
        UiRatingScale.SCORE_10 -> score100ToScore10(info.score100).takeIf { it > 0 }?.let { "$it/10" }
        UiRatingScale.SCORE_100 -> info.score100.takeIf { it > 0 }?.let { "$it/100" }
        UiRatingScale.TIER -> info.tier?.let { stringResource(CoreR.string.rating_tier_place, it.tierName, it.rankInTier) }
    }
}

/**
 * Symmetrical 5×2 tactile tile grid (`1–5` / `6–10`) matching Yomu's surface hierarchy.
 * Guarantees 48 dp touch targets and balanced layout at every screen width without uneven 7+3 wraps.
 */
@Composable
fun Score10Grid(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = rememberHaptic()
    val scheme = MaterialTheme.colorScheme
    val accentBg = yomuAccentContainerColor()
    val accentFg = yomuAccentContentColor()
    val idleBg = if (LocalInsideSheet.current) {
        scheme.surfaceContainerHigh.copy(alpha = 0.72f)
    } else {
        scheme.surfaceContainerHigh
    }
    val idleBorder = scheme.outlineVariant.copy(alpha = 0.35f)
    val tileShape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        listOf(1..5, 6..10).forEach { range ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                for (n in range) {
                    val isSelected = selected == n
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) accentBg else idleBg,
                        animationSpec = motionSpec(),
                        label = "score10-bg-$n",
                    )
                    val fg by animateColorAsState(
                        targetValue = if (isSelected) accentFg else scheme.onSurface,
                        animationSpec = motionSpec(),
                        label = "score10-fg-$n",
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (isSelected) 1.03f else 1f,
                        animationSpec = motionSpec(),
                        label = "score10-scale-$n",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(tileShape)
                            .background(bg)
                            .then(
                                if (!isSelected) Modifier.border(1.dp, idleBorder, tileShape)
                                else Modifier,
                            )
                            .clickable(
                                role = Role.RadioButton,
                                onClick = {
                                    haptic.confirm()
                                    onSelect(if (isSelected) 0 else n)
                                },
                            )
                            .semantics { this.selected = isSelected },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = n.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = fg,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreReadout(
    value: Int,
    max: Int,
) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (value > 0) {
            AnimatedCounter(
                count = value,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                ),
            )
        } else {
            Text(
                text = "—",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "/ $max",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScorePickerSheet(
    title: String,
    scale: UiRatingScale,
    current100: Int,
    onSave100: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptic = rememberHaptic()
    var slider100 by remember(current100) { mutableIntStateOf(current100.coerceIn(0, 100)) }
    YomuSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.l)
                .padding(bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SheetTitle(title)
            if (scale == UiRatingScale.SCORE_10) {
                val cur10 = score100ToScore10(slider100)
                ScoreReadout(value = cur10, max = 10)
                Score10Grid(
                    selected = cur10,
                    onSelect = { next10 ->
                        val next100 = next10 * 10
                        slider100 = next100
                        onSave100(next100)
                    },
                )
            } else {
                ScoreReadout(value = slider100, max = 100)
                ExpressiveSlider(
                    value = slider100.toFloat(),
                    onValueChange = { v ->
                        val next = v.roundToInt().coerceIn(0, 100)
                        if (next != slider100) slider100 = next
                    },
                    valueRange = 0f..100f,
                    valueLabel = { "${it.roundToInt()}/100" },
                    onValueChangeFinished = {
                        haptic.confirm()
                        onSave100(slider100)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    listOf(-5, -1, +1, +5).forEach { delta ->
                        YomuSecondaryButton(
                            onClick = {
                                val next = (slider100 + delta).coerceIn(0, 100)
                                slider100 = next
                                haptic.tick()
                                onSave100(next)
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text(if (delta > 0) "+$delta" else "$delta") }
                    }
                }
            }
        }
    }
}

/**
 * Unified rating sheet; adapts to the user's primary rating method
 * (`STARS_5`, `SCORE_10`, `SCORE_100`, or direct jump to Tier List when `TIER` is active).
 * Zero redundant bottom action buttons — scores save immediately and tapping the active score clears it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RatingDialog(
    title: String,
    current: Int,
    onRate: (Int) -> Unit,
    onDismiss: () -> Unit,
    workKey: String? = null,
    bookId: Long? = null,
    catalogItemId: Long? = null,
) {
    val controller = LocalRatingController.current
    val scale = controller?.primaryScale ?: UiRatingScale.STARS_5
    if (scale == UiRatingScale.TIER && controller != null) {
        LaunchedEffect(workKey) {
            onDismiss()
            controller.openTierList(workKey)
        }
        return
    }

    val info = if (controller != null && workKey != null) {
        controller.observeWork(workKey, current)
    } else {
        WorkRatingInfo(score100 = current * 20)
    }
    val haptic = rememberHaptic()
    var slider100 by remember(info.score100) { mutableIntStateOf(info.score100.coerceIn(0, 100)) }

    fun commitScore100(score100: Int) {
        val clamped = score100.coerceIn(0, 100)
        slider100 = clamped
        if (controller != null && workKey != null) {
            controller.setScore100(workKey, bookId, catalogItemId, clamped)
        }
        onRate(score100ToStars5(clamped))
    }

    YomuSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.l)
                .padding(bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SheetTitle(title)
            when (scale) {
                UiRatingScale.STARS_5, UiRatingScale.TIER -> {
                    val currentStars = score100ToStars5(slider100).takeIf { slider100 > 0 } ?: current
                    RatingStars(
                        current = currentStars,
                        onRate = { stars -> commitScore100(stars * 20) },
                    )
                }
                UiRatingScale.SCORE_10 -> {
                    val cur10 = score100ToScore10(slider100)
                    ScoreReadout(value = cur10, max = 10)
                    Score10Grid(
                        selected = cur10,
                        onSelect = { next10 -> commitScore100(next10 * 10) },
                    )
                }
                UiRatingScale.SCORE_100 -> {
                    ScoreReadout(value = slider100, max = 100)
                    ExpressiveSlider(
                        value = slider100.toFloat(),
                        onValueChange = { v ->
                            val next = v.roundToInt().coerceIn(0, 100)
                            if (next != slider100) slider100 = next
                        },
                        valueRange = 0f..100f,
                        valueLabel = { "${it.roundToInt()}/100" },
                        onValueChangeFinished = {
                            haptic.confirm()
                            commitScore100(slider100)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        listOf(-5, -1, +1, +5).forEach { delta ->
                            YomuSecondaryButton(
                                onClick = {
                                    val next = (slider100 + delta).coerceIn(0, 100)
                                    haptic.tick()
                                    commitScore100(next)
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text(if (delta > 0) "+$delta" else "$delta") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RatingStars(current: Int, onRate: (Int) -> Unit, modifier: Modifier = Modifier) {
    var preview by remember(current) { mutableIntStateOf(current) }
    var scrubbing by remember { mutableStateOf(false) }
    val haptic = rememberHaptic()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val latestOnRate by rememberUpdatedState(onRate)
    val shownRating = if (scrubbing) preview else current

    Row(
        modifier.width(240.dp)
            .pointerInput(rtl) {
                fun starAt(x: Float): Int {
                    val normalized = (if (rtl) size.width - x else x) / size.width.toFloat().coerceAtLeast(1f)
                    return (normalized * 5f).toInt().coerceIn(0, 4) + 1
                }
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        scrubbing = true
                        val star = starAt(offset.x)
                        if (star != preview) {
                            preview = star
                            haptic.tick()
                        }
                    },
                    onDragCancel = {
                        preview = current
                        scrubbing = false
                    },
                    onDragEnd = {
                        val chosen = preview
                        scrubbing = false
                        if (chosen > 0) {
                            haptic.perform()
                            latestOnRate(chosen)
                        }
                    },
                ) { change, _ ->
                    change.consume()
                    val star = starAt(change.position.x)
                    if (star != preview) {
                        preview = star
                        haptic.tick()
                    }
                }
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val reduce = LocalReduceMotion.current
        for (star in 1..5) {
            val active = star <= shownRating
            val wave = remember { Animatable(1f) }
            val previousRating = remember { intArrayOf(shownRating) }
            LaunchedEffect(shownRating) {
                val rising = shownRating > previousRating[0] && active
                previousRating[0] = shownRating
                if (reduce || !rising || scrubbing) {
                    wave.snapTo(1f)
                    return@LaunchedEffect
                }
                delay((star - 1) * 65L)
                wave.snapTo(0.72f)
                wave.animateTo(1.24f, tween(180, easing = YomuMotion.IconEase))
                wave.animateTo(1f, tween(300, easing = YomuMotion.IconEase))
            }
            val scrubScale by animateFloatAsState(
                if (scrubbing && star == preview) 1.22f else 1f,
                motionSpec(),
                label = "rating-star-$star",
            )
            val starInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(Dimens.touch)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = starInteraction,
                        indication = glassIndication(),
                        role = Role.RadioButton,
                        onClick = {
                            haptic.tick()
                            onRate(if (current == star) 0 else star)
                        },
                    )
                    .graphicsLayer {
                        val s = scrubScale * wave.value
                        scaleX = s
                        scaleY = s
                    }
                    .semantics { selected = current == star },
                contentAlignment = Alignment.Center,
            ) {
                ResultIcon(
                    active, YomuStar, YomuStarOutline,
                    if (current == star) stringResource(CoreR.string.library_rating_clear)
                    else stringResource(CoreR.string.library_rate_n, star),
                    Modifier.size(26.dp),
                    onTint = MaterialTheme.colorScheme.primary,
                    offTint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
