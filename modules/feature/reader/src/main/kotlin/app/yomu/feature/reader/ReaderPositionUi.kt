package app.yomu.feature.reader

import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import app.yomu.core.ui.components.animateMotionFloat
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import app.yomu.core.ui.components.ExpandVisibility
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.interaction.MutableInteractionSource
import app.yomu.core.ui.components.glassBarControl
import app.yomu.core.ui.components.glassIndication
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.TimeFormat
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.AnimatedCountLabel
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.UndoRedoArrowIcon
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuOptions
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.actionIconPress
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.pressPulse
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import java.io.File
import app.yomu.core.ui.R as CoreR

/** "Page 34 of ≈412": the page count of reflowable books is estimated, which the "≈" says honestly. */
@Composable
internal fun pageOfText(page: Int, pages: Int, approximate: Boolean): String =
    stringResource(R.string.reader_page_short, page.coerceAtLeast(1), if (approximate) "≈$pages" else "$pages")

/** The current page; a tap opens "Go to page". */
@Composable
internal fun PageChip(
    page: Int,
    pages: Int,
    approximate: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    spread: IntRange? = null,
    layoutPreview: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val label = if (spread != null) {
        stringResource(R.string.reader_spread_short, spread.first + 1, spread.last + 1, pages)
    } else {
        pageOfText(page, pages, approximate)
    }
    ReaderPositionButton(onClick, modifier) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (layoutPreview) {
                val ready = animateMotionFloat(if (approximate) 0f else 1f, "layout-ready")
                val position = animateMotionFloat((page - 1f) / (pages - 1).coerceAtLeast(1), "layout-position")
                Canvas(Modifier.size(16.dp)) {
                    val u = size.width / 16
                    val w = (9f + ready.value * 2f) * u
                    drawRect(colors.onSurface, Offset(center.x - w / 2, u), Size(w, 14f * u), style = Stroke(u))
                    val y = (4f + 8f * position.value) * u
                    drawLine(colors.primary, Offset(center.x - 3 * u, y), Offset(center.x + 3 * u, y), 2 * u)
                }
            } else Icon(Icons.Outlined.AutoStories, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            if (spread != null) {
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            } else {
                AnimatedCountLabel(count = page.coerceAtLeast(1), formatted = label, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun ReaderPositionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier.glassBarControl(interaction, GlassFinishRole.Tool)
            .clickable(interaction, glassIndication(), role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.actionIconPress(interaction), contentAlignment = Alignment.Center) { content() }
    }
}

/** Destination shown beside the active page slider while the thumb is dragged. */
@Composable
internal fun SeekPreviewCard(preview: SeekPreview, value: Float, modifier: Modifier = Modifier, thumbnail: File? = null) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.widthIn(min = 116.dp, max = 220.dp).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(
            Modifier.glassFinish(GlassFinishRole.Dock, MaterialTheme.shapes.extraLarge, GlassBackdrop.AlreadyBlurred).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (thumbnail != null) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(width = 84.dp, height = 104.dp).clip(MaterialTheme.shapes.small),
                )
                Spacer(Modifier.height(8.dp))
            }
            Text(
                stringResource(
                    R.string.reader_of_pages, preview.spread ?: preview.page.toString(),
                    if (preview.approximate) "≈${preview.pages}" else preview.pages.toString(),
                ),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            preview.chapterTitle?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.reader_progress_percent, (value * 100).toInt().coerceIn(0, 100)),
                style = MaterialTheme.typography.labelMedium,
                color = LocalContentColor.current.copy(alpha = 0.75f),
            )
            preview.minutesLeft?.let { m ->
                Text(
                    stringResource(
                        R.string.reader_left_book,
                        if (m >= 60) stringResource(R.string.reader_hours_minutes, m / 60, m % 60) else stringResource(R.string.reader_minutes, m),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalContentColor.current.copy(alpha = 0.75f),
                )
            }
        }
    }
}

/** "Back to page 12": undoes an accidental jump of the slider, contents or search. */
@Composable
internal fun JumpBackChip(page: Int, onBack: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var backTrigger by remember { mutableIntStateOf(0) }
        GlassButton(onClick = { backTrigger += 1; onBack() }, modifier = Modifier.weight(1f, fill = false)) {
            UndoRedoArrowIcon(redo = false, trigger = backTrigger, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (page > 0) stringResource(R.string.reader_jump_back, page) else stringResource(R.string.reader_jump_back_generic))
        }
        GlassIconButton(onClick = onDismiss) { Icon(ActionIcons.Close, stringResource(R.string.reader_jump_dismiss)) }
    }
}

