package app.yomu.feature.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.font.FontWeight
import app.yomu.core.ui.R as CoreR
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import app.yomu.core.ui.components.LocalReduceMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.yomu.core.ui.components.GlassActionRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import app.yomu.core.ui.components.GlassButton
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.GlassIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCompactCard
import app.yomu.core.ui.components.YomuSectionHeader
import app.yomu.core.ui.components.YomuStar
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.RelatedTitle
import app.yomu.domain.model.TrackerPerson
import app.yomu.domain.model.TrackerRecommendation
import app.yomu.domain.model.TrackerTitleDetails

private const val SECTION_PREVIEW_COUNT = 4

private fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", count / 1_000_000f)
    count >= 10_000 -> String.format(java.util.Locale.US, "%.1fK", count / 1_000f)
    count >= 1_000 -> String.format(java.util.Locale.US, "%.1fK", count / 1_000f)
    else -> count.toString()
}

@Composable
internal fun MetadataSummaryCard(
    meta: ExternalMetadata,
    details: TrackerTitleDetails?,
    onChange: (() -> Unit)?,
    onReset: () -> Unit,
    onOpenTrackerPage: (() -> Unit)?,
    consumeLink: (String, Long) -> Boolean = { _, _ -> false },
) {
    YomuCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l, vertical = Dimens.xs),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.m),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            val colors = MaterialTheme.colorScheme
            val subtitle = listOfNotNull(
                (details?.year ?: meta.year)?.toString(),
                (details?.format ?: meta.format)?.takeIf { it.isNotBlank() }
                    ?.lowercase()?.replace('_', ' ')?.replaceFirstChar { it.titlecase() },
                details?.status?.let { trackerStatusLabel(it) },
            ).joinToString(" · ")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConfirmedLink(meta.provider, meta.id, consumeLink)
                Text(
                    stringResource(R.string.metadata_external_title, meta.provider),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                details?.score?.let { score ->
                    Surface(
                        shape = CircleShape,
                        color = colors.primary.copy(alpha = 0.14f),
                        contentColor = colors.primary,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Dimens.s, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(YomuStar, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text("${score.toInt()}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (onOpenTrackerPage != null) {
                    GlassIconButton(onClick = onOpenTrackerPage) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.tracker_page_open), Modifier.size(18.dp))
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    details?.coverUrl ?: meta.coverUrl,
                    meta.title,
                    Modifier.width(50.dp),
                    placeholderStyle = app.yomu.core.ui.components.CoverPlaceholderStyle.MANGA,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        meta.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    meta.altTitle?.takeIf { it.isNotBlank() && it != meta.title }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val volCh = listOfNotNull(
                        details?.volumes?.let { stringResource(CoreR.string.tracker_volumes_count, it) },
                        details?.chapters?.let { stringResource(CoreR.string.tracker_chapters_count, it) },
                    ).joinToString(" · ")
                    val pop = details?.popularity
                    val fav = details?.favourites
                    if (volCh.isNotBlank() || pop != null || fav != null) {
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (volCh.isNotBlank()) {
                                Text(volCh, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                            }
                            if (pop != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(Icons.Outlined.Groups, null, Modifier.size(13.dp), tint = colors.onSurfaceVariant)
                                    Text(formatCompactCount(pop), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                }
                            }
                            if (fav != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(Icons.Outlined.FavoriteBorder, null, Modifier.size(13.dp), tint = colors.primary)
                                    Text(formatCompactCount(fav), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            val animeList = details?.relatedAnime.orEmpty()
            if (animeList.isNotEmpty()) {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.35f))
                if (animeList.size == 1) {
                    val single = animeList.first()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { app.yomu.core.common.Share.openUrl(ctx, single.url) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.LiveTv, null, Modifier.size(16.dp), tint = colors.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(CoreR.string.tracker_related_anime),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                single.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                } else {
                    var animeExpanded by remember(animeList) { mutableStateOf(false) }
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { animeExpanded = !animeExpanded }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.LiveTv, null, Modifier.size(16.dp), tint = colors.primary)
                            Text(
                                stringResource(CoreR.string.tracker_related_anime),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                animeList.size.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                            )
                            Icon(
                                if (animeExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = colors.onSurfaceVariant,
                            )
                        }
                        AnimatedVisibility(visible = animeExpanded) {
                            Column(
                                modifier = Modifier.padding(top = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                animeList.forEach { anime ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.small)
                                            .clickable { app.yomu.core.common.Share.openUrl(ctx, anime.url) }
                                            .padding(horizontal = 4.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Outlined.PlayArrow, null, Modifier.size(15.dp), tint = colors.primary)
                                        Text(
                                            anime.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(
                                            Icons.AutoMirrored.Outlined.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = colors.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.35f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                app.yomu.core.ui.components.YomuTextButton(onClick = onReset) {
                    Icon(Icons.Outlined.LinkOff, null, Modifier.size(16.dp).padding(end = 2.dp), tint = colors.onSurfaceVariant)
                    Text(
                        stringResource(R.string.metadata_unlink),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                    )
                }
                if (onChange != null) {
                    app.yomu.core.ui.components.YomuTextButton(onClick = onChange) {
                        Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(16.dp).padding(end = 2.dp), tint = colors.primary)
                        Text(
                            stringResource(R.string.metadata_change),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TitlePeopleSection(
    title: String,
    state: TrackerSectionState<TrackerPerson>?,
    onMore: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    isStaff: Boolean = false,
    onFindInSources: ((String) -> Unit)? = null,
) {
    if (state == null) return
    val ready = state as? TrackerSectionState.Ready
    if (ready != null && ready.items.isEmpty()) return

    val countLabel = ready?.let { if (it.hasMore) "${it.items.size}+" else it.items.size.toString() }
    val showMore = ready != null && (ready.hasMore || ready.items.size > SECTION_PREVIEW_COUNT)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Dimens.s),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        YomuSectionHeader(
            title = title,
            countLabel = countLabel,
            actionLabel = if (showMore) stringResource(R.string.tracker_page_more) else null,
            onAction = if (showMore) onMore else null,
        )
        PeopleRow(
            state = state,
            onRetry = onRetry,
            onLoadMore = onLoadMore,
            isStaff = isStaff,
            onFindInSources = onFindInSources,
        )
    }
}

@Composable
internal fun TitleRelatedSection(
    related: List<RelatedTitle>,
    onFindInSources: (RelatedTitle) -> Unit,
) {
    if (related.isEmpty()) return
    var previewRelated by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<RelatedTitle?>(null) }
    val haptic = app.yomu.core.ui.components.rememberHaptic()
    previewRelated?.let { item ->
        if (!item.coverUrl.isNullOrBlank()) {
            app.yomu.core.ui.components.FullscreenImageViewer(
                model = item.coverUrl,
                contentDescription = item.title,
                onDismiss = { previewRelated = null },
            )
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Dimens.s),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        val uniqueRelated = remember(related) { related.distinctBy { it.relation to it.id } }
        YomuSectionHeader(
            title = stringResource(R.string.metadata_related),
            count = uniqueRelated.size,
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = Dimens.l),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            items(uniqueRelated, key = { "${it.relation}:${it.id}" }) { item ->
                YomuCompactCard(
                    onClick = { onFindInSources(item) },
                    modifier = Modifier.width(124.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(Dimens.s),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        CoverImage(
                            model = item.coverUrl,
                            title = item.title,
                            placeholderStyle = app.yomu.core.ui.components.CoverPlaceholderStyle.MANGA,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .combinedClickable(
                                    onClick = { onFindInSources(item) },
                                    onLongClick = {
                                        if (!item.coverUrl.isNullOrBlank()) {
                                            haptic.perform()
                                            previewRelated = item
                                        }
                                    },
                                    onLongClickLabel = stringResource(app.yomu.core.ui.R.string.image_view_full),
                                ),
                        )
                        Text(
                            text = relationLabel(item.relation),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TitleRecommendationsSection(
    state: TrackerSectionState<TrackerRecommendation>?,
    onFindInSources: (TrackerRecommendation) -> Unit,
    onMore: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    if (state == null) return
    val ready = state as? TrackerSectionState.Ready
    if (ready != null && ready.items.isEmpty()) return

    val countLabel = ready?.let { if (it.hasMore) "${it.items.size}+" else it.items.size.toString() }
    val showMore = ready != null && (ready.hasMore || ready.items.size > SECTION_PREVIEW_COUNT)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Dimens.s),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        YomuSectionHeader(
            title = stringResource(R.string.tracker_page_recommendations),
            countLabel = countLabel,
            actionLabel = if (showMore) stringResource(R.string.tracker_page_more) else null,
            onAction = if (showMore) onMore else null,
        )
        RecommendationsRow(
            state = state,
            onOpen = {},
            onRetry = onRetry,
            onLoadMore = onLoadMore,
            onOpenRecommendationItem = onFindInSources,
        )
    }
}

@Composable
internal fun relationLabel(relation: String): String = stringResource(
    when (relation) {
        "SEQUEL" -> R.string.relation_sequel
        "PREQUEL" -> R.string.relation_prequel
        "SIDE_STORY" -> R.string.relation_side_story
        "SPIN_OFF" -> R.string.relation_spin_off
        "ALTERNATIVE" -> R.string.relation_alternative
        "ADAPTATION" -> R.string.relation_adaptation
        "SUMMARY" -> R.string.relation_summary
        "CHARACTER" -> R.string.relation_character
        else -> R.string.relation_other
    },
)

@Composable
private fun trackerStatusLabel(status: String): String = when (status.uppercase()) {
    "RELEASING", "CURRENTLY_PUBLISHING" -> stringResource(R.string.status_ongoing)
    "FINISHED", "FINISHED_PUBLISHING" -> stringResource(R.string.status_completed)
    "HIATUS", "ON_HIATUS" -> stringResource(R.string.status_hiatus)
    "NOT_YET_RELEASED", "NOT_YET_PUBLISHED" -> stringResource(R.string.tracker_status_announced)
    "CANCELLED", "DISCONTINUED" -> stringResource(R.string.tracker_status_discontinued)
    else -> status.lowercase().replace('_', ' ').replaceFirstChar { it.titlecase() }
}

@Composable
private fun ConfirmedLink(provider: String, id: Long, consume: (String, Long) -> Boolean) {
    val joined = remember { Animatable(1f) }
    val reduce = LocalReduceMotion.current
    LaunchedEffect(provider, id, reduce) {
        if (consume(provider, id) && !reduce) {
            joined.snapTo(0f)
            joined.animateTo(1f, tween(240))
        } else joined.snapTo(1f)
    }
    val ink = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24f
        rotate(-45f) {
            repeat(2) { i ->
                val shift = (2 * i - 1) * (7f - joined.value * 3f) * u
                drawRoundRect(ink, center + Offset(shift - 5f * u, -3f * u), Size(10f * u, 6f * u),
                    CornerRadius(3f * u), style = Stroke(1.7f * u))
            }
        }
    }
}
