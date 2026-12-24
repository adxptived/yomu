package app.yomu.feature.catalog

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.yomu.core.ui.components.turnOnChange
import app.yomu.core.ui.components.ResultIcon
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.text.HtmlCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.BookmarkAnimatedIcon
import app.yomu.core.ui.components.ShuffleAnimatedIcon
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.LocalHideCovers
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.PagerDots
import app.yomu.core.ui.components.SkeletonBox
import app.yomu.core.ui.components.SkeletonGroup
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.coverPlaceholderColor
import app.yomu.core.ui.components.glassCardPress
import app.yomu.core.ui.components.rememberCoverColor
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue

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
    favoriteUrlsBySource: Map<Long, Set<String>> = emptyMap(),
    onLongClickSlide: ((HeroSlide) -> Unit)? = null,
    onToggleLibrary: ((HeroSlide) -> Unit)? = null,
    onGenreClick: ((String) -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
) {
    if (slides.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { slides.size })
    val reduceMotion = LocalReduceMotion.current

    val dragging by pagerState.interactionSource.collectIsDraggedAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, slides.size, dragging, reduceMotion) {
        if (reduceMotion || slides.size < 2 || dragging) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(HERO_AUTO_ADVANCE_MS)
                val next = (pagerState.currentPage + 1) % slides.size
                if (!pagerState.isScrollInProgress) {
                    pagerState.animateScrollToPage(next, animationSpec = YomuMotion.effectsTween(YomuMotion.PAGER_SETTLE_MS))
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.catalog_spotlight_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onShuffle != null) {
                var shuffleTrigger by remember { mutableStateOf(0) }
                val shuffleCd = stringResource(R.string.catalog_spotlight_shuffle)
                GlassPill(
                    onClick = { shuffleTrigger += 1; onShuffle() },
                    modifier = Modifier.semantics { contentDescription = shuffleCd },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ShuffleAnimatedIcon(
                            trigger = shuffleTrigger,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.catalog_spotlight_shuffle_short),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            key = { index -> slides[index].let { "${it.source.id}:${it.item.url}" } },
            contentPadding = PaddingValues(horizontal = Dimens.l),
            pageSpacing = Dimens.m,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val slide = slides[page]
            HeroSlideCard(
                pagerState = pagerState,
                slide = slide,
                inLibrary = slide.item.url in favoriteUrlsBySource[slide.source.id].orEmpty(),
                onClick = { onOpenSlide(slide) },
                onLongClick = onLongClickSlide?.let { cb -> { cb(slide) } },
                onToggleLibrary = onToggleLibrary?.let { cb -> { cb(slide) } },
                onGenreClick = onGenreClick,
                modifier = if (reduceMotion) {
                    Modifier
                } else {
                    Modifier.graphicsLayer {
                        val pageOffset = pagerState.getOffsetDistanceInPages(page).absoluteValue.coerceAtMost(1f)
                        val s = lerp(1f, 0.965f, pageOffset)
                        scaleX = s
                        scaleY = s
                        alpha = lerp(1f, 0.86f, pageOffset)
                    }
                },
            )
        }

        PagerDots(
            pager = pagerState,
            active = MaterialTheme.colorScheme.primary,
            inactive = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
internal fun CatalogHeroSkeleton(modifier: Modifier = Modifier) = SkeletonGroup {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            SkeletonBox(Modifier.size(18.dp).clip(CircleShape))
            SkeletonBox(Modifier.width(128.dp).height(18.dp))
            Box(Modifier.weight(1f))
            SkeletonBox(Modifier.width(84.dp).height(32.dp).clip(CircleShape))
        }
        SkeletonBox(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.l)
                .height(212.dp)
                .clip(MaterialTheme.shapes.large),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkeletonBox(Modifier.width(20.dp).height(6.dp).clip(CircleShape))
            SkeletonBox(Modifier.size(6.dp).clip(CircleShape))
            SkeletonBox(Modifier.size(6.dp).clip(CircleShape))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroSlideCard(
    pagerState: androidx.compose.foundation.pager.PagerState,
    slide: HeroSlide,
    inLibrary: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onToggleLibrary: (() -> Unit)? = null,
    onGenreClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hideCovers = LocalHideCovers.current
    val coverUrl = slide.item.thumbnailUrl?.takeIf { it.isNotBlank() && !hideCovers }
    val coverTint = rememberCoverColor(coverUrl)
    val baseTint = coverTint ?: coverPlaceholderColor(slide.item.title)
    val fallbackEnd = MaterialTheme.colorScheme.surfaceContainerLow
    val interaction = remember { MutableInteractionSource() }
    val glassRim = remember {
        BorderStroke(
            1.dp,
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.05f)),
            ),
        )
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent,
        border = glassRim,
        modifier = modifier
            .fillMaxWidth()
            .height(212.dp)
            .glassCardPress(interaction)
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ).catalogCardSwipe(pagerState),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(Brush.linearGradient(listOf(baseTint, fallbackEnd))),
            )
            if (coverUrl != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val blurModel = remember(coverUrl, context) {
                    coil3.request.ImageRequest.Builder(context)
                        .data(coverUrl)
                        .size(160, 240)
                        .build()
                }
                AsyncImage(
                    model = blurModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .blur(24.dp),
                )
            }
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.34f),
                            0.36f to Color.Black.copy(alpha = 0.56f),
                            1f to Color.Black.copy(alpha = 0.80f),
                        ),
                    ),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0.55f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.42f),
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
                Box(
                    modifier = Modifier
                        .size(width = 104.dp, height = 154.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp)),
                ) {
                    CoverImage(
                        model = slide.item.thumbnailUrl,
                        title = slide.item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f).height(154.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (onToggleLibrary != null) Modifier.padding(end = 36.dp) else Modifier),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White,
                            modifier = Modifier.weight(1f, fill = false),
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
                        val isFresh = slide.browseTab == BrowseTab.LATEST
                        val accentBg = yomuAccentContainerColor()
                        val accentFg = yomuAccentContentColor()
                        Surface(
                            shape = CircleShape,
                            color = if (isFresh) accentBg.copy(alpha = 0.88f)
                            else Color.White.copy(alpha = 0.15f),
                            contentColor = if (isFresh) accentFg
                            else Color.White.copy(alpha = 0.92f),
                        ) {
                            Text(
                                text = stringResource(
                                    if (isFresh) R.string.catalog_spotlight_badge_fresh
                                    else R.string.catalog_spotlight_badge_featured,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                        if (onToggleLibrary == null && inLibrary) {
                            Surface(
                                shape = CircleShape,
                                color = accentBg.copy(alpha = 0.90f),
                                contentColor = accentFg,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.BookmarkAdded,
                                    contentDescription = stringResource(R.string.in_library),
                                    modifier = Modifier.padding(4.dp).size(12.dp),
                                )
                            }
                        }
                    }

                    val slideGenres = remember(slide) {
                        (slide.enrichment?.genres?.takeIf { it.isNotEmpty() } ?: slide.item.genres)
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                            .take(2)
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = slide.item.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        val metaLine = remember(slide, context, slideGenres) {
                            buildList {
                                slide.enrichment?.year?.let { add(it.toString()) }
                                slide.item.author?.takeIf { it.isNotBlank() }?.let(::add)
                                if (slideGenres.isEmpty() && isEmpty()) {
                                    add(contentLabel(context, slide.source.content))
                                }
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
                    }

                    val rawDesc = slide.enrichment?.description ?: slide.item.description
                    val cleanDesc by produceState(
                        initialValue = rawDesc?.takeIf { it.isNotBlank() && '<' !in it && '&' !in it }?.trim().orEmpty(),
                        key1 = rawDesc,
                    ) {
                        value = if (rawDesc.isNullOrBlank()) {
                            ""
                        } else if ('<' !in rawDesc && '&' !in rawDesc) {
                            rawDesc.trim()
                        } else {
                            withContext(Dispatchers.Default) {
                                HtmlCompat.fromHtml(rawDesc, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (cleanDesc.isNotEmpty()) {
                            Text(
                                text = cleanDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.86f),
                                maxLines = if (slideGenres.isNotEmpty()) 2 else 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (slideGenres.isNotEmpty()) {
                            HeroGenrePillsRow(
                                labels = slideGenres,
                                onTagClick = onGenreClick,
                            )
                        } else if (cleanDesc.isEmpty()) {
                            HeroGenrePillsRow(
                                labels = listOf(contentLabel(context, slide.source.content)),
                                onTagClick = null,
                            )
                        }
                    }
                }
            }

            if (onToggleLibrary != null) {
                val bookmarkCd = stringResource(if (inLibrary) R.string.title_remove_from_library else R.string.title_add_to_library)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = bookmarkCd,
                            onClick = onToggleLibrary,
                        )
                        .semantics { contentDescription = bookmarkCd },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                if (inLibrary) yomuAccentContainerColor().copy(alpha = 0.90f)
                                else Color.White.copy(alpha = 0.16f),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        BookmarkAnimatedIcon(
                            bookmarked = inLibrary,
                            modifier = Modifier.size(16.dp),
                            tint = if (inLibrary) yomuAccentContentColor() else Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroGenrePillsRow(
    labels: List<String>,
    onTagClick: ((String) -> Unit)?,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEach { tag ->
            val modifier = if (onTagClick != null) {
                Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onTagClick(tag) }
            } else {
                Modifier
            }
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.14f),
                contentColor = Color.White.copy(alpha = 0.90f),
                modifier = modifier,
            ) {
                Text(
                    text = tag,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}