internal enum class JumpMode { PAGE, PERCENT }

/** Page number or percent; for reflowable books the page is an estimate, the dialog says so. */
@Composable
internal fun GoToPageDialog(
    page: Int,
    pages: Int,
    approximate: Boolean,
    percent: Int,
    onPage: (Int) -> Unit,
    onPercent: (Float) -> Unit,
    onDismiss: () -> Unit,
    initialMode: JumpMode = JumpMode.PAGE,
    reverseThumbnails: Boolean = false,
    thumbnail: (@Composable (Int) -> Unit)? = null,
    onHistory: (() -> Unit)? = null,
) {
    var byPercent by rememberSaveable { mutableStateOf(initialMode == JumpMode.PERCENT) }
    var text by rememberSaveable(byPercent) { mutableStateOf("") }
    val max = if (byPercent) 100 else pages.coerceAtLeast(1)
    val min = if (byPercent) 0 else 1
    val value = text.trim().toIntOrNull()
    val valid = value != null && value in min..max
    val focus = remember { FocusRequester() }
    LaunchedEffect(byPercent) { runCatching { focus.requestFocus() } }
    fun submit() {
        val v = value ?: return
        if (!valid) return
        if (byPercent) onPercent(v / 100f) else onPage(v)
    }
    YomuDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (byPercent) R.string.reader_go_to_percent else R.string.reader_go_to_page),
                    modifier = Modifier.weight(1f),
                )
                if (onHistory != null) {
                    GlassIconButton(onClick = onHistory) {
                        Icon(Icons.Outlined.History, stringResource(R.string.reader_recent_jumps))
                    }
                }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                YomuOptions(
                    labels = listOf(stringResource(R.string.reader_go_to_mode_page), stringResource(R.string.reader_go_to_mode_percent)),
                    selectedIndex = if (byPercent) 1 else 0,
                    onSelect = { byPercent = it == 1 },
                )
                if (thumbnail != null) {
                    val strip = rememberLazyListState(initialFirstVisibleItemIndex = (page - 2).coerceAtLeast(0))
                    ExpandVisibility(!byPercent) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth().height(92.dp),
                            state = strip,
                            reverseLayout = reverseThumbnails,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(pages, key = { it }) { index ->
                                val current = index + 1 == page
                                val label = stringResource(R.string.reader_page_n, index + 1)
                                val shape = MaterialTheme.shapes.small
                                val thumbInteraction = remember(index) { MutableInteractionSource() }
                                val borderW by androidx.compose.animation.core.animateDpAsState(
                                    targetValue = if (current) 2.dp else 0.dp,
                                    animationSpec = motionSpec(androidx.compose.animation.core.tween(YomuMotion.SELECTION_MARK_MS, easing = YomuMotion.IconEase)),
                                    label = "thumb-border",
                                )
                                Box(
                                    Modifier.width(62.dp).height(92.dp).clip(shape)
                                        .pressPulse(thumbInteraction, scaleOnPress = true, pulseShape = shape)
                                        .selectable(
                                            selected = current,
                                            interactionSource = thumbInteraction,
                                            indication = null,
                                            role = Role.Button,
                                        ) { if (!byPercent) onPage(index + 1) }
                                        .semantics { contentDescription = label }
                                        .then(if (borderW > 0.dp) Modifier.border(borderW, MaterialTheme.colorScheme.primary, shape) else Modifier)
                                        .padding(3.dp),
                                ) {
                                    thumbnail(index)
                                    Text(
                                        (index + 1).toString(), style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.align(Alignment.BottomCenter)
                                            .background(MaterialTheme.colorScheme.surface, CircleShape).padding(horizontal = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                GlassTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter(Char::isDigit).take(10) },
                    placeholder = { Text((if (byPercent) percent else page).toString()) },
                    trailingIcon = if (text.isEmpty()) null else {
                        {
                            GlassIconButton(onClick = { text = ""; focus.requestFocus() }) {
                                Icon(ActionIcons.Close, stringResource(CoreR.string.clear))
                            }
                        }
                    },
                    isError = text.isNotEmpty() && !valid,
                    label = {
                        val hint = if (byPercent) stringResource(R.string.reader_go_to_percent_hint)
                        else stringResource(R.string.reader_go_to_page_hint, max)
                        Text(hint)
                    },
                    supportingText = {
                        val target = value?.takeIf { valid }
                        val destination = when {
                            target == null -> page
                            byPercent -> pageAtSeekFraction(target / 100f, pages) + 1
                            else -> target
                        }
                        val progress = when {
                            target == null -> percent
                            byPercent -> target
                            else -> (pageSeekFraction(target - 1, pages) * 100).toInt()
                        }
                        Column {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(pageOfText(destination, pages, approximate), Modifier.weight(1f))
                                Text(stringResource(R.string.reader_progress_percent, progress))
                            }
                            if (approximate) Text(stringResource(R.string.reader_go_to_approx_note))
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { submit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = {
            GlassButton(
                accent = true,
                onClick = ::submit,
                enabled = valid,
            ) { Text(stringResource(R.string.reader_go)) }
        },
        dismissButton = {
            YomuSecondaryButton(onClick = onDismiss) {
                Text(stringResource(CoreR.string.cancel))
            }
        },
    )
}

/**
 * Thin status line at the bottom of the page while the menu is hidden: chapter, page and progress, clock and battery.
 */
@Composable
internal fun ReaderFooter(
    position: ReaderPosition,
    color: Color,
    showClock: Boolean,
    showChapter: Boolean,
    horizontalPadding: Int,
    pill: Boolean,
    minutesLeft: Int? = null,
    backgroundColor: Color = Color.Transparent,
    modifier: Modifier = Modifier,
) {
    val timeLeft = minutesLeft?.takeIf { it > 0 }?.let { m ->
        if (m >= 60) stringResource(R.string.reader_time_left_hm, m / 60, m % 60) else stringResource(R.string.reader_time_left_m, m)
    }
    val pageInfo = buildString {
        if (position.bookPages > 0) {
            append(position.bookPage.coerceAtLeast(1)).append(" / ")
            if (position.approximate) append('≈')
            append(position.bookPages)
            append(" · ")
        }
        append((position.seekFraction * 100).toInt().coerceIn(0, 100)).append('%')
    }
    val clock = if (showClock) rememberClockText() else null
    val battery = if (showClock) rememberBatteryPercent() else null
    val style = MaterialTheme.typography.labelSmall
    if (pill) {
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = modifier.navigationBarsPadding().padding(bottom = 8.dp),
        ) {
            Text(
                listOfNotNull(clock, pageInfo, timeLeft).joinToString("  ·  "),
                style = style,
                modifier = Modifier.glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.AlreadyBlurred).padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        return
    }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .background(backgroundColor)
            .navigationBarsPadding()
            .padding(start = horizontalPadding.dp, end = horizontalPadding.dp, top = 4.dp, bottom = 6.dp),
    ) {
        val measurer = rememberTextMeasurer()
        val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.roundToPx() }
        fun width(text: String) = measurer.measure(text, style, maxLines = 1).size.width
        val fullClock = clock?.let { listOfNotNull(it, battery?.let { value -> "$value%" }).joinToString(" · ") }
        val fullProgress = listOfNotNull(pageInfo, timeLeft).joinToString(" · ")
        val available = constraints.maxWidth
        val clockLabel = when {
            clock == null || fullClock == null -> null
            width(fullClock) + gap + width(pageInfo) <= available -> fullClock
            width(clock) + gap + width(pageInfo) <= available -> clock
            else -> null
        }
        val remaining = available - (clockLabel?.let { width(it) + gap } ?: 0)
        val progress = if (width(fullProgress) <= remaining) fullProgress else pageInfo
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (clockLabel != null) {
                Text(clockLabel, style = style, color = color, maxLines = 1)
                Spacer(Modifier.width(12.dp))
            }
            val chapter = position.chapterTitle?.takeIf { showChapter && it.isNotBlank() }
            if (chapter != null && remaining - width(progress) >= gap * 5) {
                Text(chapter, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
            } else {
                Spacer(Modifier.weight(1f))
            }
            Text(progress, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Wall clock in the user's 12/24-hour format, refreshed on the minute. */
@Composable
private fun rememberClockText(): String {
    val context = LocalContext.current
    val settings: AppSettings = koinInject()
    val pref by settings.timeFormat.flow.collectAsStateWithLifecycle(TimeFormat.SYSTEM)
    val time by produceState(TimeFormat.format(context, pref, System.currentTimeMillis()), context, pref) {
        while (true) {
            value = TimeFormat.format(context, pref, System.currentTimeMillis())
            delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
        }
    }
    return time
}

/** Battery level from the sticky broadcast; null when unknown. */
@Composable
private fun rememberBatteryPercent(): Int? {
    val context = LocalContext.current
    var level by remember { mutableIntStateOf(-1) }
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, intent: Intent?) {
                val l = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val s = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                if (l >= 0 && s > 0) level = l * 100 / s
            }
        }
        val sticky = runCatching {
            ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        }.getOrNull()
        sticky?.let { receiver.onReceive(context, it) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return level.takeIf { it >= 0 }
}
