package app.yomu.core.ui.components

import androidx.compose.animation.core.AnimationVector1D
import coil3.decode.DataSource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.Dimens
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import coil3.size.Precision
import coil3.size.Size

private object CoverSizes {
    val GRID_TILE = Size(360, 540)
    val LIST_THUMB = Size(180, 270)
}

/** Main colour of the generated placeholder for [title]; also tints pages of books without a cover image. */
fun coverPlaceholderColor(title: String): Color = Color.hsl(placeholderHue(title), 0.42f, 0.45f)

// Hues from cyan through blue, violet and pink to orange: no greens, in line with the lavender palette.
private fun placeholderHue(title: String): Float = (200f + title.hashCode().mod(180)) % 360f

/** Visual style of the generated placeholder shown while a cover/avatar is loading or unavailable. */
enum class CoverPlaceholderStyle {
    /** Classic cloth-bound book spine (default for books and novels). */
    BOOK,
    /** Manga / comic card: tonal diagonal gradient with manga panel icon (no book spine). */
    MANGA,
    /** Character portrait: soft vertical gradient with person icon and initials. */
    CHARACTER,
    /** Author / creator / staff portrait: soft vertical gradient with creator pen icon and initials. */
    AUTHOR,
    /** Audiobook cover: tonal gradient with headphones icon. */
    AUDIO,
    /** Generated binding for tiles which draw their own title over the cover. */
    BOOK_BACKGROUND,
}

@Composable
private fun CoverFallback(title: String, style: CoverPlaceholderStyle, compact: Boolean = false) {
    when (style) {
        CoverPlaceholderStyle.BOOK -> BookCoverFallback(title, compact)
        CoverPlaceholderStyle.BOOK_BACKGROUND -> BookCoverFallback(title, showTitle = false)
        CoverPlaceholderStyle.MANGA -> MangaCoverFallback(title, compact)
        CoverPlaceholderStyle.AUDIO -> AudioCoverFallback(title, compact)
        CoverPlaceholderStyle.CHARACTER -> PortraitCoverFallback(title, Icons.Outlined.Person, isAuthor = false, compact = compact)
        CoverPlaceholderStyle.AUTHOR -> PortraitCoverFallback(title, Icons.Outlined.Edit, isAuthor = true, compact = compact)
    }
}

@Composable
private fun BookCoverFallback(title: String, compact: Boolean = false, showTitle: Boolean = true) {
    val hue = placeholderHue(title)
    val binding = remember(hue) {
        val cloth = Color.hsl(hue, 0.38f, 0.34f)
        val shade = Color.hsl((hue + 24f) % 360f, 0.40f, 0.21f)
        Brush.horizontalGradient(
            0f to shade, 0.035f to cloth, 0.06f to shade,
            0.085f to cloth, 1f to shade,
        )
    }
    val background = Modifier.fillMaxSize().background(binding)
    if (showTitle) CoverFallbackLabel(title, background, compact = compact) else Box(background)
}

/**
 * Book-style manga tankōbon placeholder: exact same cloth/shade HSL palette as [BookCoverFallback],
 * with a right-side Japanese binding crease and a subtle lower paper obi band.
 */
@Composable
private fun MangaCoverFallback(title: String, compact: Boolean = false) {
    val hue = placeholderHue(title)
    val cloth = remember(hue) { Color.hsl(hue, 0.38f, 0.34f) }
    val shade = remember(hue) { Color.hsl((hue + 24f) % 360f, 0.40f, 0.21f) }
    val binding = remember(cloth, shade) {
        Brush.horizontalGradient(
            0f to shade,
            0.915f to cloth,
            0.94f to shade,
            0.965f to cloth,
            1f to shade,
        )
    }
    CoverFallbackLabel(
        title,
        Modifier
            .fillMaxSize()
            .background(binding)
            .drawBehind {
                // Subtle lower paper obi strip typical of Japanese manga volumes
                val obiTop = size.height * 0.77f
                drawRect(
                    color = shade.copy(alpha = 0.55f),
                    topLeft = Offset(0f, obiTop),
                    size = androidx.compose.ui.geometry.Size(size.width, size.height - obiTop),
                )
                drawLine(
                    color = cloth.copy(alpha = 0.45f),
                    start = Offset(0f, obiTop),
                    end = Offset(size.width, obiTop),
                    strokeWidth = 1.dp.toPx(),
                )
            },
        compact = compact,
    )
}

