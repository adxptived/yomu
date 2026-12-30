package app.yomu.feature.reader.manga

import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Rect as AndroidRect
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import coil3.request.maxBitmapSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.domain.model.MangaBackground
import app.yomu.domain.model.MangaDirection
import app.yomu.domain.model.MangaSettings
import app.yomu.domain.model.ScaleType
import app.yomu.domain.model.StartZoomAnchor
import app.yomu.domain.model.TapZoneLayout
import app.yomu.domain.reader.ImageSize
import app.yomu.domain.reader.MangaFit
import app.yomu.domain.reader.MangaPage
import app.yomu.domain.reader.ReaderInput
import app.yomu.domain.reader.ReaderPoint
import app.yomu.domain.reader.ReaderTapAction
import app.yomu.domain.reader.WidePageRotation
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import me.saket.telephoto.ExperimentalTelephotoApi
import me.saket.telephoto.zoomable.DoubleClickToZoomListener
import me.saket.telephoto.zoomable.ZoomFocalPoint
import me.saket.telephoto.zoomable.ZoomLimit
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import java.io.File
import kotlin.math.roundToInt

interface MangaListener {
    fun onMenu() {}
    fun onPageChanged(page: Int) {}
    fun onLongPress(page: Int) {}

    /** A long press at [windowPosition] (window coordinates, for the long-press menu); by default [onLongPress]. */
    fun onLongPressAt(page: Int, windowPosition: Offset) = onLongPress(page)
    fun onChapterEdge(next: Boolean) {}
    fun onFinished() {}
    fun onBlockTap(page: Int, block: OverlayBlock) {}
}

/** Pages fetched at the same time by the preloader. */
private const val PRELOAD_PARALLEL = 3

/** Queued preloads this far behind the reading position are dropped (the reader jumped elsewhere). */
private const val PRELOAD_SLACK = 2

/** One item of the pager: an image (or a spread) or the boundary between two loaded chapters. */
internal sealed interface MangaSlot {
    /** [presentation] indexes the spreads, the split pages or the flat pages, whichever drives this layout. */
    data class Image(val presentation: Int) : MangaSlot

    /** A chapter boundary after [after]; [last] is the end of the loaded window rather than a chapter inside it. */
    data class Break(val after: Int, val nextTitle: String?, val last: Boolean) : MangaSlot
}

/**
 * Pages shown by the pager: optional previous-chapter page, the images (or their halves), but never a load between
 * the chapters of the open window — an internal chapter boundary is a slot of its own, not a reload.
 */
internal class Layout(
    val count: Int,
    val hasPrev: Boolean,
    val spreads: List<IntArray>?,
    val virtual: List<app.yomu.domain.reader.MangaPage>? = null,
    val split: app.yomu.domain.reader.PageSplit = app.yomu.domain.reader.PageSplit.OFF,
    /** Last flat page of a loaded chapter, mapped to the title of the chapter after it. */
    val breaks: Map<Int, String> = emptyMap(),
    /** Whether the end page is shown after the last page. */
    val end: Boolean = true,
) {
    val offset = if (hasPrev) 1 else 0
    private val presentations = spreads?.size ?: virtual?.size ?: count

    private val pagesOfPresentation: List<IntArray> = List(presentations) { p ->
        when {
            spreads != null -> spreads[p]
            virtual != null -> intArrayOf(virtual[p].physical)
            else -> intArrayOf(p)
        }
    }

    /**
     * The presentation after which each chapter boundary belongs. A split page has two slots for one physical page,
     * so the break follows the *last* of them; keying it to the first would show the boundary between the halves.
     */
    private val breakByPresentation: Map<Int, Int> = breaks.keys.mapNotNull { page ->
        pagesOfPresentation.indices.lastOrNull { pagesOfPresentation[it].contains(page) }?.let { it to page }
    }.toMap()

    val slots: List<MangaSlot> = buildList {
        pagesOfPresentation.forEachIndexed { p, _ ->
            add(MangaSlot.Image(p))
            breakByPresentation[p]?.let { after -> add(MangaSlot.Break(after, breaks[after], last = false)) }
        }
        if (end) add(MangaSlot.Break((count - 1).coerceAtLeast(0), null, last = true))
    }

    val total: Int get() = offset + slots.size

    private fun presentationOf(page: Int): Int = when {
        spreads != null -> spreads.indexOfFirst { page in it }.coerceAtLeast(0)
        virtual != null -> app.yomu.domain.reader.MangaPaging.virtualIndexOf(virtual, page, split)
        else -> page.coerceIn(0, (count - 1).coerceAtLeast(0))
    }

    /** The pager slot showing [page], counting the chapter boundaries before it. */
    fun slotOf(page: Int): Int {
        val target = presentationOf(page)
        return offset + target + breakByPresentation.keys.count { it < target }
    }

    /** Late header reads or rotation (single <-> dual spreads) may shift slots; anchor on [fallback] on mode switch. */
    fun remapSlot(previous: Layout, slot: Int, fallback: Int): Int {
        if (previous.hasPrev && slot == 0 && hasPrev) return 0
        // When rotating portrait <-> landscape dual-page, HorizontalPager may already clamp `slot` to `total - 1`
        // (an end Break slot) before this effect runs. Anchor directly on the controller's physical page (`fallback`).
        if ((previous.spreads == null) != (spreads == null)) {
            return slotOf(fallback)
        }
        previous.breakOf(slot)?.let { boundary ->
            val index = slots.indexOfFirst { it is MangaSlot.Break && it.after == boundary.after && it.last == boundary.last }
            if (index >= 0) return offset + index
        }
        val page = previous.pageOf(slot) ?: fallback
        val first = slotOf(page)
        val half = previous.halfOf(slot)
        return if (half != null && halfOf(first + 1) == half) first + 1 else first
    }

    /** The page shown at [slot] when it is an image slot; null for a chapter boundary. */
    fun pageOf(slot: Int): Int? {
        val s = slots.getOrNull(slot - offset) as? MangaSlot.Image ?: return null
        return pagesOfPresentation[s.presentation].first()
    }

    /** Inclusive range of flat page indices shown at [slot] when it is an image slot; null for a chapter boundary. */
    fun rangeOf(slot: Int): IntRange? {
        val s = slots.getOrNull(slot - offset) as? MangaSlot.Image ?: return null
        val group = pagesOfPresentation[s.presentation]
        return if (group.isEmpty()) null else group.first()..group.last()
    }

    fun breakOf(slot: Int): MangaSlot.Break? = slots.getOrNull(slot - offset) as? MangaSlot.Break

    fun imageOf(slot: Int): Int? = (slots.getOrNull(slot - offset) as? MangaSlot.Image)?.presentation

    /** The half shown at [slot], or null when the slot is a whole page (a portrait scan is never cut). */
    fun halfOf(slot: Int): app.yomu.domain.reader.MangaPage? {
        val p = imageOf(slot) ?: return null
        return virtual?.getOrNull(p)?.takeIf { it.split }
    }
}

/** Where a page request should move the pager, or that the reader is at a chapter edge. */
internal sealed interface SlotMove {
    data class To(val slot: Int, val animate: Boolean = true) : SlotMove
    data object ChapterEdge : SlotMove
}

/**
 * The pager's answer to a physical page request (a hardware key, a tap, the slider, a typed number).
 *
 * A turn is one *slot*, not one physical page: in split mode the first half's next step is the second half of the
 * same page, and the last page's next step is the end page rather than the next chapter. Only a request that leaves
 * page 0 backwards, with nothing before it, is a chapter edge. A jump of more than one slot is never animated.
 */
internal fun slotMoveFor(request: Int, page: Int, currentSlot: Int, layout: Layout): SlotMove {
    val last = layout.total - 1
    return when {
        request < 0 -> when {
            currentSlot > 0 -> SlotMove.To(currentSlot - 1)
            layout.hasPrev -> SlotMove.To(0)
            else -> SlotMove.ChapterEdge
        }
        request >= layout.count -> SlotMove.To((currentSlot + 1).coerceAtMost(last))
        request == page + 1 -> SlotMove.To((currentSlot + 1).coerceAtMost(last))
        request == page - 1 -> SlotMove.To((currentSlot - 1).coerceAtLeast(0))
        else -> {
            val slot = layout.slotOf(request)
            SlotMove.To(slot, animate = kotlin.math.abs(slot - currentSlot) <= 1)
        }
    }
}

/** A webtoon tap scrolls 80% of the screen. Ignore a trailing strip of the
 * preceding image when the next image already covers the centre of the viewport. */
internal fun Layout.readingSlot(first: Int, top: Int, bottom: Int, nextTop: Int, nextBottom: Int, height: Int): Int {
    if (height <= 0 || top >= 0 || bottom > height / 5) return first
    if (nextTop > height / 2 || nextBottom <= height / 2) return first
    if (pageOf(first) == null || pageOf(first + 1) == null) return first
    return first + 1
}

