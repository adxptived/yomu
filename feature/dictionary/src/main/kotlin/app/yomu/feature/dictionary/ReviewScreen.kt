package app.yomu.feature.dictionary

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.R as UiR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.SkeletonBox
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.aboveNavBar
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.model.ReviewMode
import app.yomu.feature.translator.Speaker
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun ReviewScreen(viewModel: ReviewViewModel, onBack: () -> Unit) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val speaker: Speaker = koinInject()
    val haptic = rememberHaptic()
    val topBarBackdrop = rememberHazeState()
    Scaffold(
        topBar = {
            GlassTopBarBackground(topBarBackdrop) { TopAppBar(
                colors = glassTopBarColors(),
                navigationIcon = { GlassIconButton(onClick = onBack) { Icon(ActionIcons.Back, stringResource(UiR.string.back)) } },
                title = {
                    Column {
                        TopBarTitle(stringResource(R.string.review_title))
                        if (!s.loading && s.queue.isNotEmpty()) {
                            Text(
                                stringResource(R.string.review_progress, (s.index + 1).coerceAtMost(s.queue.size), s.queue.size),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                            )
                        }
                    }
                },
            ) }
        },
    ) { padding ->
        Column(Modifier.padding(padding.aboveNavBar()).fillMaxSize().hazeSource(topBarBackdrop)) {
            Column(Modifier.padding(horizontal = Dimens.l)) {
                Text(stringResource(R.string.review_daily, s.reviewedToday, s.goal), style = MaterialTheme.typography.labelMedium)
                LinearProgressIndicator(progress = { (s.reviewedToday.toFloat() / s.goal.coerceAtLeast(1)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.xs))
            }
            when {
                s.loading -> Box(Modifier.fillMaxSize().padding(Dimens.xl), contentAlignment = Alignment.Center) { SkeletonBox(Modifier.fillMaxWidth().height(280.dp)) }
                s.queue.isEmpty() -> EmptyState(
                    title = stringResource(R.string.review_nothing_due),
                    message = stringResource(R.string.review_nothing_due_text),
                    icon = Icons.Outlined.EmojiEvents,
                    actionLabel = stringResource(R.string.review_practice),
                    onAction = { viewModel.load(practice = true) },
                )
                s.finished -> EmptyState(
                    title = stringResource(R.string.review_done),
                    message = stringResource(R.string.review_done_text, s.known, s.unknown),
                    icon = Icons.Outlined.EmojiEvents,
                    actionLabel = stringResource(UiR.string.done),
                    onAction = onBack,
                )
                else -> {
                    val card = s.current!!
                    SwipeCard(
                        key = s.index,
                        flipped = s.flipped,
                        onFlip = viewModel::flip,
                        onSwiped = { knew -> haptic.perform(); viewModel.answer(knew) },
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(Dimens.l),
                    ) { faceFlipped ->
                        CardFace(card, faceFlipped, onSpeak = { speaker.speak(card.word.term, card.word.lang) })
                    }
                    Text(
                        stringResource(if (s.flipped) R.string.review_hint_answer else R.string.review_hint_flip),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                    )
                    Row(Modifier.fillMaxWidth().padding(Dimens.l), horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                        YomuSecondaryButton(onClick = { haptic.perform(); viewModel.answer(false) }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                            Icon(ActionIcons.Close, null)
                            Text(stringResource(R.string.review_dont_know), Modifier.padding(start = 6.dp))
                        }
                        GlassButton(
                            onClick = { haptic.perform(); viewModel.answer(true) },
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            accent = true,
                        ) {
                            Icon(ActionIcons.Check, null)
                            Text(stringResource(R.string.review_know), Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeCard(
    key: Int,
    flipped: Boolean,
    onFlip: () -> Unit,
    onSwiped: (Boolean) -> Unit,
    modifier: Modifier,
    content: @Composable (faceFlipped: Boolean) -> Unit,
) {
    val offset = remember(key) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val threshold = with(LocalDensity.current) { 120.dp.toPx() }
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(320, easing = GlassEase),
        label = "flip",
    )
    val density = LocalDensity.current.density
    val faceFlipped = if (reduceMotion) flipped else rotation > 90f
    val swipeRatio = (abs(offset.value) / threshold).coerceIn(0f, 1f)
    val verdictTint = when {
        offset.value > 8f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.20f * swipeRatio)
        offset.value < -8f -> MaterialTheme.colorScheme.error.copy(alpha = 0.20f * swipeRatio)
        else -> Color.Transparent
    }
    Box(
        modifier
            .offset { IntOffset(offset.value.roundToInt(), 0) }
            .graphicsLayer {
                rotationZ = if (reduceMotion) 0f else offset.value / 40f
                rotationY = if (reduceMotion) 0f else rotation
                cameraDistance = 12f * density
            }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { d -> scope.launch { offset.snapTo(offset.value + d) } },
                onDragStopped = {
                    if (abs(offset.value) > threshold) {
                        val knew = offset.value > 0
                        if (reduceMotion) {
                            offset.snapTo(if (knew) threshold * 4 else -threshold * 4)
                        } else {
                            offset.animateTo(if (knew) threshold * 4 else -threshold * 4, tween(180, easing = GlassEase))
                        }
                        onSwiped(knew)
                    } else {
                        if (reduceMotion) offset.snapTo(0f) else offset.animateTo(0f, tween(180, easing = GlassEase))
                    }
                },
            )
            .clickable(onClick = onFlip),
        contentAlignment = Alignment.Center,
    ) {
        YomuCard(
            Modifier.fillMaxSize().graphicsLayer { rotationY = if (!reduceMotion && rotation > 90f) 180f else 0f },
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Box(Modifier.fillMaxSize().background(verdictTint).padding(Dimens.xl), contentAlignment = Alignment.Center) {
                content(faceFlipped)
            }
        }
    }
    LaunchedEffect(key) { offset.snapTo(0f) }
}

@Composable
private fun CardFace(card: ReviewCard, flipped: Boolean, onSpeak: () -> Unit) {
    val w = card.word
    val meaning = w.translation ?: w.definition ?: ""
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()),
    ) {
        Text(stringResource(card.mode.label()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Dimens.l))
        when (card.mode) {
            ReviewMode.WORD_TO_TRANSLATION -> {
                Text(w.term, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                if (flipped) Answer(meaning)
            }
            ReviewMode.TRANSLATION_TO_WORD -> {
                Text(meaning, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                if (flipped) Answer(w.term)
            }
            ReviewMode.CLOZE -> {
                val ctx = w.context.orEmpty()
                val blanked = ctx.replace(Regex(Regex.escape(w.term), RegexOption.IGNORE_CASE), "_____")
                Text(if (flipped) ctx else blanked, style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic), textAlign = TextAlign.Center)
                if (flipped) Answer(w.term + if (meaning.isNotBlank()) " — $meaning" else "") else if (meaning.isNotBlank()) Text(meaning, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Dimens.m))
            }
        }
        GlassIconButton(onClick = onSpeak, modifier = Modifier.padding(top = Dimens.m)) { Icon(Icons.AutoMirrored.Filled.VolumeUp, stringResource(R.string.dict_speak)) }
        w.bookTitle?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline) }
    }
}

@Composable
private fun Answer(text: String) {
    val desc = stringResource(R.string.review_answer)
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = Dimens.l).semantics { contentDescription = "$desc: $text" },
    )
}

fun ReviewMode.label(): Int = when (this) {
    ReviewMode.WORD_TO_TRANSLATION -> R.string.review_mode_word
    ReviewMode.TRANSLATION_TO_WORD -> R.string.review_mode_translation
    ReviewMode.CLOZE -> R.string.review_mode_cloze
}