/**
 * Book-style audiobook placeholder: exact same cloth/shade HSL palette as [BookCoverFallback],
 * with quiet tone-on-tone embossed headphone arch in the background.
 */
@Composable
private fun AudioCoverFallback(title: String, compact: Boolean = false) {
    val hue = placeholderHue(title)
    val cloth = remember(hue) { Color.hsl(hue, 0.38f, 0.34f) }
    val shade = remember(hue) { Color.hsl((hue + 24f) % 360f, 0.40f, 0.21f) }
    val bg = remember(cloth, shade) { Brush.verticalGradient(listOf(cloth, shade)) }
    CoverFallbackLabel(
        title,
        Modifier
            .fillMaxSize()
            .background(bg)
            .drawBehind {
                val motif = shade.copy(alpha = 0.52f)
                val cx = size.width * 0.5f
                val cy = size.height * 0.58f
                val r = size.minDimension * 0.34f
                val stroke = (size.minDimension * 0.08f).coerceIn(4.dp.toPx(), 10.dp.toPx())
                drawArc(
                    color = motif,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f),
                    style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
                val cupW = stroke * 1.45f
                val cupH = r * 0.65f
                drawRoundRect(
                    color = motif,
                    topLeft = Offset(cx - r - cupW * 0.4f, cy - cupH * 0.2f),
                    size = androidx.compose.ui.geometry.Size(cupW, cupH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(cupW * 0.5f, cupW * 0.5f),
                )
                drawRoundRect(
                    color = motif,
                    topLeft = Offset(cx + r - cupW * 0.6f, cy - cupH * 0.2f),
                    size = androidx.compose.ui.geometry.Size(cupW, cupH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(cupW * 0.5f, cupW * 0.5f),
                )
            },
        compact = compact,
    )
}

/**
 * Book-style portrait placeholder for characters & authors/staff: exact same cloth/shade HSL palette
 * and clean white typography as [BookCoverFallback], with a quiet tone-on-tone embossed silhouette
 * (head-and-shoulders bust for characters, editorial fountain nib for authors/staff).
 */
@Composable
private fun PortraitCoverFallback(
    name: String,
    @Suppress("UNUSED_PARAMETER") icon: androidx.compose.ui.graphics.vector.ImageVector,
    isAuthor: Boolean,
    compact: Boolean = false,
) {
    val hue = placeholderHue(name)
    val cloth = remember(hue) { Color.hsl(hue, 0.38f, 0.34f) }
    val shade = remember(hue) { Color.hsl((hue + 24f) % 360f, 0.40f, 0.21f) }
    val bg = remember(cloth, shade, isAuthor) {
        if (isAuthor) Brush.linearGradient(listOf(cloth, shade))
        else Brush.verticalGradient(listOf(cloth, shade))
    }
    CoverFallbackLabel(
        name,
        Modifier
            .fillMaxSize()
            .background(bg)
            .drawWithCache {
                val motif = shade.copy(alpha = 0.58f)
                val quillPath = if (isAuthor) {
                    androidx.compose.ui.graphics.Path().apply {
                        moveTo(size.width * 0.86f, size.height * 0.48f)
                        quadraticTo(size.width * 0.96f, size.height * 0.72f, size.width * 0.62f, size.height * 0.94f)
                        lineTo(size.width * 0.46f, size.height * 0.96f)
                        lineTo(size.width * 0.54f, size.height * 0.82f)
                        quadraticTo(size.width * 0.64f, size.height * 0.58f, size.width * 0.86f, size.height * 0.48f)
                        close()
                    }
                } else null
                onDrawBehind {
                    if (quillPath != null) {
                        drawPath(quillPath, color = motif)
                        drawLine(
                            color = cloth.copy(alpha = 0.45f),
                            start = Offset(size.width * 0.52f, size.height * 0.90f),
                            end = Offset(size.width * 0.78f, size.height * 0.62f),
                            strokeWidth = 1.5.dp.toPx(),
                        )
                    } else {
                        // Subtle embossed character head-and-shoulders bust anchored at the bottom
                        val headR = size.minDimension * 0.20f
                        val headCy = size.height * 0.56f
                        drawCircle(
                            color = motif,
                            radius = headR,
                            center = Offset(size.width * 0.5f, headCy),
                        )
                        val shoulderW = size.width * 0.78f
                        val shoulderH = size.height * 0.46f
                        drawOval(
                            color = motif,
                            topLeft = Offset((size.width - shoulderW) * 0.5f, headCy + headR * 1.18f),
                            size = androidx.compose.ui.geometry.Size(shoulderW, shoulderH),
                        )
                    }
                }
            },
        compact = compact,
    )
}

/**
 * Cover with a generated placeholder behind the image: a colour derived from the title and the title itself, or its
 * initials on thumbnails too narrow for whole words (no "Smok/e" breaks in lists and history).
 */
@Composable
fun CoverImage(
    model: Any?,
    title: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    aspect: Float = 2f / 3f,
    adaptiveAspect: Boolean = false,
    minAspect: Float = 2f / 3f,
    maxAspect: Float = 16f / 10f,
    sourceId: Long? = null,
    placeholderStyle: CoverPlaceholderStyle = CoverPlaceholderStyle.BOOK,
    onAspectMeasured: ((Float) -> Unit)? = null,
    targetSize: Size? = null,
    compactFallback: Boolean = false,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.small,
) {
    // Local files without artwork need neither a request nor any image state.
    if (model == null && !adaptiveAspect) {
        Box(modifier.aspectRatio(aspect.coerceAtLeast(0.1f)).clip(shape)) {
            CoverFallback(title, placeholderStyle, compact = compactFallback)
        }
        return
    }
    val remote = CoverCache.remoteCoverUrl(model)
    val url = remote ?: (model as? String)?.takeIf { it.isNotBlank() }
    val isRemote = remote != null
    var measuredAspect by remember(model, aspect) { mutableStateOf(url?.let { CoverAspectCache.ratioOf(it) }) }
    val lowerAspect = minAspect.coerceAtLeast(0.1f)
    val upperAspect = maxAspect.coerceAtLeast(lowerAspect)
    val targetAspect = if (adaptiveAspect && measuredAspect != null) {
        measuredAspect!!.coerceIn(lowerAspect, upperAspect)
    } else {
        aspect.coerceAtLeast(0.1f)
    }
    val reduceMotion = LocalReduceMotion.current
    val effectiveAspect = if (adaptiveAspect) {
        animateFloatAsState(
            targetValue = targetAspect,
            animationSpec = if (reduceMotion) snap() else tween(200),
            label = "cover-aspect",
        ).value
    } else {
        targetAspect
    }
    val revision = if (isRemote) CoverCache.revision else 0
    val headers = if (isRemote) CoverCache.headersRevision else 0
    var blocked by remember(model) {
        mutableStateOf(remote != null && CoverCache.failures.blocked(remote))
    }
    var loaded by remember(model) { mutableStateOf(false) }
    var reloadKey by remember(model) { mutableIntStateOf(0) }
    var lastRevision by remember(model) { mutableIntStateOf(revision) }
    var lastHeaders by remember(model) { mutableIntStateOf(headers) }
    if (isRemote && (revision != lastRevision || headers != lastHeaders)) {
        lastRevision = revision
        lastHeaders = headers
        // Keep already-loaded artwork steady across pull-to-refresh; only retry failed or unloaded covers.
        if (!loaded || blocked) {
            blocked = remote != null && CoverCache.failures.blocked(remote)
            reloadKey++
        }
    }
    // Allocate a layer only while new artwork replaces its placeholder. Scrolling back
    // to a decoded memory hit must never replay the fade.
    var reveal by remember(model) { mutableStateOf<Animatable<Float, AnimationVector1D>?>(null) }
    val fade = reveal
    if (fade != null) {
        LaunchedEffect(fade, reduceMotion) {
            if (!reduceMotion) fade.animateTo(1f, tween(YomuMotion.CONTENT_ENTER_MS, easing = YomuMotion.ScreenEase))
            reveal = null
        }
    }
    val currentOnAspectMeasured by rememberUpdatedState(onAspectMeasured)
    Box(
        modifier
            .aspectRatio(effectiveAspect.coerceAtLeast(0.1f))
            .clip(shape),
        contentAlignment = Alignment.Center,
    ) {
        val showImage = model != null && !LocalHideCovers.current
        if (showImage && loaded && fade == null) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer))
        } else {
            CoverFallback(title, placeholderStyle, compact = compactFallback)
        }
        if (showImage && !blocked) {
            val context = LocalContext.current
            // Book/manga covers are opaque; RGB_565 halves memory footprint and doubles Coil memory cache capacity.
            val imageModel = remember(model, context, targetSize) {
                if (model is ImageRequest) model
                else ImageRequest.Builder(context)
                    .data(model)
                    .allowRgb565(true)
                    .apply {
                        if (targetSize != null) {
                            size(targetSize)
                            precision(Precision.INEXACT)
                        }
                    }
                    .build()
            }
            val renderImage: @Composable () -> Unit = {
                AsyncImage(
                    model = imageModel,
                    contentDescription = null,
                    alignment = Alignment.Center,
                    contentScale = contentScale,
                    onSuccess = { state ->
                        remote?.let(CoverCache.failures::remove)
                        if (!loaded && !reduceMotion && state.result.dataSource != DataSource.MEMORY_CACHE) {
                            reveal = Animatable(0f)
                        }
                        loaded = true
                        val img = state.result.image
                        if (img.width > 0 && img.height > 0) {
                            val r = img.width.toFloat() / img.height.toFloat()
                            CoverAspectCache.record(url, r, sourceId)
                            measuredAspect = r
                            currentOnAspectMeasured?.invoke(r)
                        }
                    },
                    onError = {
                        reveal = null
                        loaded = false
                        if (remote != null && headers == CoverCache.headersRevision) {
                            CoverCache.failures.record(remote)
                            blocked = true
                        }
                    },
                    modifier = if (fade == null || reduceMotion) Modifier.fillMaxSize()
                    else Modifier.fillMaxSize().graphicsLayer { alpha = fade.value },
                )
            }
            if (isRemote) {
                key(reloadKey) { renderImage() }
            } else {
                renderImage()
            }
        }
    }
}