@Composable
fun MangaReaderView(
    controller: MangaController,
    listener: MangaListener,
    landscape: Boolean,
    hasPrevChapter: Boolean,
    hasNextChapter: Boolean,
    modifier: Modifier = Modifier,
    /** Multiplier for page-turn animations from the common reader settings. */
    animationSpeed: Float = 1f,
    /** Whether pages ahead of the current one may be fetched; the visible page is always loaded on any network. */
    preloadAllowed: () -> Boolean = { true },
    /** Opt-in vertical chapter rail for long-strip (webtoon) reading. */
    verticalChapterNavigator: Boolean = false,
    /** When reader bars are visible, hide the bottom page pill so it never sits behind the glass dock. */
    chromeVisible: Boolean = false,
) {
    val s = controller.settings
    val reduceMotion = LocalReduceMotion.current
    val context = LocalContext.current
    val metrics = context.resources.displayMetrics
    DisposableEffect(controller, context) {
        val app = context.applicationContext
        val callbacks = object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) { controller.onTrimMemory(level) }
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() { controller.tileCache.evictAll() }
        }
        app.registerComponentCallbacks(callbacks)
        onDispose { app.unregisterComponentCallbacks(callbacks) }
    }
    // Preloads the next pages, a few at a time and nearest first. Turning a page does not restart fetches in flight;
    // pages left far behind are skipped, failed ones are tried again when the reader gets near them.
    // Re-keyed on visual presentation settings so switching Paged <-> Webtoon, crop, split, scale or rotation
    // immediately pre-warms Coil / tileCache for the new mode instead of reusing stale started indices.
    LaunchedEffect(
        controller,
        s.direction,
        s.cropBorders,
        s.scale,
        s.splitPages,
        s.dualPageLandscape,
        s.rotateWidePages,
        s.webtoonSidePadding,
    ) {
        val loader = context.imageLoader
        val gate = Semaphore(PRELOAD_PARALLEL)
        val started = HashSet<Int>()
        val jobs = HashMap<Int, Job>()
        snapshotFlow { controller.page to controller.preloadAhead }.collect { (page, ahead) ->
            // Wi-Fi only: skip the speculative work entirely while metered; turning a page re-evaluates the network.
            if (!preloadAllowed()) return@collect
            // Give the visible page first dibs on sockets and bitmap decode before launching speculative prefetches.
            if (controller.peekSize(page) == null) {
                kotlinx.coroutines.withTimeoutOrNull(180L) {
                    snapshotFlow { controller.pageSizes[page] != null }.first { it }
                }
            }
            val minKeep = (page - 1).coerceAtLeast(0)
            val maxKeep = (page + ahead).coerceAtMost(controller.count - 1)
            // Cancel out-of-range preload jobs when the user scrubs or jumps far away.
            val staleKeys = jobs.keys.filter { it < minKeep || it > maxKeep + PRELOAD_SLACK }
            for (stale in staleKeys) {
                jobs.remove(stale)?.cancel()
                started.remove(stale)
            }
            val targets = buildList {
                for (i in page + 1..maxKeep) add(i)
                if (page - 1 >= 0 && ahead > 0) add(page - 1)
            }
            for (i in targets) {
                if (!started.add(i)) continue
                jobs[i] = launch {
                    val ok = gate.withPermit {
                        val now = controller.page
                        if (i < now - 1 || i > now + controller.preloadAhead + PRELOAD_SLACK) return@withPermit false
                        try {
                            val file = controller.file(i)
                            val size = controller.peekSize(i) ?: readPageSize(file)
                            controller.noteSize(i, size)
                            val settings = controller.settings
                            val rtl = settings.direction == MangaDirection.RTL
                            if (settings.direction == MangaDirection.WEBTOON) {
                                val widthPx = controller.webtoonContentWidthPx.takeIf { it > 0 }
                                    ?: (metrics.widthPixels * (1f - settings.webtoonSidePadding.coerceIn(0, 30) / 50f)).roundToInt().coerceAtLeast(1)
                                if (size != null && needsWebtoonTiling(size, settings.cropBorders)) {
                                    // Pre-decode region tiles directly into tileCache instead of decoding an unused Coil bitmap.
                                    val maxTileH = webtoonMaxTileHeight(size.width)
                                    val cacheKey = controller.tileCache.key(file, widthPx, maxTileH)
                                    val decoded = controller.tileCache.getOrDecode(cacheKey) {
                                        decodeWebtoonTiles(file, size, widthPx, MangaFit.tileRanges(size.height, maxTileH))
                                    }
                                    if (decoded != null) {
                                        true
                                    } else {
                                        val target = stripDecodeSize(size, widthPx)
                                        loader.execute(request(context, file, settings.cropBorders, target = target)) is coil3.request.SuccessResult
                                    }
                                } else {
                                    val target = size?.let { stripDecodeSize(it, widthPx) } ?: ImageSize(widthPx.coerceIn(1, 2048), 4096)
                                    loader.execute(request(context, file, settings.cropBorders, target = target)) is coil3.request.SuccessResult
                                }
                            } else {
                                val dual = controller.dualPageActive
                                val rawVw = controller.pageViewportWidthPx.takeIf { it > 0 }
                                    ?: if (dual) (metrics.widthPixels / 2).coerceAtLeast(1) else metrics.widthPixels
                                val rawVh = controller.pageViewportHeightPx.takeIf { it > 0 } ?: metrics.heightPixels
                                val splitActive = !dual && settings.splitPages != app.yomu.domain.reader.PageSplit.OFF &&
                                    size != null && MangaFit.isWide(size.width, size.height)
                                if (splitActive) {
                                    // Preload both split halves with the exact SplitPageTransformation & 2x decode size used by PageImage.
                                    val halfImage = ImageSize(size!!.width / 2, size.height)
                                    val target = MangaFit.decodeSize(halfImage.width, halfImage.height, rawVw, rawVh, settings.scale)
                                    val firstRight = settings.splitPages == app.yomu.domain.reader.PageSplit.RIGHT_TO_LEFT
                                    val firstHalf = MangaPage(i, half = if (firstRight) 1 else 0, split = true)
                                    val secondHalf = MangaPage(i, half = if (firstRight) 0 else 1, split = true)
                                    val ok1 = loader.execute(request(context, file, settings.cropBorders, half = firstHalf, target = target)) is coil3.request.SuccessResult
                                    val ok2 = loader.execute(request(context, file, settings.cropBorders, half = secondHalf, target = target)) is coil3.request.SuccessResult
                                    ok1 && ok2
                                } else {
                                    val rotation = MangaFit.widePageRotation(size?.width ?: 0, size?.height ?: 0, settings.rotateWidePages, rtl)
                                    val vw = if (rotation == WidePageRotation.NONE) rawVw else rawVh
                                    val vh = if (rotation == WidePageRotation.NONE) rawVh else rawVw
                                    val target = size?.let { MangaFit.decodeSize(it.width, it.height, vw, vh, settings.scale) }
                                    // Wait for the decoder too, so the semaphore bounds in-flight bitmaps.
                                    loader.execute(request(context, file, settings.cropBorders, rotation = rotation, target = target)) is coil3.request.SuccessResult
                                }
                            }
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // The visible page owns the retry UI.
                            false
                        }
                    }
                    if (!ok) started.remove(i)
                    jobs.remove(i)
                }
            }
        }
    }
    // Split mode cuts only wide scans. Probe only a sliding window around the current page instead of unpacking
    // hundreds of entries in solid CBR/CB7 archives at book open.
    LaunchedEffect(controller, s.splitPages, s.direction) {
        if (s.direction == MangaDirection.WEBTOON) return@LaunchedEffect
        if (s.splitPages == app.yomu.domain.reader.PageSplit.OFF) return@LaunchedEffect
        snapshotFlow { controller.page }.distinctUntilChanged().collect { current ->
            val from = (current - 3).coerceAtLeast(0)
            val to = (current + 10).coerceAtMost(controller.count - 1)
            for (i in from..to) {
                kotlinx.coroutines.yield()
                if (!controller.pageSizes.containsKey(i)) runCatching { controller.size(i) }
            }
        }
    }
    var zonesVisible by remember { mutableStateOf(false) }
    LaunchedEffect(controller.tapZonesHint) {
        if (controller.tapZonesHint > 0) {
            zonesVisible = true
            delay(3_000)
            zonesVisible = false
        }
    }
    Box(modifier.fillMaxSize().background(Color(s.background.argb))) {
        // A window already holds the neighbouring chapters: there is no page to load at the edge, only a chapter
        // boundary to show. Only a local publication keeps the external previous-chapter page.
        val session = controller.session
        val externalPrev = hasPrevChapter && session == null
        if (s.direction == MangaDirection.WEBTOON) {
            SideEffect { controller.dualPageActive = false }
            Webtoon(controller, listener, externalPrev, controller.endLeadsSomewhere(hasNextChapter), animationSpeed)
        } else {
            val useSpreads = landscape && s.dualPageLandscape && s.direction != MangaDirection.VERTICAL
            SideEffect { controller.dualPageActive = useSpreads }
            // A spread never mixes two chapters: pairing is computed per chapter and shifted to the flat index, so a
            // chapter boundary stays a boundary whatever the page counts are.
            val spreads = if (useSpreads) controller.spreadGroups(s.coverAlone) else null
            // Split pages and spreads are alternatives: a spread already divides the screen, and a half of a page
            // inside a spread would be unreadable.
            val split = if (!useSpreads) s.splitPages else app.yomu.domain.reader.PageSplit.OFF
            val virtual = if (split != app.yomu.domain.reader.PageSplit.OFF) controller.splitPages(split) else null
            val layout = Layout(
                count = controller.count,
                hasPrev = externalPrev,
                spreads = spreads,
                virtual = virtual,
                split = split,
                breaks = controller.chapterBreaks(),
            )
            Paged(controller, listener, layout, controller.endLeadsSomewhere(hasNextChapter), animationSpeed)
        }
        // Long-strip chapters can be far apart; the opt-in rail jumps straight to one of the loaded window's chapters.
        if (s.direction == MangaDirection.WEBTOON && verticalChapterNavigator) {
            val chapters = controller.session?.chapters.orEmpty()
            if (chapters.size > 1) {
                VerticalChapterNavigator(
                    chapters = chapters,
                    currentId = controller.chapter?.id,
                    onJump = { chapter -> controller.goTo(controller.globalIndex(chapter.id, 0) ?: 0) },
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
                )
            }
        }
        AnimatedVisibility(
            zonesVisible && s.tapZones != TapZoneLayout.DISABLED,
            enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(160, easing = GlassEase)),
            exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(120, easing = GlassEase)),
        ) {
            TapZonesOverlay(s.tapZones, s.zonesInvertedX, s.zonesInvertedY, rtl = s.direction == MangaDirection.RTL)
        }
        AnimatedVisibility(
            visible = s.showPageNumber && controller.count > 0 && !chromeVisible,
            enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(180, easing = GlassEase)),
            exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(120, easing = GlassEase)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val total = controller.localCount.coerceAtLeast(1)
            val range = controller.localVisibleRange
            val label = if (range.first < range.last) {
                "${range.first + 1}–${range.last + 1} / $total"
            } else {
                "${controller.localPage.coerceIn(0, total - 1) + 1} / $total"
            }
            Text(
                label,
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier.navigationBarsPadding().padding(bottom = 6.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        // The chapter being read is named on its first page: with three chapters in the pager, the page number alone
        // no longer says where the reader is.
        val chapter = controller.chapter
        if (chapter != null && controller.localPage == 0) {
            Text(
                chapter.title,
                color = Color.White,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(horizontal = 12.dp, vertical = 8.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

/** True when the end page of the pager leads to a chapter: the one after the window, or the external next chapter. */
private fun MangaController.endLeadsSomewhere(hasNextChapter: Boolean): Boolean =
    if (session != null) hasNextAfterWindow else hasNextChapter

/** Spreads per loaded chapter, shifted to flat page indexes: a spread never mixes two chapters. */
private fun MangaController.spreadGroups(coverAlone: Boolean): List<IntArray> {
    val s = session ?: return app.yomu.domain.reader.MangaPaging.spreads(count, coverAlone)
    return s.slices.flatMap { slice ->
        app.yomu.domain.reader.MangaPaging.spreads(slice.pages, coverAlone).map { group ->
            IntArray(group.size) { group[it] + slice.start }
        }
    }
}

/** Split halves per loaded chapter, shifted to flat page indexes; the width is measured on the flat page. */
private fun MangaController.splitPages(split: app.yomu.domain.reader.PageSplit): List<MangaPage> {
    val s = session ?: return app.yomu.domain.reader.MangaPaging.virtualPages(count, split, ::isWide)
    return s.slices.flatMap { slice ->
        app.yomu.domain.reader.MangaPaging.virtualPages(slice.pages, split) { local -> isWide(slice.start + local) }
            .map { it.copy(physical = it.physical + slice.start) }
    }
}

/** Text colour that stays readable on the chosen page background. */
private fun onBackground(s: MangaSettings): Color = if (s.background == MangaBackground.WHITE) Color(0xFF202020) else Color.White

internal fun request(
    context: android.content.Context,
    file: File,
    crop: Boolean,
    half: MangaPage? = null,
    rotation: WidePageRotation = WidePageRotation.NONE,
    target: ImageSize? = null,
    onError: ((Throwable) -> Unit)? = null,
): ImageRequest =
    ImageRequest.Builder(context).data(file).apply {
        // Pages are already stored as local files on disk; skip copying them a second time into Coil's cover disk cache.
        diskCachePolicy(coil3.request.CachePolicy.DISABLED)
        allowRgb565(true)
        val transforms = buildList {
            if (crop) add(CropBordersTransformation())
            if (half != null) add(SplitPageTransformation(secondHalf = half.isSecondHalf))
            if (half == null && rotation != WidePageRotation.NONE) add(RotateWideTransformation(rotation))
        }
        if (transforms.isNotEmpty()) transformations(transforms)
        // For split spreads, decode at 2x target width so SplitPageTransformation produces a full-resolution half.
        if (target != null) {
            val decodeW = if (half != null) (target.width * 2).coerceAtMost(deviceMaxBitmapDimension()) else target.width
            maxBitmapSize(Size(maxOf(4096, decodeW), maxOf(4096, target.height)))
            size(Size(decodeW, target.height))
        }
        if (onError != null) {
            listener(onError = { _, result -> onError(result.throwable) })
        }
        crossfade(false)
    }.build()

@Composable
private fun Paged(controller: MangaController, listener: MangaListener, layout: Layout, hasNext: Boolean, animationSpeed: Float) {
    val s = controller.settings
    val rtl = s.direction == MangaDirection.RTL
    val pager = rememberPagerState(initialPage = layout.slotOf(controller.page)) { layout.total }
    DisposableEffect(controller, pager) {
        controller.viewport = { MangaViewport(busy = pager.isScrollInProgress) }
        onDispose { controller.viewport = { MangaViewport() } }
    }
    val scope = rememberCoroutineScope()
    val animate by rememberUpdatedState(s.pageAnimation && !LocalReduceMotion.current)
    val speed by rememberUpdatedState(animationSpeed.coerceIn(0.25f, 3f))
    val tween = tween<Float>((320 / speed).toInt().coerceIn(60, 1_200), easing = GlassEase)
    // The effects below outlive one composition; a layout change (single pages ↔ split ↔ spreads) must be read from
    // the current one instead of the copy captured when the effect started.
    val layoutNow by rememberUpdatedState(layout)
    suspend fun go(slot: Int) = if (animate) pager.animateScrollToPage(slot, animationSpec = tween) else pager.scrollToPage(slot)
    var previousLayout by remember { mutableStateOf(layout) }
    var remapping by remember { mutableStateOf(false) }
    LaunchedEffect(layout.spreads?.map { it.toList() }, layout.virtual, layout.hasPrev, layout.breaks) {
        // A new slot can appear while a page is being preloaded; only a slot that actually moved needs a correction,
        // otherwise a page turn in flight would be snapped back to the page being left.
        remapping = true
        try {
            val target = layoutNow.remapSlot(previousLayout, pager.currentPage, controller.page)
            previousLayout = layoutNow
            if (target != pager.currentPage) pager.scrollToPage(target)
        } finally {
            remapping = false
        }
    }
    LaunchedEffect(Unit) {
        controller.pageRequests.collectLatest { target ->
            val move = slotMoveFor(target, controller.page, pager.currentPage, layoutNow)
            when (move) {
                is SlotMove.To -> if (move.animate) go(move.slot) else pager.scrollToPage(move.slot)
                SlotMove.ChapterEdge -> listener.onChapterEdge(false)
            }
        }
    }
    var endReported by remember { mutableStateOf(false) }
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.distinctUntilChanged().collect { slot ->
            if (remapping) return@collect
            // A chapter boundary is not a page: the position stays on the page that was shown before it.
            val boundary = layoutNow.breakOf(slot)
            if (boundary != null) {
                if (boundary.last && !hasNext && !endReported && controller.page >= controller.count - 2) {
                    endReported = true
                    listener.onFinished()
                }
                return@collect
            }
            endReported = false
            layoutNow.pageOf(slot)?.let { p ->
                controller.page = p
                controller.visibleRange = layoutNow.rangeOf(slot) ?: p..p
                listener.onPageChanged(p)
            }
        }
    }
    val onTap: (Offset, IntSize) -> Unit = { pos, size ->
        val point = ReaderPoint(pos.x / size.width, pos.y / size.height)
        val action = ReaderInput.action(s.tapZones, s.zonesInvertedX, s.zonesInvertedY, rtl, point)
        // A locked page is view-only: taps open the menu instead of leaving it, and the pager below does not swipe.
        when (if (s.zoomLock) ReaderTapAction.MENU else action) {
            ReaderTapAction.MENU -> listener.onMenu()
            ReaderTapAction.NEXT -> scope.launch { go((pager.currentPage + 1).coerceAtMost(layout.total - 1)) }
            ReaderTapAction.PREV -> scope.launch {
                if (pager.currentPage == 0 && !layout.hasPrev) listener.onChapterEdge(false) else go((pager.currentPage - 1).coerceAtLeast(0))
            }
        }
    }
    val content: @Composable (Int) -> Unit = { slot ->
        val boundary = layout.breakOf(slot)
        when {
            boundary != null && s.blankPageBetweenChapters && !boundary.last -> Box(
                Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { listener.onMenu() } },
            )
            boundary != null -> EdgePage(
                next = true,
                available = if (boundary.last) hasNext else true,
                title = boundary.nextTitle,
                onGo = {
                    if (boundary.last) listener.onChapterEdge(true) else scope.launch { go((slot + 1).coerceAtMost(layout.total - 1)) }
                },
                onMenu = listener::onMenu,
            )
            layout.hasPrev && slot == 0 -> EdgePage(next = false, available = true, onGo = { listener.onChapterEdge(false) }, onMenu = listener::onMenu)
            else -> {
                val i = checkNotNull(layout.imageOf(slot)) { "slot $slot is not an image" }
                val half = layout.halfOf(slot)
                val group = layout.spreads?.get(i) ?: intArrayOf(layout.virtual?.getOrNull(i)?.physical ?: i)
                when {
                    half != null -> PageImage(controller, listener, half.physical, Modifier.fillMaxSize(), onTap, half = half)
                    group.size == 2 -> {
                        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            val order = if (rtl) group.reversedArray() else group
                            order.forEach { p -> PageImage(controller, listener, p, Modifier.weight(1f).fillMaxHeight(), onTap) }
                        }
                    }
                    else -> PageImage(controller, listener, group[0], Modifier.fillMaxSize(), onTap)
                }
            }
        }
    }
    // A locked page keeps its position: swiping must not turn the page while the zoom stays as the user set it.
    val swipe = !s.zoomLock
    val snapThreshold = (0.35f * s.swipeFriction.coerceIn(0.5f, 2f)).coerceIn(0.15f, 0.75f)
    val fling = PagerDefaults.flingBehavior(state = pager, snapPositionalThreshold = snapThreshold)
    if (s.direction == MangaDirection.VERTICAL) {
        VerticalPager(
            state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1,
            userScrollEnabled = swipe, flingBehavior = fling, key = { it },
        ) { content(it) }
    } else {
        HorizontalPager(
            state = pager, modifier = Modifier.fillMaxSize(), reverseLayout = rtl, beyondViewportPageCount = 1,
            userScrollEnabled = swipe, flingBehavior = fling, key = { it },
        ) { content(it) }
    }
}

@OptIn(ExperimentalTelephotoApi::class)
@Composable
private fun PageImage(
    controller: MangaController,
    listener: MangaListener,
    index: Int,
    modifier: Modifier,
    onTap: (Offset, IntSize) -> Unit,
    half: app.yomu.domain.reader.MangaPage? = null,
) {
    val s = controller.settings
    val context = LocalContext.current
    var file by remember(controller, index) { mutableStateOf(controller.peekFile(index)) }
    var pageSize by remember(controller, index) { mutableStateOf(controller.peekSize(index)) }
    var sizeReady by remember(controller, index) { mutableStateOf(pageSize != null) }
    var error by remember(controller, index) { mutableStateOf<Throwable?>(null) }
    var attempt by remember(controller, index) { mutableIntStateOf(0) }
    LaunchedEffect(controller, index, attempt) {
        error = null
        val peeked = if (attempt == 0) controller.peekFile(index) else null
        if (peeked != null) {
            file = peeked
            if (pageSize == null) {
                val measured = controller.peekSize(index) ?: readPageSize(peeked)
                pageSize = measured
                controller.noteSize(index, measured)
            }
            sizeReady = true
            return@LaunchedEffect
        }
        loadPage(controller, index, onFile = {
            val size = controller.peekSize(index) ?: readPageSize(it)
            pageSize = size
            controller.noteSize(index, size)
            sizeReady = true
            file = it
        }, onError = { error = it })
    }
    var size by remember { mutableStateOf(IntSize(1, 1)) }
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    BoxWithConstraints(modifier.onGloballyPositioned { coords = it }, contentAlignment = Alignment.Center) {
        val boxSize = IntSize(constraints.maxWidth.coerceAtLeast(1), constraints.maxHeight.coerceAtLeast(1))
        size = boxSize
        SideEffect {
            if (boxSize.width > 1 && boxSize.height > 1) {
                controller.pageViewportWidthPx = boxSize.width
                controller.pageViewportHeightPx = boxSize.height
            }
        }
        val f = file
        when {
            error != null -> PageError(
                error,
                onBackground(s),
                onRetry = {
                    controller.invalidatePage(index)
                    file = null
                    pageSize = null
                    sizeReady = false
                    attempt++
                },
                onMenu = listener::onMenu,
            )
            f == null || !sizeReady -> ExpressiveLoadingIndicator()
            else -> {
                val rtl = s.direction == MangaDirection.RTL
                val rotation = MangaFit.widePageRotation(
                    pageSize?.width ?: 0,
                    pageSize?.height ?: 0,
                    s.rotateWidePages,
                    rtl,
                )
                // A split page is half as wide, and the decode budget follows the viewport the rotated page occupies.
                val image = pageSize?.let { if (half != null) ImageSize(it.width / 2, it.height) else it }
                val viewport = if (rotation == WidePageRotation.NONE) boxSize else IntSize(boxSize.height, boxSize.width)
                val target = image?.let { MangaFit.decodeSize(it.width, it.height, viewport.width, viewport.height, s.scale) }
                // "Fit the page" gives the page a fresh zoom state; a pinch, pan or the smart-fit zoom of the page
                // that was reset must not survive into the next view of it.
                key(controller.zoomReset) {
                val zoomable = rememberZoomableState(zoomSpec = ZoomSpec(maximum = ZoomLimit(factor = 6f)))
                val zoomState = rememberZoomableImageState(zoomable)
                if (s.zoomLock) {
                    // Keep the zoom of the page being read; a page that comes into view opens at the same level.
                    LaunchedEffect(zoomable, index) {
                        snapshotFlow { zoomable.contentTransformation.scale.scaleX }.collect { scale ->
                            if (scale > 1.01f) controller.lockedZoom = scale
                        }
                    }
                    LaunchedEffect(zoomable, index) {
                        val target = controller.lockedZoom
                        val current = zoomable.contentTransformation.scale.scaleX
                        if (target > 1.01f && current > 0.01f && current < target - 0.01f) zoomable.zoomBy(target / current)
                    }
                } else {
                    // The start zoom is applied once when the page appears. A pinch, a pan or turning the page and
                    // coming back never has the setting fight the reader's own gesture.
                    var opened by remember(index, half) { mutableStateOf(false) }
                    LaunchedEffect(zoomable, image, boxSize, s.startZoom, s.smartFit, s.startZoomAnchor) {
                        if (opened || image == null) return@LaunchedEffect
                        val smart = if (s.smartFit && s.scale == ScaleType.FIT_SCREEN) {
                            MangaFit.smartZoom(image.width, image.height, boxSize.width, boxSize.height)
                        } else {
                            1f
                        }
                        val zoom = maxOf(s.startZoom, smart).coerceIn(1f, MangaFit.MAX_SMART_ZOOM)
                        if (zoom > 1.01f) {
                            // Wait one frame so the image is laid out and the zoom has a size to work with.
                            withFrameNanos { }
                            zoomable.zoomTo(zoom, ZoomFocalPoint.viewportCenter())
                            val travel = boxSize.width * (zoom - 1f) / 2f
                            val startSign = if (rtl) -1f else 1f
                            when (s.startZoomAnchor) {
                                StartZoomAnchor.START -> zoomable.panBy(Offset(startSign * travel, 0f))
                                StartZoomAnchor.END -> zoomable.panBy(Offset(-startSign * travel, 0f))
                                StartZoomAnchor.CENTER -> Unit
                            }
                        }
                        opened = true
                    }
                }
                val filter = remember(s.brightness, s.contrast, s.grayscale, s.invert) {
                    ImageFilters.matrix(s)?.let { ColorFilter.colorMatrix(it) }
                }
                val imageModel = remember(context, f, s.cropBorders, half, rotation, target) {
                    request(context, f, s.cropBorders, half, rotation, target, onError = { error = it })
                }
                ZoomableAsyncImage(
                    model = imageModel,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    state = zoomState,
                    colorFilter = filter,
                    contentScale = when (s.scale) {
                        ScaleType.FIT_SCREEN -> ContentScale.Fit
                        ScaleType.FIT_WIDTH -> ContentScale.FillWidth
                        ScaleType.FIT_HEIGHT -> ContentScale.FillHeight
                        ScaleType.ORIGINAL -> ContentScale.None
                    },
                    onClick = { pos -> onTap(pos, size) },
                    onLongClick = { pos -> listener.onLongPressAt(index, coords?.takeIf { it.isAttached }?.localToWindow(pos) ?: pos) },
                    onDoubleClick = { state, centroid ->
                        if ((state.zoomFraction ?: 0f) > 0.02f) state.resetZoom()
                        else state.zoomBy(zoomFactor = s.doubleTapZoom.coerceIn(1.1f, 3f), centroid = centroid)
                    },
                )
                val blocks = controller.overlays[index]
                if (controller.overlayVisible && !blocks.isNullOrEmpty()) {
                    // The replacement (coordinateSystem.contentBounds) is still experimental in telephoto 0.17.
                    @Suppress("DEPRECATION")
                    val bounds = zoomState.zoomableState.transformedContentBounds
                    if (bounds.width > 0f && bounds.height > 0f) {
                        MangaTranslationOverlays(
                            blocks = blocks,
                            bounds = bounds,
                            onBlockTap = { b -> listener.onBlockTap(index, b) },
                        )
                    }
                }
                }
            }
        }
    }
}

/** Draws translated speech-bubble overlays mapped onto [bounds] (in local px) for both paged and webtoon modes. */
@Composable
private fun MangaTranslationOverlays(
    blocks: List<OverlayBlock>,
    bounds: androidx.compose.ui.geometry.Rect,
    onBlockTap: (OverlayBlock) -> Unit,
) {
    val density = LocalDensity.current
    val gapPx = with(density) { 2.dp.toPx() }
    val rects = remember(blocks, bounds, gapPx) {
        val raw = blocks.map { b ->
            val rawW = (b.right - b.left) * bounds.width
            val rawH = (b.bottom - b.top) * bounds.height
            val padX = (rawW * 0.06f).coerceAtMost(bounds.width * 0.025f)
            val padY = (rawH * 0.08f).coerceAtMost(bounds.height * 0.02f)
            val l = (bounds.left + b.left * bounds.width - padX / 2f).coerceIn(bounds.left, bounds.right)
            val t = (bounds.top + b.top * bounds.height - padY / 2f).coerceIn(bounds.top, bounds.bottom)
            val r = (bounds.left + b.right * bounds.width + padX / 2f).coerceIn(l, bounds.right)
            val bt = (bounds.top + b.bottom * bounds.height + padY / 2f).coerceIn(t, bounds.bottom)
            floatArrayOf(l, t, r, bt)
        }
        // Guarantee no two bubble boxes ever overlap and cut off each other's translated text.
        for (i in raw.indices) {
            for (j in i + 1 until raw.size) {
                val a = raw[i]
                val b = raw[j]
                val ox = minOf(a[2], b[2]) - maxOf(a[0], b[0])
                val oy = minOf(a[3], b[3]) - maxOf(a[1], b[1])
                if (ox > 0f && oy > 0f) {
                    val acx = (a[0] + a[2]) / 2f
                    val bcx = (b[0] + b[2]) / 2f
                    val acy = (a[1] + a[3]) / 2f
                    val bcy = (b[1] + b[3]) / 2f
                    if (ox <= oy) {
                        val left = if (acx <= bcx) a else b
                        val right = if (acx <= bcx) b else a
                        val mid = (left[2] + right[0]) / 2f
                        left[2] = (mid - gapPx / 2f).coerceAtLeast(left[0] + 12f)
                        right[0] = (mid + gapPx / 2f).coerceAtMost(right[2] - 12f)
                    } else {
                        val top = if (acy <= bcy) a else b
                        val bottom = if (acy <= bcy) b else a
                        val mid = (top[3] + bottom[1]) / 2f
                        top[3] = (mid - gapPx / 2f).coerceAtLeast(top[1] + 12f)
                        bottom[1] = (mid + gapPx / 2f).coerceAtMost(bottom[3] - 12f)
                    }
                }
            }
        }
        raw
    }
    Box(Modifier.fillMaxSize()) {
        blocks.forEachIndexed { idx, b ->
            val rect = rects[idx]
            val x = rect[0]
            val y = rect[1]
            val w = (rect[2] - rect[0]).coerceAtLeast(24f)
            val h = (rect[3] - rect[1]).coerceAtLeast(18f)
            val label = b.translated ?: b.original
            val fontSp = fitFont(label, w, h, density.density)
            val bg = if (b.darkBackground) Color(0xFF151519) else Color(0xFFFFFFFF)
            val fg = if (b.darkBackground) Color(0xFFF5F5F7) else Color(0xFF141418)
            with(density) {
                Surface(
                    color = bg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .offset(x.toDp(), y.toDp())
                        .size(w.toDp(), h.toDp())
                        .clickable { onBlockTap(b) },
                ) {
                    Box(Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 2.dp), contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            color = fg,
                            fontSize = fontSp.sp,
                            lineHeight = (fontSp * 1.10f).sp,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Estimates a legible font size in sp that fits [text] into a box of [w]x[h] px, accounting for aspect ratio and wrapping. */
private fun fitFont(text: String, w: Float, h: Float, density: Float): Float {
    val wDp = ((w / density) - 10f).coerceAtLeast(24f)
    val hDp = ((h / density) - 6f).coerceAtLeast(16f)
    val chars = text.length.coerceAtLeast(1)
    val longestWord = text.split(' ', '\n').maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
    // Conservative character-area estimate (width ~0.62*sp, lineHeight ~1.12*sp -> 0.70*sp^2 per char + 25% wrap slack)
    val areaBased = kotlin.math.sqrt((wDp * hDp) / (chars * 0.92f))
    val wordWidthCap = (wDp / (longestWord * if (text.length >= 4 && text == text.uppercase()) 0.76f else 0.64f)).coerceAtLeast(6.5f)
    return minOf(areaBased, wordWidthCap).coerceIn(6.5f, 16f)
}

/** Real pixel size of a page, read from its header without decoding the bitmap (accounting for EXIF rotation). */
private suspend fun readPageSize(file: File): ImageSize? = withContext(Dispatchers.IO) {
    app.yomu.data.book.readImageSizeWithExif(file)
}

/** Loads the file of page [index]; leaving the page (cancellation) is not reported as a page error. */
private suspend fun loadPage(controller: MangaController, index: Int, onFile: suspend (File) -> Unit, onError: (Throwable) -> Unit) {
    try {
        onFile(controller.file(index))
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Throwable) {
        onError(e)
    }
}

@Composable
private fun PageError(error: Throwable?, color: Color, onRetry: () -> Unit, onMenu: () -> Unit) {
    Column(
        // Keep both sides clear of the floating zoom lock, including in RTL.
        Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onMenu() } }
            .padding(horizontal = 72.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.BrokenImage, null, tint = color.copy(alpha = 0.8f), modifier = Modifier.size(48.dp))
        Text(
            stringResource(R.string.manga_page_error),
            color = color,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp),
        )
        val detail = error?.let { app.yomu.core.ui.components.errorMessage(it) }
        if (!detail.isNullOrBlank()) {
            Text(detail, color = color.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        }
        var retryTrigger by remember { mutableIntStateOf(0) }
        YomuSecondaryButton(onClick = { retryTrigger += 1; onRetry() }, modifier = Modifier.padding(top = 16.dp).heightIn(min = 48.dp)) {
            app.yomu.core.ui.components.RefreshSpinIcon(
                spinning = false,
                trigger = retryTrigger,
                tint = color,
                modifier = Modifier.padding(end = 8.dp).size(18.dp),
            )
            Text(stringResource(app.yomu.core.ui.R.string.retry), color = color)
        }
    }
}

@Composable
private fun EdgePage(next: Boolean, available: Boolean, onGo: () -> Unit, onMenu: () -> Unit, title: String? = null) {
    Column(
        Modifier.fillMaxSize().background(Color(0xFF121212)).pointerInput(Unit) { detectTapGestures { onMenu() } }.padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (next) {
            Text(
                stringResource(if (available) R.string.manga_chapter_finished else R.string.manga_no_next),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            if (!title.isNullOrBlank()) {
                Text(
                    title,
                    color = Color.LightGray,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            if (available) {
                GlassButton(onClick = onGo, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.manga_next_chapter))
                    Icon(ActionIcons.Forward, null, modifier = Modifier.padding(start = 8.dp))
                }
            } else {
                YomuSecondaryButton(onClick = onMenu, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.manga_tap_menu), color = Color.White)
                }
            }
        } else {
            YomuSecondaryButton(onClick = onGo, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(ActionIcons.Back, null, modifier = Modifier.padding(end = 8.dp))
                Text(stringResource(R.string.manga_prev_chapter), color = Color.White)
            }
        }
    }
}

private val cachedMaxBitmapDim: Int by lazy {
    // Hardware canvas maximum bitmap height on Android reflects GPU texture limits (commonly 8192–16384 px).
    runCatching {
        val maxH = Canvas().maximumBitmapHeight
        if (maxH > 0) maxH.coerceIn(MangaFit.MAX_DECODE_DIMENSION, 16_384) else 8_192
    }.getOrDefault(8_192)
}

internal fun deviceMaxBitmapDimension(): Int = cachedMaxBitmapDim

private fun stripDecodeSize(size: ImageSize, width: Int): ImageSize? =
    MangaFit.decodeSize(
        imageWidth = size.width,
        imageHeight = size.height,
        viewportWidth = (width * 1.5f).roundToInt().coerceIn(1, 2400),
        viewportHeight = 0,
        scale = ScaleType.FIT_WIDTH,
        maxDimension = deviceMaxBitmapDimension(),
    )

// Compose packs both dimensions into Constraints. Leave enough bits for the viewport width.
internal fun stripHeight(width: Int, size: ImageSize): Int {
    val limit = when {
        width < 8191 -> 32766
        width < 32767 -> 8190
        else -> 4094
    }
    return (width.toDouble() * size.height / size.width.coerceAtLeast(1)).roundToInt().coerceIn(1, limit)
}

private fun maxOffsetX(s: Float, w: Float): Float = (w * (s - 1f) / 2f).coerceAtLeast(0f)

private fun maxOffsetY(s: Float, h: Float): Float = (h * (s - 1f) / 2f).coerceAtLeast(0f)

@Composable
private fun Webtoon(controller: MangaController, listener: MangaListener, hasPrev: Boolean, hasNext: Boolean, animationSpeed: Float) {
    val s = controller.settings
    val context = LocalContext.current
    // The strip is a list of slots too: page images with a chapter boundary between the loaded chapters.
    val layout = remember(controller, hasPrev) {
        Layout(controller.count, hasPrev, spreads = null, breaks = controller.chapterBreaks())
    }
    val layoutNow by rememberUpdatedState(layout)
    val initial = remember(controller) { controller.initialViewport.also { controller.initialViewport = MangaViewport() } }
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = layout.slotOf(controller.page) + if (initial.boundary) 1 else 0,
        initialFirstVisibleItemScrollOffset = initial.offset,
    )
    var scale by rememberSaveable { mutableFloatStateOf(initial.scale) }
    var offsetX by rememberSaveable { mutableFloatStateOf(initial.panX) }
    var offsetY by rememberSaveable { mutableFloatStateOf(initial.panY) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var finishedReported by remember { mutableStateOf(false) }
    var flingJob by remember { mutableStateOf<Job?>(null) }
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    DisposableEffect(controller, state) {
        controller.viewport = {
            MangaViewport(
                state.firstVisibleItemScrollOffset, scale, offsetX, offsetY,
                boundary = layoutNow.breakOf(state.firstVisibleItemIndex) != null,
                busy = state.isScrollInProgress,
            )
        }
        onDispose { controller.viewport = { MangaViewport() } }
    }
    val initialReset = remember(controller) { controller.zoomReset }
    // "Fit the page" in the webtoon returns the strip to its normal scale and origin.
    LaunchedEffect(controller.zoomReset) {
        if (controller.zoomReset == initialReset) return@LaunchedEffect
        flingJob?.cancel()
        zoomAnimJob?.cancel()
        scale = 1f
        offsetX = 0f
        offsetY = 0f
    }
    LaunchedEffect(viewportSize) {
        if (viewportSize.width > 0 && viewportSize.height > 0) {
            val maxX = maxOffsetX(scale, viewportSize.width.toFloat())
            val maxY = maxOffsetY(scale, viewportSize.height.toFloat())
            offsetX = offsetX.coerceIn(-maxX, maxX)
            offsetY = offsetY.coerceIn(-maxY, maxY)
        }
    }
    val reduceMotion = LocalReduceMotion.current
    val animate by rememberUpdatedState(s.pageAnimation && !reduceMotion)
    val speed by rememberUpdatedState(animationSpeed.coerceIn(0.25f, 3f))
    val settingsNow by rememberUpdatedState(s)
    val reduceMotionNow by rememberUpdatedState(reduceMotion)
    fun applyVerticalShift(screenDy: Float) {
        val h = viewportSize.height.toFloat()
        val maxY = maxOffsetY(scale, h)
        var remaining = screenDy
        if (remaining < 0f && offsetY > 0f) {
            val newY = (offsetY + remaining).coerceAtLeast(0f)
            remaining -= (newY - offsetY)
            offsetY = newY
        } else if (remaining > 0f && offsetY < 0f) {
            val newY = (offsetY + remaining).coerceAtMost(0f)
            remaining -= (newY - offsetY)
            offsetY = newY
        }
        var unconsumedScreen = remaining
        if (kotlin.math.abs(remaining) > 0.01f) {
            val requestedScroll = -remaining / scale
            val consumedScroll = state.dispatchRawDelta(requestedScroll)
            unconsumedScreen = -(requestedScroll - consumedScroll) * scale
        }
        offsetY = (offsetY + unconsumedScreen).coerceIn(-maxY, maxY)
    }
    suspend fun scrollBy(px: Float) {
        if (animate) state.animateScrollBy(px, tween((300 / speed).toInt().coerceIn(60, 1_200), easing = GlassEase)) else state.scrollBy(px)
    }
    fun readingSlot(): Int {
        val info = state.layoutInfo
        val first = state.firstVisibleItemIndex
        val row = info.visibleItemsInfo.firstOrNull { it.index == first } ?: return first
        val next = info.visibleItemsInfo.firstOrNull { it.index == first + 1 } ?: return first
        val top = row.offset - info.viewportStartOffset
        val nextTop = next.offset - info.viewportStartOffset
        return layoutNow.readingSlot(first, top, top + row.size, nextTop, nextTop + next.size,
            info.viewportEndOffset - info.viewportStartOffset)
    }
    LaunchedEffect(Unit) {
        controller.pageRequests.collectLatest { target ->
            when (val move = slotMoveFor(target, controller.page, readingSlot(), layoutNow)) {
                SlotMove.ChapterEdge -> listener.onChapterEdge(false)
                is SlotMove.To -> if (animate && move.animate) state.animateScrollToItem(move.slot) else state.scrollToItem(move.slot)
            }
        }
    }
    LaunchedEffect(state) {
        var lastSlot = -1
        snapshotFlow {
            val visibleItems = state.layoutInfo.visibleItemsInfo
            val atEnd = state.canScrollBackward && !state.canScrollForward &&
                visibleItems.lastOrNull()?.index == layoutNow.total - 1
            val visiblePages = visibleItems.mapNotNull { layoutNow.pageOf(it.index) }
            val range = if (visiblePages.isNotEmpty()) visiblePages.min()..visiblePages.max() else null
            Triple(readingSlot(), atEnd, range)
        }.collect { (i, atEnd, range) ->
            val slot = i.coerceIn(0, (layoutNow.total - 1).coerceAtLeast(0))
            if (range != null && controller.visibleRange != range) {
                controller.visibleRange = range
            }
            // A chapter boundary keeps the position on the page before it.
            if (lastSlot != slot && layoutNow.breakOf(slot) == null) {
                layoutNow.pageOf(slot)?.let { p ->
                    controller.page = p
                    if (range == null) controller.visibleRange = p..p
                    listener.onPageChanged(p)
                }
            }
            lastSlot = slot
            if (atEnd && !hasNext) {
                if (!finishedReported) {
                    finishedReported = true
                    listener.onFinished()
                }
            } else if (finishedReported && !atEnd) {
                finishedReported = false
            }
        }
    }
    val filter = remember(s.brightness, s.contrast, s.grayscale, s.invert) {
        ImageFilters.matrix(s)?.let { ColorFilter.colorMatrix(it) }
    }
    val images = remember(controller) { mutableMapOf<Int, LayoutCoordinates>() }
    var stripCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    DisposableEffect(controller) {
        controller.visibleImage = { index ->
            val strip = stripCoords
            val image = images[index]
            strip != null && strip.isAttached && image != null && image.isAttached &&
                !strip.localBoundingBoxOf(image, clipBounds = true).isEmpty
        }
        onDispose { controller.visibleImage = null }
    }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .onGloballyPositioned { stripCoords = it }
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    flingJob?.cancel()
                    zoomAnimJob?.cancel()
                    var prevCount = 1
                    var prevSpan = 0f
                    var prevCentroid = down.position
                    var draggingZoomed = false
                    var longPressPassed = false
                    var downPos = down.position
                    var downTime = down.uptimeMillis
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        val locked = settingsNow.zoomLock
                        if (pressed.size != prevCount) {
                            prevSpan = 0f
                            prevCentroid = if (pressed.size == 1) pressed[0].position else Offset.Unspecified
                            downPos = pressed[0].position
                            downTime = pressed[0].uptimeMillis
                            draggingZoomed = false
                            longPressPassed = false
                            prevCount = pressed.size
                            if (pressed.size == 1) {
                                velocityTracker.resetTracking()
                                velocityTracker.addPosition(pressed[0].uptimeMillis, pressed[0].position)
                            }
                        }
                        if (pressed.size >= 2) {
                            zoomAnimJob?.cancel()
                            val centroid = (pressed[0].position + pressed[1].position) / 2f
                            val span = (pressed[0].position - pressed[1].position).getDistance()
                            if (!locked && prevSpan > 1f && span > 1f && prevCentroid.isSpecified) {
                                val oldScale = scale
                                val newScale = (oldScale * (span / prevSpan)).coerceIn(1f, 3.5f)
                                val ratio = newScale / oldScale
                                val w = viewportSize.width.toFloat()
                                val h = viewportSize.height.toFloat()
                                val fx = centroid.x - w / 2f
                                val fy = centroid.y - h / 2f
                                val pan = centroid - prevCentroid
                                scale = newScale
                                val maxX = maxOffsetX(newScale, w)
                                offsetX = (fx - (fx - offsetX) * ratio + pan.x).coerceIn(-maxX, maxX)
                                val dyTotal = (fy - (fy - offsetY) * ratio) - offsetY + pan.y
                                applyVerticalShift(dyTotal)
                                if (newScale <= 1.01f) {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                            prevSpan = span
                            prevCentroid = centroid
                            event.changes.forEach { it.consume() }
                        } else if (pressed.size == 1 && scale > 1.01f && !locked) {
                            val change = pressed[0]
                            val delta = if (prevCentroid.isSpecified) change.position - prevCentroid else Offset.Zero
                            if (!draggingZoomed && !longPressPassed) {
                                if (change.uptimeMillis - downTime >= longPressTimeout) {
                                    longPressPassed = true
                                } else if ((change.position - downPos).getDistance() > touchSlop) {
                                    draggingZoomed = true
                                    zoomAnimJob?.cancel()
                                }
                            }
                            if (draggingZoomed) {
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val maxX = maxOffsetX(scale, viewportSize.width.toFloat())
                                offsetX = (offsetX + delta.x).coerceIn(-maxX, maxX)
                                applyVerticalShift(delta.y)
                                change.consume()
                            }
                            prevCentroid = change.position
                        }
                    }
                    if (draggingZoomed && scale > 1.01f && !settingsNow.zoomLock) {
                        val vel = velocityTracker.calculateVelocity()
                        val maxVel = viewConfiguration.maximumFlingVelocity
                        val vx = vel.x.coerceIn(-maxVel, maxVel)
                        val vy = vel.y.coerceIn(-maxVel, maxVel)
                        if (kotlin.math.abs(vx) > 50f || kotlin.math.abs(vy) > 50f) {
                            val decay = exponentialDecay<Float>()
                            flingJob?.cancel()
                            flingJob = scope.launch {
                                launch {
                                    if (kotlin.math.abs(vx) > 50f) {
                                        var prev = 0f
                                        AnimationState(0f, vx).animateDecay(decay) {
                                            val dx = value - prev
                                            prev = value
                                            val maxX = maxOffsetX(scale, viewportSize.width.toFloat())
                                            val nextX = (offsetX + dx).coerceIn(-maxX, maxX)
                                            offsetX = nextX
                                            if (nextX <= -maxX || nextX >= maxX) cancelAnimation()
                                        }
                                    }
                                }
                                launch {
                                    if (kotlin.math.abs(vy) > 50f) {
                                        var prev = 0f
                                        AnimationState(0f, vy).animateDecay(decay) {
                                            val dy = value - prev
                                            prev = value
                                            applyVerticalShift(dy)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            .pointerInput(controller, s.tapZones, s.zonesInvertedX, s.zonesInvertedY, s.webtoonDoubleTapZoom, s.zoomLock) {
                stripTaps(
                    scrolling = { state.isScrollInProgress },
                    doubleTapEnabled = { !settingsNow.zoomLock && (settingsNow.webtoonDoubleTapZoom || scale > 1.01f) },
                    doubleTapSlop = android.view.ViewConfiguration.get(context).scaledDoubleTapSlop.toFloat(),
                    onTap = { pos ->
                        val point = ReaderPoint(pos.x / size.width, pos.y / size.height)
                        val currentSettings = settingsNow
                        val action = ReaderInput.action(
                            currentSettings.tapZones, currentSettings.zonesInvertedX, currentSettings.zonesInvertedY, false, point,
                        )
                        // Locked, the strip only scrolls: a tap opens the menu instead of jumping a screen.
                        when (if (currentSettings.zoomLock) ReaderTapAction.MENU else action) {
                            ReaderTapAction.MENU -> listener.onMenu()
                            ReaderTapAction.NEXT -> scope.launch { scrollBy(size.height * 0.8f) }
                            ReaderTapAction.PREV -> scope.launch { scrollBy(-size.height * 0.8f) }
                        }
                    },
                    // Without a double-tap handler single taps fire at once; zoomed in, a double tap always zooms back out.
                    onDoubleTap = { pos ->
                        flingJob?.cancel()
                        zoomAnimJob?.cancel()
                        val targetScale = if (scale > 1.01f) 1f else settingsNow.doubleTapZoom.coerceIn(1.1f, 3f)
                        val w = viewportSize.width.toFloat()
                        val h = viewportSize.height.toFloat()
                        val focus = pos - Offset(w / 2f, h / 2f)
                        fun zoomTo(next: Float) {
                            val desired = stripZoomOffset(focus, Offset(offsetX, offsetY), scale, next)
                            scale = next
                            val maxX = maxOffsetX(next, w)
                            offsetX = desired.x.coerceIn(-maxX, maxX)
                            // The strip scrolls to preserve the focus, including when returning to 1×.
                            applyVerticalShift(desired.y - offsetY)
                        }
                        if (reduceMotionNow) {
                            zoomTo(targetScale)
                        } else {
                            zoomAnimJob = scope.launch {
                                Animatable(scale).animateTo(targetScale, tween((220 / speed).toInt(), easing = GlassEase)) {
                                    zoomTo(value)
                                }
                            }
                        }
                    },
                    onLongPress = { pos ->
                        val strip = stripCoords?.takeIf { it.isAttached }
                        if (strip != null) {
                            val page = stripPageAt(pos, images.keys) { index ->
                                images[index]?.takeIf { it.isAttached }?.let { strip.localBoundingBoxOf(it, clipBounds = true) }
                            }
                            if (page != null) listener.onLongPressAt(page, strip.localToWindow(pos))
                        }
                    },
                )
            },
    ) {
        val boxSize = IntSize(constraints.maxWidth, constraints.maxHeight)
        val sidePadding = maxWidth * (s.webtoonSidePadding.coerceIn(0, 30) / 100f)
        val stripDensity = LocalDensity.current
        val stripContentWidthPx = with(stripDensity) { (maxWidth.roundToPx() - 2 * sidePadding.roundToPx()).coerceAtLeast(1) }
        SideEffect {
            if (viewportSize != boxSize) viewportSize = boxSize
            if (stripContentWidthPx > 1) controller.webtoonContentWidthPx = stripContentWidthPx
        }
        LazyColumn(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                },
            contentPadding = PaddingValues(horizontal = sidePadding),
            verticalArrangement = Arrangement.spacedBy(if (s.webtoonGaps) 10.dp else 0.dp),
        ) {
            items(layout.total, key = { it }) { slot ->
                val boundary = layout.breakOf(slot)
                val index = layout.pageOf(slot)
                when {
                    hasPrev && slot == 0 -> Box(Modifier.fillMaxWidth().heightIn(min = 240.dp)) {
                        EdgePage(false, true, { listener.onChapterEdge(false) }, listener::onMenu)
                    }
                    boundary != null -> Box(Modifier.fillMaxWidth().heightIn(min = 144.dp)) {
                        EdgePage(
                            next = true,
                            available = if (boundary.last) hasNext else true,
                            title = boundary.nextTitle,
                            onGo = {
                                if (boundary.last) listener.onChapterEdge(true)
                                else scope.launch {
                                    val next = (slot + 1).coerceAtMost(layout.total - 1)
                                    if (animate) state.animateScrollToItem(next) else state.scrollToItem(next)
                                }
                            },
                            onMenu = listener::onMenu,
                        )
                    }
                    index != null -> {
                        var file by remember(controller, index) { mutableStateOf(controller.peekFile(index)) }
                        var sizeReady by remember(controller, index) { mutableStateOf(controller.peekSize(index) != null) }
                        var error by remember(controller, index) { mutableStateOf<Throwable?>(null) }
                        var attempt by remember(controller, index) { mutableIntStateOf(0) }
                        LaunchedEffect(controller, index, attempt) {
                            error = null
                            val peeked = if (attempt == 0) controller.peekFile(index) else null
                            if (peeked != null) {
                                file = peeked
                                if (controller.pageSizes[index] == null) {
                                    controller.noteSize(index, controller.peekSize(index) ?: readPageSize(peeked))
                                }
                                sizeReady = true
                                return@LaunchedEffect
                            }
                            loadPage(controller, index, onFile = {
                                if (controller.pageSizes[index] == null) {
                                    controller.noteSize(index, controller.peekSize(index) ?: readPageSize(it))
                                }
                                sizeReady = true
                                file = it
                            }, onError = { error = it })
                        }
                        val f = file
                        val pageSize = controller.pageSizes[index] ?: controller.peekSize(index)
                        val density = LocalDensity.current
                        val widthPx = stripContentWidthPx
                        // Keep the same bounds through loading, decoding, failure, retry and recycling.
                        val pageModifier = if (pageSize != null) {
                            Modifier.fillMaxWidth().height(with(density) { stripHeight(widthPx, pageSize).toDp() })
                        } else {
                            Modifier.fillMaxWidth().heightIn(min = 400.dp)
                        }
                        if (error != null) {
                            Box(pageModifier, contentAlignment = Alignment.Center) {
                                PageError(
                                    error,
                                    onBackground(s),
                                    onRetry = {
                                        controller.invalidatePage(index)
                                        file = null
                                        sizeReady = false
                                        attempt++
                                    },
                                    onMenu = listener::onMenu,
                                )
                            }
                        } else if (f == null || !sizeReady) {
                            Box(pageModifier, contentAlignment = Alignment.Center) {
                                ExpressiveLoadingIndicator()
                            }
                        } else {
                            val needsTiling = pageSize != null && needsWebtoonTiling(pageSize, s.cropBorders)
                            var coordinates by remember(index) { mutableStateOf<LayoutCoordinates?>(null) }
                            var loaded by remember(f, pageSize, widthPx, s.cropBorders) { mutableStateOf(false) }
                            DisposableEffect(images, index, loaded, coordinates) {
                                if (loaded) coordinates?.let { images[index] = it }
                                onDispose { images.remove(index) }
                            }
                            Box(pageModifier.onGloballyPositioned { coordinates = it }) {
                                if (needsTiling) {
                                    TiledWebtoonImage(
                                        context = context,
                                        tileCache = controller.tileCache,
                                        file = f,
                                        pageSize = pageSize!!,
                                        widthPx = widthPx,
                                        maxTileHeight = webtoonMaxTileHeight(pageSize.width),
                                        colorFilter = filter,
                                        modifier = Modifier.fillMaxSize(),
                                        onLoaded = { loaded = true },
                                        onError = { error = it },
                                    )
                                } else {
                                    val model = remember(context, f, pageSize, widthPx, s.cropBorders) {
                                        val target = pageSize?.let { stripDecodeSize(it, widthPx) } ?: ImageSize(widthPx.coerceIn(1, 2048), 4096)
                                        request(context, f, s.cropBorders, target = target)
                                    }
                                    AsyncImage(
                                        model = model,
                                        contentDescription = null,
                                        contentScale = if (pageSize == null) ContentScale.FillWidth else ContentScale.Fit,
                                        colorFilter = filter,
                                        modifier = Modifier.fillMaxSize(),
                                        onSuccess = { loaded = true },
                                        onError = { error = it.result.throwable },
                                    )
                                }
                                val blocks = controller.overlays[index]
                                val boxSizePx = coordinates?.size
                                if (controller.overlayVisible && !blocks.isNullOrEmpty() && boxSizePx != null && boxSizePx.width > 0 && boxSizePx.height > 0) {
                                    MangaTranslationOverlays(
                                        blocks = blocks,
                                        bounds = androidx.compose.ui.geometry.Rect(0f, 0f, boxSizePx.width.toFloat(), boxSizePx.height.toFloat()),
                                        onBlockTap = { b -> listener.onBlockTap(index, b) },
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

/** Short number shown on a rail marker, taken from the chapter title (a dot when it has none). */
private fun chapterMarker(title: String): String = Regex("\\d+").findAll(title).lastOrNull()?.value ?: "•"

internal fun needsWebtoonTiling(pageSize: ImageSize, cropBorders: Boolean): Boolean =
    !cropBorders && (pageSize.height > deviceMaxBitmapDimension() ||
        pageSize.width.toLong() * pageSize.height > MangaFit.MAX_DECODE_PIXELS)

internal fun webtoonMaxTileHeight(imageWidth: Int): Int =
    minOf(deviceMaxBitmapDimension(), (MangaFit.MAX_DECODE_PIXELS / imageWidth.coerceAtLeast(1)).coerceAtLeast(2048))

private suspend fun decodeWebtoonTiles(
    file: File,
    pageSize: ImageSize,
    widthPx: Int,
    ranges: List<IntRange>,
): List<Bitmap>? = withContext(Dispatchers.IO) {
    runCatching {
        // BitmapRegionDecoder uses raw unrotated coordinates; fall back to AsyncImage if EXIF rotation is present.
        val orientation = runCatching {
            android.media.ExifInterface(file.path)
                .getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)
        if (orientation != android.media.ExifInterface.ORIENTATION_NORMAL &&
            orientation != android.media.ExifInterface.ORIENTATION_UNDEFINED
        ) {
            return@runCatching null
        }
        val decoder = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(file.absolutePath)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(file.absolutePath, false)
        }
        val bitmaps = ArrayList<Bitmap>(ranges.size)
        try {
            val targetW = (widthPx * 1.5f).roundToInt().coerceAtLeast(1)
            var sample = 1
            while (pageSize.width / (sample * 2) >= targetW) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            for (band in ranges) {
                val rect = AndroidRect(0, band.first, pageSize.width, band.last + 1)
                val bmp = decoder.decodeRegion(rect, opts) ?: throw IllegalStateException("Region decode returned null")
                bitmaps += bmp
            }
            bitmaps
        } catch (t: Throwable) {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            throw t
        } finally {
            decoder.recycle()
        }
    }.getOrNull()
}

/**
 * Decodes a tall webtoon page (> GPU max texture height or > 12 MP) as vertical tiles via [BitmapRegionDecoder]
 * so the horizontal width stays sharp without exceeding GL_MAX_TEXTURE_SIZE. Falls back to [AsyncImage] if the
 * file format does not support region decoding.
 */
@Composable
private fun TiledWebtoonImage(
    context: android.content.Context,
    tileCache: WebtoonTileCache,
    file: File,
    pageSize: ImageSize,
    widthPx: Int,
    maxTileHeight: Int,
    colorFilter: androidx.compose.ui.graphics.ColorFilter?,
    modifier: Modifier,
    onLoaded: () -> Unit,
    onError: (Throwable) -> Unit,
) {
    val ranges = remember(pageSize.height, maxTileHeight) { MangaFit.tileRanges(pageSize.height, maxTileHeight) }
    val cacheKey = remember(file, widthPx, maxTileHeight) { tileCache.key(file, widthPx, maxTileHeight) }
    var tiles by remember(cacheKey) { mutableStateOf(tileCache.get(cacheKey)) }
    var fallback by remember(cacheKey) { mutableStateOf(false) }

    LaunchedEffect(cacheKey, ranges) {
        fallback = false
        val decoded = tileCache.getOrDecode(cacheKey) {
            decodeWebtoonTiles(file, pageSize, widthPx, ranges)
        }
        if (decoded != null) {
            tiles = decoded
            onLoaded()
        } else {
            fallback = true
        }
    }

    if (fallback) {
        val model = remember(context, file, pageSize, widthPx) {
            val target = stripDecodeSize(pageSize, widthPx) ?: ImageSize(widthPx.coerceIn(1, 2048), 4096)
            request(context, file, crop = false, target = target)
        }
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = colorFilter,
            modifier = modifier,
            onSuccess = { onLoaded() },
            onError = { onError(it.result.throwable) },
        )
        return
    }

    val loadedTiles = tiles
    if (loadedTiles == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            ExpressiveLoadingIndicator()
        }
    } else {
        Column(modifier) {
            loadedTiles.forEachIndexed { idx, bmp ->
                val band = ranges[idx]
                val weight = (band.last - band.first + 1).toFloat().coerceAtLeast(1f)
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxWidth().weight(weight),
                )
            }
        }
    }
}

/** A slim vertical chapter rail for long strips: one 48dp target per chapter of the currently loaded window. */
@Composable
private fun VerticalChapterNavigator(
    chapters: List<MangaChapter>,
    currentId: Long?,
    onJump: (MangaChapter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())
            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        chapters.forEach { chapter ->
            val current = chapter.id == currentId
            val label = stringResource(R.string.mr_chapter_navigator_jump, chapter.title)
            Box(
                Modifier.size(48.dp)
                    .background(
                        if (current) MaterialTheme.colorScheme.primary.copy(alpha = 0.9f) else Color.Transparent,
                        RoundedCornerShape(24.dp),
                    )
                    .clickable(role = Role.Button) { onJump(chapter) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Text(chapterMarker(chapter.title), color = Color.White, fontSize = 12.sp)
            }
        }
    }
}

/** Only decoded images participate. Bounds include the strip transform and viewport clipping. */
internal inline fun stripPageAt(position: Offset, pages: Iterable<Int>, bounds: (Int) -> Rect?): Int? =
    pages.firstOrNull { bounds(it)?.contains(position) == true }

internal fun stripZoomOffset(focus: Offset, pan: Offset, scale: Float, next: Float): Offset =
    focus - (focus - pan) * (next / scale)

internal fun stripTapPair(
    elapsed: Long,
    minimum: Long,
    timeout: Long,
    displacement: Offset,
    slop: Float,
): Boolean = elapsed in minimum..timeout && displacement.getDistance() <= slop

/** Observe before LazyColumn consumes the down which brakes its fling. Never claim a drag. */
private suspend fun PointerInputScope.stripTaps(
    scrolling: () -> Boolean,
    doubleTapEnabled: () -> Boolean,
    doubleTapSlop: Float,
    onTap: (Offset) -> Unit,
    onDoubleTap: (Offset) -> Unit,
    onLongPress: (Offset) -> Unit,
) = kotlinx.coroutines.coroutineScope {
    val tracing = android.util.Log.isLoggable("YomuStrip", android.util.Log.DEBUG)
    fun trace(pass: PointerEventPass, change: androidx.compose.ui.input.pointer.PointerInputChange) {
        if (tracing) android.util.Log.d(
            "YomuStrip",
            "$pass down=${change.pressed} t=${change.uptimeMillis} consumed=${change.isConsumed} scroll=${scrolling()}",
        )
    }
    var pending: Job? = null
    var lastUp = 0L
    var lastPoint = Offset.Zero
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val braking = scrolling()
        if (tracing) {
            trace(PointerEventPass.Initial, down)
            trace(PointerEventPass.Main, awaitPointerEvent(PointerEventPass.Main).changes.first())
            trace(PointerEventPass.Final, awaitPointerEvent(PointerEventPass.Final).changes.first())
        }
        val pair = pending?.isActive == true && stripTapPair(
            down.uptimeMillis - lastUp, viewConfiguration.doubleTapMinTimeMillis,
            viewConfiguration.doubleTapTimeoutMillis, down.position - lastPoint, doubleTapSlop,
        )
        pending?.cancel()
        pending = null
        val completed = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.singleOrNull() ?: return@withTimeoutOrNull false
                if (change.id != down.id || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    return@withTimeoutOrNull false
                }
                if (!change.pressed) {
                    // CANCEL is already consumed in Initial, even when this tap braked a fling.
                    if (change.isConsumed || !change.changedToUpIgnoreConsumed()) return@withTimeoutOrNull false
                    if (tracing) {
                        trace(PointerEventPass.Initial, change)
                        trace(PointerEventPass.Main, awaitPointerEvent(PointerEventPass.Main).changes.first())
                    }
                    val up = awaitPointerEvent(PointerEventPass.Final).changes.singleOrNull()
                        ?: return@withTimeoutOrNull false
                    trace(PointerEventPass.Final, up)
                    if (up.isConsumed && !braking) return@withTimeoutOrNull false
                    lastUp = up.uptimeMillis
                    break
                }
            }
            true
        }
        when {
            completed == null -> onLongPress(down.position)
            !completed -> Unit
            !doubleTapEnabled() -> if (!braking) onTap(down.position)
            pair -> onDoubleTap(down.position)
            else -> {
                lastPoint = down.position
                val timeout = viewConfiguration.doubleTapTimeoutMillis
                pending = launch {
                    delay(timeout)
                    if (!braking) onTap(down.position)
                }
            }
        }
    }
}
