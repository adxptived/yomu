package app.yomu.feature.catalog

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.absoluteValue
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.BookmarkAnimatedIcon
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.HeartFillAnimatedIcon
import app.yomu.core.ui.components.LayersSpreadIcon
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.actionIconPress
import app.yomu.core.ui.components.glassAccentContentColor
import app.yomu.core.ui.components.glassAccentOverlay
import app.yomu.core.ui.components.glassFinishedPress
import app.yomu.core.ui.components.glassIndication
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.topBarRow
import app.yomu.core.ui.components.yomuAnimateContentSize
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.recommendations.RecommendationItem
import app.yomu.source.SourceContent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Fullscreen vertical TikTok-style Stream mode ("Поток") inside the Recommendations tab.
 *
 * - Uses [VerticalPager] with `beyondViewportPageCount = 1` for low cover memory.
 * - Disables blur/animations and shows explicit Prev/Next controls when [LocalReduceMotion] is true.
 * - Restores exact item position by `workIdentity` when returning from an opened title.
 * - Records an impression after 1 second of visibility; fast swipes are never treated as dislikes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecommendationsStreamScreen(
    queue: List<RecommendationItem>,
    offline: Boolean,
    hideCovers: Boolean,
    initialWorkIdentity: String?,
    onCurrentWorkChanged: (String?) -> Unit,
    onOpenItem: (RecommendationItem) -> Unit,
    onBookmark: (RecommendationItem) -> Unit,
    onToggleAnchor: (RecommendationItem, Int) -> Unit,
    onHide: (RecommendationItem) -> Unit,
    onShowEditions: (RecommendationItem) -> Unit,
    onShowWhy: (RecommendationItem) -> Unit,
    onShowMoreActions: (RecommendationItem) -> Unit,
    onExpandSearch: () -> Unit,
    onRecordImpression: (String) -> Unit,
    onClose: () -> Unit,
    overlayModals: @Composable () -> Unit = {},
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val reduceMotion = LocalReduceMotion.current
        val scope = rememberCoroutineScope()
        val totalPages = queue.size + 1 // +1 for end-of-queue card
        val initialIndex = remember(initialWorkIdentity) {
            if (initialWorkIdentity == null) 0
            else queue.indexOfFirst { it.workIdentity == initialWorkIdentity }.coerceAtLeast(0)
        }
        val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { totalPages })

        LaunchedEffect(pagerState.currentPage, queue) {
            val current = queue.getOrNull(pagerState.currentPage)
            onCurrentWorkChanged(current?.workIdentity)
            if (current != null) {
                delay(1_000L)
                onRecordImpression(current.workIdentity)
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Box(Modifier.fillMaxSize()) {
                VerticalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    key = { page -> queue.getOrNull(page)?.workIdentity ?: "stream_end" },
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val item = queue.getOrNull(page)
                    val pageOffset = if (reduceMotion) 0f else pagerState.getOffsetDistanceInPages(page).absoluteValue.coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (!reduceMotion && pageOffset > 0.001f) {
                                    val s = 1f - pageOffset * 0.05f
                                    scaleX = s
                                    scaleY = s
                                    alpha = 1f - pageOffset * 0.28f
                                }
                            },
                    ) {
                        if (item == null) {
                            StreamEndCard(
                                offline = offline,
                                hasItems = queue.isNotEmpty(),
                                onExpandSearch = onExpandSearch,
                                onRestart = {
                                    scope.launch {
                                        if (reduceMotion) pagerState.scrollToPage(0)
                                        else pagerState.animateScrollToPage(0)
                                    }
                                },
                                onClose = onClose,
                            )
                        } else {
                            StreamItemPage(
                                item = item,
                                hideCovers = hideCovers,
                                reduceMotion = reduceMotion,
                                onOpen = { onOpenItem(item) },
                                onBookmark = { onBookmark(item) },
                                onToggleAnchor = { onToggleAnchor(item, page) },
                                onHide = {
                                    // Removing the item from queue naturally brings the next card to this page.
                                    onHide(item)
                                },
                                onShowEditions = { onShowEditions(item) },
                                onShowWhy = { onShowWhy(item) },
                                onShowMore = { onShowMoreActions(item) },
                            )
                        }
                    }
                }

                // Minimal top overlay bar aligned with standard TopAppBar / topBarRow() geometry
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .topBarRow(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    GlassIconButton(onClick = onClose) {
                        Icon(
                            ActionIcons.Back,
                            contentDescription = stringResource(R.string.rec_close),
                        )
                    }

                    if (reduceMotion) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                            if (pagerState.currentPage > 0) {
                                GlassIconButton(
                                    onClick = {
                                        scope.launch {
                                            pagerState.scrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                                        }
                                    },
                                ) {
                                    Icon(
                                        Icons.Filled.KeyboardArrowUp,
                                        contentDescription = stringResource(R.string.rec_stream_prev),
                                    )
                                }
                            }
                            if (pagerState.currentPage < totalPages - 1) {
                                GlassIconButton(
                                    onClick = {
                                        scope.launch {
                                            pagerState.scrollToPage((pagerState.currentPage + 1).coerceAtMost(totalPages - 1))
                                        }
                                    },
                                ) {
                                    Icon(
                                        Icons.Filled.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.rec_stream_next),
                                    )
                                }
                            }
                        }
                    }
                }

                // Render bottom sheets (Why here, Editions, More actions, Hide tag) inside this Dialog window
                // so they appear cleanly ON TOP of Stream instead of behind it.
                overlayModals()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StreamItemPage(
    item: RecommendationItem,
    hideCovers: Boolean,
    reduceMotion: Boolean,
    onOpen: () -> Unit,
    onBookmark: () -> Unit,
    onToggleAnchor: () -> Unit,
    onHide: () -> Unit,
    onShowEditions: () -> Unit,
    onShowWhy: () -> Unit,
    onShowMore: () -> Unit,
) {
    val variant = item.primaryVariant
    val russian = isRussianLocale()
    var descExpanded by rememberSaveable(item.workIdentity) { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        // Full-bleed blurred ambient background with unbounded edges (no top/bottom seam)
        if (!reduceMotion && !hideCovers && !variant.coverUrl.isNullOrBlank()) {
            CoverImage(
                model = variant.coverUrl,
                title = variant.title,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.65f)
                    .alpha(0.38f)
                    .blur(48.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
                contentScale = ContentScale.Crop,
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.35f),
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                MaterialTheme.colorScheme.surface,
                            ),
                        ),
                    ),
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f),
                                MaterialTheme.colorScheme.surface,
                            ),
                        ),
                    ),
            )
        }

        // Balanced editorial fullscreen layout: prominent centered cover above, metadata + action rail below
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 64.dp, bottom = Dimens.l, start = Dimens.l, end = Dimens.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = Dimens.s),
                contentAlignment = Alignment.Center,
            ) {
                CoverImage(
                    model = if (hideCovers) null else variant.coverUrl,
                    title = variant.title,
                    modifier = Modifier
                        .heightIn(min = 210.dp, max = 330.dp)
                        .aspectRatio(2f / 3f)
                        .shadow(16.dp, RoundedCornerShape(20.dp), clip = false)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpen),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                // Left column: reason + title + author + description + tags + Open CTA
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {

                    // Reason badge
                    val primaryReason = item.reasons.firstOrNull()
                    if (primaryReason != null) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onShowWhy)
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.xxs),
                        ) {
                            Icon(
                                Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = formatRecommendationReason(primaryReason, russian),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Text(
                        text = variant.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val metaLine = buildList {
                        variant.author?.takeIf { it.isNotBlank() }?.let { add(it) }
                        val fmtRes = runCatching { SourceContent.valueOf(variant.content).hubLabelRes() }.getOrNull()
                        if (fmtRes != null) add(stringResource(fmtRes))
                        if (!variant.language.isNullOrBlank()) add(variant.language!!.uppercase())
                    }.joinToString(" · ")
                    if (metaLine.isNotEmpty()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (!variant.description.isNullOrBlank()) {
                        Text(
                            text = variant.description!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (descExpanded) 10 else 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .yomuAnimateContentSize(YomuMotion.SELECTION_MOVE_MS)
                                .clickable { descExpanded = !descExpanded },
                        )
                    }

                    if (variant.meaningfulGenres.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                            verticalArrangement = Arrangement.spacedBy(Dimens.xxs),
                        ) {
                            variant.meaningfulGenres.take(3).forEach { tag ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Text(
                                        text = app.yomu.domain.catalog.GenreMatcher.displayName(tag, russian),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = Dimens.s, vertical = Dimens.xxs),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(Dimens.xs))

                    val openLabel = when {
                        variant.isLocal && variant.content.equals(SourceContent.AUDIO.name, ignoreCase = true) ->
                            stringResource(R.string.rec_action_listen)
                        variant.isLocal ->
                            stringResource(R.string.rec_action_read)
                        else ->
                            stringResource(R.string.rec_open_in_source, variant.sourceName)
                    }
                    GlassButton(
                        onClick = onOpen,
                        modifier = Modifier.fillMaxWidth(),
                        accent = true,
                    ) {
                        Text(openLabel)
                    }
                }

                // Right vertical action rail (48dp accessible Liquid Glass targets with velvet animated icons)
                Column(
                    verticalArrangement = Arrangement.spacedBy(Dimens.s),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    var editionsTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                    StreamRailButton(
                        contentDescription = stringResource(R.string.rec_action_bookmark),
                        highlighted = item.isBookmarked,
                        onClick = onBookmark,
                    ) { tint ->
                        BookmarkAnimatedIcon(bookmarked = item.isBookmarked, tint = tint)
                    }
                    StreamRailButton(
                        contentDescription = stringResource(R.string.rec_action_more_like_this),
                        highlighted = item.isAnchored,
                        onClick = onToggleAnchor,
                    ) { tint ->
                        HeartFillAnimatedIcon(filled = item.isAnchored, tint = tint)
                    }
                    StreamRailButton(
                        contentDescription = stringResource(R.string.rec_action_not_interested),
                        highlighted = false,
                        onClick = onHide,
                    ) { tint ->
                        Icon(ActionIcons.Close, contentDescription = null, tint = tint)
                    }
                    if (item.variants.size > 1) {
                        StreamRailButton(
                            contentDescription = stringResource(R.string.rec_editions_count, item.variants.size),
                            highlighted = false,
                            onClick = { editionsTrigger += 1; onShowEditions() },
                        ) { tint ->
                            LayersSpreadIcon(trigger = editionsTrigger, tint = tint)
                        }
                    }
                    StreamRailButton(
                        contentDescription = stringResource(R.string.rec_action_more),
                        highlighted = false,
                        onClick = onShowMore,
                    ) { tint ->
                        MoreActionIcon(expanded = false, contentDescription = null, tint = tint)
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamRailButton(
    contentDescription: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    iconContent: @Composable (tint: Color) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val accentOverlay = glassAccentOverlay()
    val tintOverlay by animateColorAsState(
        targetValue = if (highlighted) accentOverlay else Color.Transparent,
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "stream-rail-bg",
    )
    val accentInk = glassAccentContentColor()
    val tintColor by animateColorAsState(
        targetValue = if (highlighted) accentInk else MaterialTheme.colorScheme.onSurface,
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "stream-rail-tint",
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .glassFinishedPress(
                interaction = interaction,
                role = GlassFinishRole.Tool,
                backdrop = GlassBackdrop.AlreadyBlurred,
                tintOverlay = tintOverlay,
            )
            .clickable(
                interactionSource = interaction,
                indication = glassIndication(),
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.actionIconPress(interaction), contentAlignment = Alignment.Center) {
            iconContent(tintColor)
        }
    }
}

@Composable
private fun StreamEndCard(
    offline: Boolean,
    hasItems: Boolean,
    onExpandSearch: () -> Unit,
    onRestart: () -> Unit,
    onClose: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Icon(
                Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp),
            )
            Text(
                text = stringResource(R.string.rec_stream_end_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.rec_stream_end_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!offline) {
                GlassButton(
                    onClick = onExpandSearch,
                    modifier = Modifier.fillMaxWidth(),
                    accent = true,
                ) {
                    Text(stringResource(R.string.rec_find_more_by_genre))
                }
            }
            if (hasItems) {
                YomuSecondaryButton(
                    onClick = onRestart,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.rec_stream_restart))
                }
            }
            YomuSecondaryButton(
                onClick = onClose,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.rec_close))
            }
        }
    }
}