/**
 * Picks initials vs full title at layout time without SubcomposeLayout (`BoxWithConstraints`),
 * keeping cover scrolling in grids and carousels free of measure-time subcompositions.
 */
@Composable
private fun CoverFallbackLabel(title: String, modifier: Modifier, compact: Boolean = false) {
    val initials = remember(title) { coverInitials(title) }
    if (compact) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                text = initials,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        return
    }
    val breakableTitle = remember(title) {
        title.take(60).replace("-", "-\u200B").replace("_", "_\u200B")
    }
    Layout(
        content = {
            Text(
                text = initials,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = breakableTitle,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge.copy(hyphens = Hyphens.None),
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(Dimens.s),
            )
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val narrow = constraints.maxWidth < 80.dp.roundToPx()
        val chosenIdx = if (narrow) 0 else 1
        val chosen = measurables[chosenIdx].measure(constraints.copy(minWidth = 0, minHeight = 0))
        if (isLookingAhead) {
            measurables[1 - chosenIdx].measure(androidx.compose.ui.unit.Constraints.fixed(0, 0))
        }
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        layout(w, h) {
            chosen.placeRelative((w - chosen.width) / 2, (h - chosen.height) / 2)
        }
    }
}

/** "Smoke Test Book" -> "ST": first letters of the first two words. */
internal fun coverInitials(title: String): String {
    val words = title.split(' ', '-', '_', '.', ':', ',').filter { w -> w.firstOrNull()?.isLetterOrDigit() == true }
    val initials = words.take(2).joinToString("") { it.substring(0, Character.charCount(it.codePointAt(0))).uppercase() }
    return initials.ifEmpty { title.trim().take(1).uppercase() }
}

