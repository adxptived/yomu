package app.yomu.feature.catalog

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.LocalHideCovers
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.rememberCoverColor
import app.yomu.core.ui.theme.Dimens
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

private const val HERO_AUTO_ADVANCE_MS = 6_000L

/**
 * Top-of-Catalog auto-rotating hero carousel populated strictly from active catalog sources.
 * Uses Poster on Blurred Backdrop on Android 12+ and a cover-tinted gradient scrim on older APIs.
 */
@Composable
internal fun CatalogHeroCarousel(
    slides: List<HeroSlide>,
    onOpenSlide: (HeroSlide) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (slides.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { slides.size })
    val reduceMotion = LocalReduceMotion.current

    val dragging by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(slides.size, dragging, reduceMotion) {
        if (!reduceMotion && slides.size > 1 && !dragging) {
            while (true) {
                delay(HERO_AUTO_ADVANCE_MS)
                val next = (pagerState.currentPage + 1).coerceIn(0, slides.lastIndex)
                if (next != pagerState.currentPage) pagerState.animateScrollToPage(next)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = Dimens.l),
            pageSpacing = Dimens.m,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            HeroSlideCard(
                slide = slides[page],
                onClick = { onOpenSlide(slides[page]) },
            )
        }

        if (slides.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(slides.size) { index ->
                    val selected = pagerState.currentPage == index
                    val width by animateDpAsState(
                        targetValue = if (selected) 20.dp else 6.dp,
                        animationSpec = if (reduceMotion) tween(0) else YomuMotion.fastSpatialSpring(),
                        label = "hero-dot-w",
                    )
                    val color by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        },
                        animationSpec = tween(if (reduceMotion) 0 else 180),
                        label = "hero-dot-c",
                    )
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(color),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroSlideCard(
    slide: HeroSlide,
    onClick: () -> Unit,
) {
    val hideCovers = LocalHideCovers.current
    val coverUrl = slide.item.thumbnailUrl?.takeIf { it.isNotBlank() && !hideCovers }
    val coverTint = rememberCoverColor(coverUrl)
    val baseTint = coverTint ?: MaterialTheme.colorScheme.surfaceContainerHighest
    val fallbackEnd = MaterialTheme.colorScheme.surfaceContainerLow

    YomuCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(208.dp),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(Brush.linearGradient(listOf(baseTint, fallbackEnd))),
            )
            if (coverUrl != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .blur(20.dp),
                )
            }
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.70f),
                                Color.Black.copy(alpha = 0.85f),
                            ),
                        ),
                    ),
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(Dimens.l),
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    model = slide.item.thumbnailUrl,
                    title = slide.item.title,
                    modifier = Modifier.width(108.dp),
                    contentScale = ContentScale.Fit,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            SourceIcon(slide.source, size = 14.dp)
                            Text(
                                text = slide.group.title,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Text(
                        text = slide.item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val metaLine = remember(slide) {
                        buildList {
                            slide.enrichment?.year?.let { add(it.toString()) }
                            val genres = slide.enrichment?.genres?.takeIf { it.isNotEmpty() }
                                ?: slide.item.genres.take(2)
                            if (genres.isNotEmpty()) add(genres.joinToString(" · "))
                            if (isEmpty()) slide.item.author?.takeIf { it.isNotBlank() }?.let(::add)
                        }.joinToString(" · ")
                    }
                    if (metaLine.isNotEmpty()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val rawDesc = slide.enrichment?.description ?: slide.item.description
                    val cleanDesc = remember(rawDesc) {
                        rawDesc?.takeIf { it.isNotBlank() }?.let {
                            HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
                        }.orEmpty()
                    }
                    if (cleanDesc.isNotEmpty()) {
                        Text(
                            text = cleanDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
