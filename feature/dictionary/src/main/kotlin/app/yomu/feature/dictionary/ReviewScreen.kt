package app.yomu.feature.dictionary

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.R as UiR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.SkeletonBox
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.model.ReviewMode
import app.yomu.domain.srs.ReviewGrade
import app.yomu.domain.srs.Sm2
import app.yomu.feature.translator.Speaker
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private data class CardPalette(
    val accent: Color,
    val container: Color,
    val onContainer: Color,
)

@Composable
private fun cardPalette(mode: ReviewMode): CardPalette {
    val c = MaterialTheme.colorScheme
    return when (mode) {
        ReviewMode.WORD_TO_TRANSLATION -> CardPalette(c.primary, c.primaryContainer, c.onPrimaryContainer)
        ReviewMode.TRANSLATION_TO_WORD -> CardPalette(c.tertiary, c.tertiaryContainer, c.onTertiaryContainer)
        ReviewMode.CLOZE -> CardPalette(c.secondary, c.secondaryContainer, c.onSecondaryContainer)
    }
}

@Composable
fun ReviewScreen(viewModel: ReviewViewModel, onBack: () -> Unit) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val speaker: Speaker = koinInject()
    val haptic = rememberHaptic()
    val topBarBackdrop = rememberHazeState()
    val reduceMotion = LocalReduceMotion.current

    Scaffold(
        topBar = {
            GlassTopBarBackground(topBarBackdrop) {
                TopAppBar(
                    colors = glassTopBarColors(),
                    navigationIcon = {
                        GlassIconButton(onClick = onBack) {
                            Icon(ActionIcons.Back, stringResource(UiR.string.back))
                        }
                    },
                    actions = {
                        if (s.canUndo) {
                            GlassIconButton(onClick = { haptic.perform(); viewModel.undo() }) {
                                Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.review_undo))
                            }
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        ) {
                            TopBarTitle(stringResource(R.string.review_title))
                            if (!s.loading && s.queue.isNotEmpty() && !s.finished) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                ) {
                                    Text(
                                        stringResource(R.string.review_progress, (s.index + 1).coerceAtMost(s.queue.size), s.queue.size),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = Dimens.s, vertical = 3.dp),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .navigationBarsPadding()
                .fillMaxSize()
                .hazeSource(topBarBackdrop),
        ) {
            // Compact daily goal progress strip
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.l, vertical = Dimens.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                YomuProgressBar(
                    progress = (s.reviewedToday.toFloat() / s.goal.coerceAtLeast(1)).coerceIn(0f, 1f),
                    modifier = Modifier.weight(1f).height(5.dp),
                )
                Text(
                    stringResource(R.string.review_daily, s.reviewedToday, s.goal),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            when {
                s.loading -> Box(
                    Modifier.fillMaxSize().padding(Dimens.xl),
                    contentAlignment = Alignment.Center,
                ) {
                    SkeletonBox(Modifier.fillMaxWidth().height(320.dp))
                }
                s.queue.isEmpty() -> ReviewCompleteView(
                    icon = Icons.Outlined.Verified,
                    title = stringResource(R.string.review_caught_up_title),
                    subtitle = stringResource(R.string.review_nothing_due_text),
                    known = null,
                    unknown = null,
                    reviewedToday = s.reviewedToday,
                    goal = s.goal,
                    primaryLabel = stringResource(R.string.review_practice),
                    onPrimary = { viewModel.load(practice = true) },
                    secondaryLabel = stringResource(UiR.string.done),
                    onSecondary = onBack,
                )
                s.finished -> ReviewCompleteView(
                    icon = Icons.Outlined.EmojiEvents,
                    title = stringResource(R.string.review_done),
                    subtitle = stringResource(R.string.review_done_subtitle),
                    known = s.known,
                    unknown = s.unknown,
                    reviewedToday = s.reviewedToday,
                    goal = s.goal,
                    primaryLabel = stringResource(UiR.string.done),
                    onPrimary = onBack,
                    secondaryLabel = stringResource(R.string.review_practice_more),
                    onSecondary = { viewModel.load(practice = true) },
                )
                else -> {
                    val card = s.current!!
                    val palette = cardPalette(card.mode)
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.l, vertical = Dimens.m),
                        contentAlignment = Alignment.Center,
                    ) {
                        SwipeCard(
                            key = s.index,
                            palette = palette,
                            flipped = s.flipped,
                            onFlip = viewModel::flip,
                            onSwiped = { knew -> haptic.perform(); viewModel.answer(knew) },
                            modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
                        ) { faceFlipped ->
                            CardFace(
                                card = card,
                                palette = palette,
                                flipped = faceFlipped,
                                onSpeak = { speaker.speak(card.word.term, card.word.lang) },
                            )
                        }
                    }

                    // Bottom action bar: "Show answer" before flip, 4 SM-2 grade buttons after flip
                    AnimatedContent(
                        targetState = s.flipped,
                        transitionSpec = {
                            if (reduceMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                fadeIn(tween(180, easing = GlassEase)) togetherWith fadeOut(tween(120, easing = GlassEase))
                            }
                        },
                        label = "review-actions",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.l, vertical = Dimens.m),
                    ) { isFlipped ->
                        if (!isFlipped) {
                            GlassButton(
                                onClick = { haptic.perform(); viewModel.flip() },
                                accent = true,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            ) {
                                Text(stringResource(R.string.review_show_answer), style = MaterialTheme.typography.titleSmall)
                            }
                        } else {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                            ) {
                                val grades = listOf(
                                    GradeButtonSpec(ReviewGrade.AGAIN, R.string.review_grade_again, GradeTone.AGAIN),
                                    GradeButtonSpec(ReviewGrade.HARD, R.string.review_grade_hard, GradeTone.HARD),
                                    GradeButtonSpec(ReviewGrade.GOOD, R.string.review_grade_good, GradeTone.GOOD),
                                    GradeButtonSpec(ReviewGrade.EASY, R.string.review_grade_easy, GradeTone.EASY),
                                )
                                grades.forEach { spec ->
                                    val days = Sm2.previewIntervalDays(card.word.srs, spec.grade)
                                    val intervalText = if (days <= 0) {
                                        stringResource(R.string.review_interval_soon)
                                    } else {
                                        stringResource(R.string.review_interval_days, days)
                                    }
                                    GradePill(
                                        label = stringResource(spec.labelRes),
                                        interval = intervalText,
                                        tone = spec.tone,
                                        onClick = { haptic.perform(); viewModel.answerGrade(spec.grade) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Celebratory end-of-session / all-caught-up screen with stats breakdown and daily goal progress. */
@Composable
private fun ReviewCompleteView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    known: Int?,
    unknown: Int?,
    reviewedToday: Int,
    goal: Int,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Dimens.l),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerLow,
            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to colors.primaryContainer.copy(alpha = 0.35f),
                            0.45f to colors.tertiaryContainer.copy(alpha = 0.14f),
                            1f to Color.Transparent,
                        ),
                    )
                    .padding(Dimens.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Box(
                    Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(colors.primaryContainer, colors.tertiaryContainer),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, tint = colors.onPrimaryContainer, modifier = Modifier.size(40.dp))
                }
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (known != null && unknown != null) {
                    val total = (known + unknown).coerceAtLeast(1)
                    val accuracy = ((known * 100f) / total).roundToInt()
                    Row(
                        Modifier.fillMaxWidth().padding(top = Dimens.xs),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        StatTile(
                            value = known.toString(),
                            label = stringResource(R.string.review_stat_known),
                            container = colors.primaryContainer.copy(alpha = 0.6f),
                            content = colors.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            value = unknown.toString(),
                            label = stringResource(R.string.review_stat_practice),
                            container = colors.errorContainer.copy(alpha = 0.45f),
                            content = colors.error,
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            value = "$accuracy%",
                            label = stringResource(R.string.review_stat_accuracy),
                            container = colors.tertiaryContainer.copy(alpha = 0.6f),
                            content = colors.onTertiaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                        Text(
                            stringResource(R.string.review_daily, reviewedToday, goal),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                        YomuProgressBar(
                            progress = (reviewedToday.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f),
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(Dimens.xs))
                GlassButton(
                    onClick = onPrimary,
                    accent = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                ) {
                    Text(primaryLabel, style = MaterialTheme.typography.titleSmall)
                }
                YomuSecondaryButton(
                    onClick = onSecondary,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(secondaryLabel)
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    value: String,
    label: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = container,
        modifier = modifier,
    ) {
        Column(
            Modifier.padding(vertical = Dimens.m, horizontal = Dimens.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = content)
            Text(label, style = MaterialTheme.typography.labelSmall, color = content.copy(alpha = 0.85f), maxLines = 1)
        }
    }
}

private enum class GradeTone { AGAIN, HARD, GOOD, EASY }
private data class GradeButtonSpec(val grade: ReviewGrade, val labelRes: Int, val tone: GradeTone)

@Composable
private fun GradePill(
    label: String,
    interval: String,
    tone: GradeTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val container = when (tone) {
        GradeTone.AGAIN -> colors.errorContainer.copy(alpha = 0.55f)
        GradeTone.HARD -> colors.tertiaryContainer.copy(alpha = 0.50f)
        GradeTone.GOOD -> colors.primaryContainer
        GradeTone.EASY -> colors.secondaryContainer.copy(alpha = 0.65f)
    }
    val content = when (tone) {
        GradeTone.AGAIN -> colors.error
        GradeTone.HARD -> colors.onTertiaryContainer
        GradeTone.GOOD -> colors.onPrimaryContainer
        GradeTone.EASY -> colors.onSecondaryContainer
    }
    val border = when (tone) {
        GradeTone.GOOD -> null
        GradeTone.AGAIN -> BorderStroke(1.dp, colors.error.copy(alpha = 0.28f))
        GradeTone.HARD -> BorderStroke(1.dp, colors.tertiary.copy(alpha = 0.28f))
        GradeTone.EASY -> BorderStroke(1.dp, colors.secondary.copy(alpha = 0.28f))
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = container,
        contentColor = content,
        border = border,
        modifier = modifier.heightIn(min = 54.dp),
    ) {
        Column(
            Modifier.padding(horizontal = Dimens.xs, vertical = Dimens.s),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(interval, style = MaterialTheme.typography.labelSmall, color = content.copy(alpha = 0.80f), maxLines = 1)
        }
    }
}

@Composable
private fun SwipeCard(
    key: Int,
    palette: CardPalette,
    flipped: Boolean,
    onFlip: () -> Unit,
    onSwiped: (Boolean) -> Unit,
    modifier: Modifier,
    content: @Composable (faceFlipped: Boolean) -> Unit,
) {
    val offset = remember(key) { Animatable(0f) }
    var dismissing by remember(key) { mutableStateOf(false) }
    val latestOnSwiped by rememberUpdatedState(onSwiped)
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val threshold = with(density) { 96.dp.toPx() }
    val flingVelocity = with(density) { 600.dp.toPx() }
    val exitDistance = with(density) { 520.dp.toPx() }
    val swipeRatio = (abs(offset.value) / threshold).coerceIn(0f, 1f)
    val colors = MaterialTheme.colorScheme
    val verdictTint = when {
        offset.value > 8f -> colors.primary.copy(alpha = 0.20f * swipeRatio)
        offset.value < -8f -> colors.error.copy(alpha = 0.20f * swipeRatio)
        else -> Color.Transparent
    }
    val shape = RoundedCornerShape(26.dp)
    // Keep draggable on a stationary outer Box so moving the card does not shift pointer coordinates.
    // Run settle/dismiss animations in `scope` (not draggable's ephemeral scope) so they are never cancelled mid-flight.
    Box(
        modifier = modifier.draggable(
            orientation = Orientation.Horizontal,
            state = rememberDraggableState { delta ->
                if (!dismissing) scope.launch { offset.snapTo(offset.value + delta) }
            },
            onDragStopped = { velocity ->
                if (dismissing) return@draggable
                val dx = offset.value
                val shouldDismiss = abs(dx) > threshold || (abs(velocity) > flingVelocity && abs(dx) > threshold * 0.25f)
                if (shouldDismiss) {
                    dismissing = true
                    val knew = if (abs(dx) > 12f) dx > 0f else velocity > 0f
                    val target = if (knew) exitDistance else -exitDistance
                    scope.launch {
                        if (reduceMotion) {
                            offset.snapTo(target)
                        } else {
                            offset.animateTo(target, tween(180, easing = GlassEase))
                        }
                        latestOnSwiped(knew)
                    }
                } else {
                    scope.launch {
                        if (reduceMotion) offset.snapTo(0f) else offset.animateTo(0f, tween(180, easing = GlassEase))
                    }
                }
            },
        ),
    ) {
        Surface(
            shape = shape,
            color = colors.surfaceContainerLow,
            border = BorderStroke(1.2.dp, palette.accent.copy(alpha = 0.34f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 280.dp)
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .graphicsLayer {
                    rotationZ = if (reduceMotion) 0f else offset.value / 42f
                }
                .clip(shape)
                .clickable(enabled = !dismissing, onClick = onFlip),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to palette.container.copy(alpha = 0.34f),
                            0.42f to palette.container.copy(alpha = 0.08f),
                            1f to Color.Transparent,
                        ),
                    )
                    .background(verdictTint),
            ) {
                Box(Modifier.fillMaxWidth().padding(Dimens.l)) {
                    key(key) { content(flipped) }
                }
                // Live swipe feedback badge while dragging left/right
                if (swipeRatio > 0.12f) {
                    val isRight = offset.value > 0f
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isRight) colors.primaryContainer else colors.errorContainer,
                        modifier = Modifier
                            .align(if (isRight) Alignment.TopStart else Alignment.TopEnd)
                            .padding(Dimens.m)
                            .alpha(swipeRatio),
                    ) {
                        Row(
                            Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                if (isRight) Icons.Default.Check else Icons.Default.Refresh,
                                null,
                                tint = if (isRight) colors.onPrimaryContainer else colors.error,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                stringResource(if (isRight) R.string.review_grade_good else R.string.review_grade_again),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isRight) colors.onPrimaryContainer else colors.error,
                            )
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(key) { offset.snapTo(0f) }
}

@Composable
private fun CardFace(card: ReviewCard, palette: CardPalette, flipped: Boolean, onSpeak: () -> Unit) {
    val w = card.word
    val meaning = w.translation ?: w.definition ?: ""
    val answerDesc = stringResource(R.string.review_answer)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        // Card header: colored mode pill + pronounce button
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = palette.container.copy(alpha = 0.82f),
            ) {
                Text(
                    stringResource(card.mode.label()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.onContainer,
                    modifier = Modifier.padding(horizontal = Dimens.m, vertical = 5.dp),
                )
            }
            GlassIconButton(onClick = onSpeak) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, stringResource(R.string.dict_speak))
            }
        }

        // Optional Anki-style image on front for Meaning -> word
        if (card.mode == ReviewMode.TRANSLATION_TO_WORD) {
            w.imagePath?.let { path ->
                WordImagePreview(path = path, contentDescription = w.term, maxHeight = 220.dp)
            }
        }

        // Front prompt
        when (card.mode) {
            ReviewMode.WORD_TO_TRANSLATION -> {
                Text(
                    w.term,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = Dimens.xs),
                )
            }
            ReviewMode.TRANSLATION_TO_WORD -> {
                MeaningList(meaning, accent = palette.accent, prominent = true)
            }
            ReviewMode.CLOZE -> {
                val ctx = w.context.orEmpty()
                val regex = remember(w.term) { Regex(Regex.escape(w.term), RegexOption.IGNORE_CASE) }
                val annotated = remember(ctx, flipped, palette.accent) {
                    buildAnnotatedString {
                        var last = 0
                        for (m in regex.findAll(ctx)) {
                            append(ctx.substring(last, m.range.first))
                            withStyle(
                                SpanStyle(
                                    color = palette.accent,
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = FontStyle.Normal,
                                ),
                            ) {
                                append(if (flipped) m.value else "_____")
                            }
                            last = m.range.last + 1
                        }
                        if (last < ctx.length) append(ctx.substring(last))
                    }
                }
                Text(
                    annotated,
                    style = MaterialTheme.typography.titleLarge.copy(lineHeight = MaterialTheme.typography.titleLarge.lineHeight * 1.12f),
                    modifier = Modifier.padding(top = Dimens.xs),
                )
                if (!flipped && meaning.isNotBlank()) {
                    Text(
                        meaning.substringBefore(";").trim(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Revealed answer section
        ExpandVisibility(flipped) {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                HorizontalDivider(color = palette.accent.copy(alpha = 0.25f))
                if (card.mode != ReviewMode.TRANSLATION_TO_WORD) {
                    w.imagePath?.let { path ->
                        WordImagePreview(path = path, contentDescription = w.term, maxHeight = 220.dp)
                    }
                }
                when (card.mode) {
                    ReviewMode.WORD_TO_TRANSLATION -> {
                        Column(
                            Modifier.semantics { contentDescription = "$answerDesc: $meaning" },
                            verticalArrangement = Arrangement.spacedBy(Dimens.s),
                        ) {
                            MeaningList(meaning, accent = palette.accent, prominent = false)
                            w.context?.takeIf { it.isNotBlank() }?.let { ctx ->
                                Text(
                                    ctx,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    ReviewMode.TRANSLATION_TO_WORD -> {
                        Text(
                            w.term,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.accent,
                            modifier = Modifier.semantics { contentDescription = "$answerDesc: ${w.term}" },
                        )
                    }
                    ReviewMode.CLOZE -> {
                        Column(
                            Modifier.semantics { contentDescription = "$answerDesc: ${w.term}" },
                            verticalArrangement = Arrangement.spacedBy(Dimens.s),
                        ) {
                            Text(
                                w.term,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                            )
                            if (meaning.isNotBlank()) {
                                MeaningList(meaning, accent = palette.accent, prominent = false)
                            }
                        }
                    }
                }
            }
        }

        // Subtle book source footer
        w.bookTitle?.takeIf { it.isNotBlank() }?.let { title ->
            Text(
                title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Start,
            )
        }
    }
}

/** Splits semicolon-separated dictionary definitions into a scannable left-aligned list. */
@Composable
private fun MeaningList(text: String, accent: Color, prominent: Boolean) {
    val parts = remember(text) {
        text.split(';').map { it.trim() }.filter { it.isNotEmpty() }.take(4)
    }
    if (parts.size <= 1) {
        Text(
            text.trim(),
            style = if (prominent) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            parts.forEachIndexed { idx, part ->
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(
                        "${idx + 1}.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    )
                    Text(
                        part,
                        style = if (prominent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

fun ReviewMode.label(): Int = when (this) {
    ReviewMode.WORD_TO_TRANSLATION -> R.string.review_mode_word
    ReviewMode.TRANSLATION_TO_WORD -> R.string.review_mode_translation
    ReviewMode.CLOZE -> R.string.review_mode_cloze
}