data class CoverBadge(val icon: ImageVector?, val text: String?, val description: String)

/** Unified work-type icon matching Library (Manga, Book/Novel, Audio, PDF). */
fun workTypeIcon(
    isManga: Boolean = false,
    isAudio: Boolean = false,
    format: String? = null,
    contentType: String? = null,
): ImageVector = when {
    isAudio || format.equals("AUDIO", ignoreCase = true) || contentType.equals("AUDIO", ignoreCase = true) ->
        Icons.Filled.Headphones
    format.equals("PDF", ignoreCase = true) ->
        Icons.Outlined.PictureAsPdf
    isManga || contentType.equals("MANGA", ignoreCase = true) || format?.uppercase() in setOf("CBZ", "CBR", "CB7", "CBT", "FOLDER") ->
        ActionIcons.Manga
    else ->
        ActionIcons.Book
}

@Composable
fun workTypeDescription(isManga: Boolean, isAudio: Boolean, format: String?): String =
    when (workTypeIcon(isManga, isAudio, format)) {
        Icons.Filled.Headphones -> androidx.compose.ui.res.stringResource(app.yomu.core.ui.R.string.history_filter_audio)
        Icons.Outlined.PictureAsPdf -> "PDF"
        ActionIcons.Manga -> androidx.compose.ui.res.stringResource(app.yomu.core.ui.R.string.history_filter_manga)
        else -> androidx.compose.ui.res.stringResource(app.yomu.core.ui.R.string.trash_kind_book)
    }

/** Small circular accent badge matching Library's cover type icon (Manga / Book / Audio / PDF). */
@Composable
fun CoverTypeBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val tint = yomuAccentContentColor()
    Box(
        modifier = modifier
            .clearAndSetSemantics {}
            .background(yomuAccentContainerColor(), CircleShape)
            .padding(if (compact) 3.dp else 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(if (compact) 11.dp else 14.dp), tint = tint)
    }
}

@Composable
fun CoverBadgeLabel(badge: CoverBadge, modifier: Modifier = Modifier) {
    val tint = yomuAccentContentColor()
    val iconOnly = badge.text == null
    FlowRow(
        modifier = modifier
            .clearAndSetSemantics {}
            .background(yomuAccentContainerColor(), RoundedCornerShape(if (iconOnly) 50 else 36))
            .padding(horizontal = if (iconOnly) 4.dp else 5.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        badge.icon?.let {
            Icon(it, null, Modifier.size(if (iconOnly) 15.dp else 13.dp), tint = tint)
        }
        badge.text?.let {
            Text(
                it, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp),
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 11.sp),
            )
        }
    }
}

/** Grid tile: cover, title, author, progress bar and status badge. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookGridItem(
    title: String,
    subtitle: String?,
    cover: Any?,
    progress: Float,
    modifier: Modifier = Modifier,
    badge: String? = null,
    selected: Boolean = false,
    /** Choosing several books: every cover shows a checkbox, ticked for the selected ones. */
    selectionMode: Boolean = false,
    /** The book is open in the details pane of a wide window: same outline, no checkbox. */
    highlighted: Boolean = false,
    finished: Boolean = false,
    coverModifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    /** Tapping the title opens the details; the cover still opens the book. */
    onInfoClick: (() -> Unit)? = null,
    /** TalkBack labels of the two actions ("Read", "Details"). */
    readLabel: String? = null,
    infoLabel: String? = null,
    coverBadge: CoverBadge? = null,
    onDoubleClick: (() -> Unit)? = null,
) {
    val borderWidth by animateDpAsState(
        targetValue = if (selected || highlighted) 3.dp else 0.dp,
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_MARK_MS, easing = YomuMotion.IconEase)),
        label = "book-grid-border",
    )
    val border = if (borderWidth > 0.dp) Modifier.border(borderWidth, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small) else Modifier
    val split = onInfoClick != null
    // A long press starts the selection: the cover answers the hold with a small, local shrink and returns on release.
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .clip(MaterialTheme.shapes.small)
            .then(
                if (split) Modifier else Modifier
                    .pressPulse(interaction, scaleOnPress = onLongClick != null || selectionMode, pulseShape = MaterialTheme.shapes.small)
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClickLabel = readLabel,
                        role = Role.Button,
                        onClick = onClick,
                        onDoubleClick = if (selectionMode) null else onDoubleClick,
                        onLongClick = onLongClick,
                    )
                    .semantics(mergeDescendants = true) {
                        contentDescription = listOfNotNull(title, subtitle?.takeIf { it.isNotBlank() }, badge, coverBadge?.description).joinToString(", ")
                        this.selected = selected
                    },
            )
            .padding(Dimens.xs),
    ) {
        Box(
            Modifier.fillMaxWidth().then(
                if (split) Modifier.combinedClickable(onClickLabel = readLabel, role = Role.Button, onClick = onClick, onLongClick = onLongClick).semantics {
                    contentDescription = listOfNotNull(title, subtitle?.takeIf { it.isNotBlank() }, badge, coverBadge?.description).joinToString(", ")
                    this.selected = selected
                } else Modifier,
            ),
        ) {
            CoverImage(cover, title, coverModifier.fillMaxWidth().then(border), targetSize = CoverSizes.GRID_TILE)
            if (progress > 0f && progress < 1f) {
                YomuProgressBar(
                    progress = progress,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    height = 4.dp,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                )
            }
            if (coverBadge != null) {
                CoverBadgeLabel(coverBadge, Modifier.align(Alignment.BottomEnd).padding(start = 2.dp, end = 5.dp, bottom = 8.dp))
            }
            if (badge != null) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = yomuAccentContentColor(),
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                        .background(yomuAccentContainerColor(), RoundedCornerShape(50))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            val markScale by animateFloatAsState(
                targetValue = if (selectionMode || finished) 1f else 0f,
                animationSpec = motionSpec(tween(YomuMotion.SELECTION_MARK_MS, easing = YomuMotion.IconEase)),
                label = "book-grid-mark",
            )
            if (markScale > 0.01f) {
                val checked = if (selectionMode) selected else finished
                val markTint by animateColorAsState(
                    targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
                    label = "book-grid-mark-tint",
                )
                Icon(
                    if (checked) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = markTint,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                        .graphicsLayer {
                            alpha = markScale
                            scaleX = markScale
                            scaleY = markScale
                        }
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(50)).size(22.dp),
                )
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                // Keep metadata aligned across grid rows without reserving a
                // phantom line between a short title and its author.
                .heightIn(min = 56.dp)
                .then(
                if (onInfoClick != null) {
                    Modifier.combinedClickable(onClickLabel = infoLabel, role = Role.Button, onClick = onInfoClick, onLongClick = onLongClick).semantics(mergeDescendants = true) {}
                } else {
                    Modifier
                },
            ),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** List row variant of a book card. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookListItem(
    title: String,
    subtitle: String?,
    cover: Any?,
    progress: Float,
    modifier: Modifier = Modifier,
    meta: String? = null,
    selected: Boolean = false,
    /** Choosing several books: every row shows a checkbox, ticked for the selected ones. */
    selectionMode: Boolean = false,
    /** The book is open in the details pane of a wide window. */
    highlighted: Boolean = false,
    coverModifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    /** Tapping the title opens the details; the cover still opens the book. */
    onInfoClick: (() -> Unit)? = null,
    /** TalkBack labels of the two actions ("Read", "Details"). */
    readLabel: String? = null,
    infoLabel: String? = null,
    coverBadge: CoverBadge? = null,
) {
    val bg by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            highlighted -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> Color.Transparent
        },
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "book-list-bg",
    )
    val interaction = remember { MutableInteractionSource() }
    val split = onInfoClick != null
    Row(
        modifier
            .fillMaxWidth()
            .background(bg)
            .then(
                if (split) Modifier else Modifier
                    .pressPulse(interaction, scaleOnPress = false)
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClickLabel = readLabel,
                        role = Role.Button,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                    .semantics(mergeDescendants = true) {
                        contentDescription = listOfNotNull(title, subtitle?.takeIf { it.isNotBlank() }, meta?.takeIf { it.isNotBlank() }, coverBadge?.description?.takeIf { it.isNotBlank() }).distinct().joinToString(", ")
                        this.selected = selected
                    },
            )
            .heightIn(min = Dimens.touch)
            .padding(horizontal = Dimens.l, vertical = Dimens.s),
        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectionMode) {
            val markTint by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
                label = "book-list-mark-tint",
            )
            Icon(
                if (selected) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                tint = markTint,
                modifier = Modifier.size(24.dp).selectionLift(selected),
            )
        }
        Box(Modifier.width(56.dp)) {
            CoverImage(
                cover,
                title,
                coverModifier.fillMaxWidth().then(
                    if (split) Modifier.combinedClickable(onClickLabel = readLabel, role = Role.Button, onClick = onClick, onLongClick = onLongClick).semantics {
                        contentDescription = listOfNotNull(title, coverBadge?.description?.takeIf { it.isNotBlank() }).joinToString(", ")
                        this.selected = selected
                    } else Modifier,
                ),
                targetSize = CoverSizes.LIST_THUMB,
                compactFallback = true,
            )
            coverBadge?.let {
                CoverBadgeLabel(it, Modifier.align(Alignment.BottomEnd).padding(3.dp))
            }
        }
        Column(
            Modifier.weight(1f).then(
                if (onInfoClick != null) {
                    Modifier.combinedClickable(onClickLabel = infoLabel, role = Role.Button, onClick = onInfoClick, onLongClick = onLongClick).semantics(mergeDescendants = true) {}
                } else {
                    Modifier
                },
            ),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            if (!meta.isNullOrBlank()) Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            if (progress > 0f) {
                YomuProgressBar(
                    progress = progress,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    height = 4.dp,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }
        trailing?.invoke()
    }
}
