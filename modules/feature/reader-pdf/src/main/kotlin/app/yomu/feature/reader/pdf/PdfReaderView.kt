package app.yomu.feature.reader.pdf

import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yomu.core.common.QuietErrors
import app.yomu.core.common.runCatchingApp
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.data.book.PdfReflow
import app.yomu.data.book.PdfReflowText
import app.yomu.domain.model.Highlight
import app.yomu.domain.model.HighlightStyle
import app.yomu.domain.model.PdfMode
import app.yomu.domain.model.TextReaderSettings
import app.yomu.domain.reader.ReaderInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import me.saket.telephoto.zoomable.DoubleClickToZoomListener
import me.saket.telephoto.zoomable.ZoomLimit
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable

/** Callbacks of the PDF engine. Rects are in root coordinates (px); [onTap] is in viewport fractions. */
interface PdfListener {
    /**
     * A tap at [x], [y] as fractions 0..1 of the reader viewport. The page converts its own gesture
     * position and only calls this for a point inside the viewport, so the zone resolver never sees pixels.
     */
    fun onTap(x: Float, y: Float) {}
    /**
     * A long press that did not land on a text glyph — a scan, a margin or an empty area of a page. [page] is the
     * physical page, [windowPosition] the anchor in window coordinates for the page menu.
     */
    fun onPageLongPress(page: Int, windowPosition: Offset) {}
    fun onSelection(selection: PdfSelection?, bounds: Rect?) {}
    fun onHighlightTap(highlight: Highlight, bounds: Rect) {}
    fun onLink(uri: String) {}
    fun onPageChanged(page: Int) {}
}

/**
 * Calls [onTap] with the fractions of a root point inside [viewport]; a point outside, or a viewport that
 * was not measured yet, is ignored instead of being clamped into a zone.
 */
@Composable
fun PdfReaderView(controller: PdfController, listener: PdfListener, textSettings: TextReaderSettings, landscape: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    DisposableEffect(controller, context) {
        val app = context.applicationContext
        val callbacks = object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) { controller.onTrimMemory(level) }
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() { controller.clearCache() }
        }
        app.registerComponentCallbacks(callbacks)
        onDispose { app.unregisterComponentCallbacks(callbacks) }
    }
    val settings = controller.settings
    val dual = !settings.reflow && settings.mode == PdfMode.DUAL && landscape
    SideEffect { controller.dualPageLayout = dual }
    // The viewport is this whole reader area: page, scroll and reflow taps are measured against it, not
    // against the activity or a single page, so margins, crop, zoom and dual pages keep the same zones.
    var viewport by remember { mutableStateOf(Rect.Zero) }
    val onTap: (Offset) -> Unit = { root ->
        val bounds = viewport
        ReaderInput.normalize(root.x, root.y, bounds.left, bounds.top, bounds.width, bounds.height)
            ?.let { listener.onTap(it.x, it.y) }
    }
    Box(modifier.fillMaxSize().onGloballyPositioned { viewport = it.boundsInRoot() }.background(if (settings.night) Color.Black else Color(0xFF2B2B2B))) {
        when {
            settings.reflow -> ReflowView(controller, listener, textSettings, onTap)
            settings.mode == PdfMode.SCROLL -> ScrollView(controller, listener, onTap)
            else -> PagedView(controller, listener, onTap, dual)
        }
    }
}

private fun maxOffsetX(s: Float, w: Float): Float = (w * (s - 1f) / 2f).coerceAtLeast(0f)

private fun maxOffsetY(s: Float, h: Float): Float = (h * (s - 1f) / 2f).coerceAtLeast(0f)

@Composable
private fun ScrollView(controller: PdfController, listener: PdfListener, onTap: (Offset) -> Unit) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = controller.page)
    var scale by rememberSaveable { mutableFloatStateOf(1f) }
    var offsetX by rememberSaveable { mutableFloatStateOf(0f) }
    var offsetY by rememberSaveable { mutableFloatStateOf(0f) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var scrollCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var flingJob by remember { mutableStateOf<Job?>(null) }
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val settingsNow by rememberUpdatedState(controller.settings)
    val reduceMotionNow by rememberUpdatedState(reduceMotion)
    val zoomReset = controller.zoomReset
    LaunchedEffect(zoomReset) {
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
    val triggerDoubleTap: (Offset) -> Unit = { pos ->
        flingJob?.cancel()
        zoomAnimJob?.cancel()
        val targetScale = if (scale > 1.05f) 1f else settingsNow.doubleTapZoom.coerceIn(1.1f, 3f)
        val w = viewportSize.width.toFloat()
        val h = viewportSize.height.toFloat()
        if (reduceMotionNow) {
            if (targetScale > 1f) {
                val oldScale = scale
                val ratio = targetScale / oldScale
                val fx = pos.x - w / 2f
                val fy = pos.y - h / 2f
                scale = targetScale
                val maxX = maxOffsetX(targetScale, w)
                offsetX = (fx - (fx - offsetX) * ratio).coerceIn(-maxX, maxX)
                val dyTotal = (fy - (fy - offsetY) * ratio) - offsetY
                applyVerticalShift(dyTotal)
            } else {
                scale = 1f
                offsetX = 0f
                offsetY = 0f
            }
        } else {
            val startScale = scale
            val startX = offsetX
            val startY = offsetY
            zoomAnimJob = scope.launch {
                if (targetScale > 1f) {
                    val fx = pos.x - w / 2f
                    val fy = pos.y - h / 2f
                    val anim = Animatable(startScale)
                    anim.animateTo(targetScale, tween(220, easing = GlassEase)) {
                        val oldScale = scale
                        val newScale = value
                        if (oldScale > 0f && newScale != oldScale) {
                            val ratio = newScale / oldScale
                            scale = newScale
                            val maxX = maxOffsetX(newScale, w)
                            offsetX = (fx - (fx - offsetX) * ratio).coerceIn(-maxX, maxX)
                            val dyTotal = (fy - (fy - offsetY) * ratio) - offsetY
                            applyVerticalShift(dyTotal)
                        }
                    }
                } else {
                    val anim = Animatable(0f)
                    anim.animateTo(1f, tween(220, easing = GlassEase)) {
                        scale = startScale + (1f - startScale) * value
                        offsetX = startX * (1f - value)
                        offsetY = startY * (1f - value)
                    }
                    scale = 1f
                    offsetX = 0f
                    offsetY = 0f
                }
            }
        }
    }
    PdfListNavigation(state, controller, listener)
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .onGloballyPositioned { scrollCoords = it }
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    flingJob?.cancel()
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
                                val newScale = (oldScale * (span / prevSpan)).coerceIn(1f, 4f)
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
            .pointerInput(controller.settings.zoomLock) {
                if (!controller.settings.zoomLock) {
                    detectTapGestures(onDoubleTap = { pos -> triggerDoubleTap(pos) })
                }
            },
    ) {
        val boxSize = IntSize(constraints.maxWidth, constraints.maxHeight)
        SideEffect {
            if (viewportSize != boxSize) viewportSize = boxSize
        }
        LaunchedEffect(controller, state, boxSize.width) {
            if (boxSize.width <= 0) return@LaunchedEffect
            snapshotFlow { state.firstVisibleItemIndex }.collectLatest { current ->
                // Prefetch nearby pages in priority order (ahead first, then previous); collectLatest cancels stale work on fast scroll.
                for (target in listOf(current + 1, current + 2, current - 1)) {
                    yield()
                    controller.prefetch(target, boxSize.width)
                }
            }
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
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(controller.pageCount, key = { it }) { index ->
                PdfPage(
                    controller = controller,
                    index = index,
                    listener = listener,
                    onTap = onTap,
                    modifier = Modifier.fillMaxWidth(),
                    renderScale = 1f,
                    initialWidthPx = boxSize.width,
                    onDoubleTap = if (!controller.settings.zoomLock) {
                        { root ->
                            scrollCoords?.takeIf { it.isAttached }?.let { box ->
                                triggerDoubleTap(root - box.positionInRoot())
                            }
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun PagedView(controller: PdfController, listener: PdfListener, onTap: (Offset) -> Unit, dual: Boolean) {
    val count = if (dual) (controller.pageCount + 1) / 2 else controller.pageCount
    val pager = androidx.compose.runtime.key(controller, dual) {
        rememberPagerState(initialPage = if (dual) controller.page / 2 else controller.page) { count }
    }
    var seeking by remember(pager) { mutableStateOf(false) }
    LaunchedEffect(controller, pager) {
        controller.pageRequests.collect { page ->
            seeking = true
            try {
                pager.scrollToPage(if (dual) page / 2 else page)
                controller.page = page
                listener.onPageChanged(page)
            } finally {
                seeking = false
            }
        }
    }
    LaunchedEffect(controller, pager) {
        snapshotFlow { pager.settledPage }.collect { settled ->
            if (!seeking) {
                val page = if (!dual) settled else controller.page.takeIf { it / 2 == settled } ?: settled * 2
                controller.page = page
                listener.onPageChanged(page)
            }
        }
    }
    val scope = rememberCoroutineScope()
    val doubleClick = remember(controller.settings.doubleTapZoom) {
        val factor = controller.settings.doubleTapZoom.coerceIn(1.1f, 3f)
        DoubleClickToZoomListener { state, centroid ->
            if ((state.zoomFraction ?: 0f) > 0.02f) state.resetZoom()
            else state.zoomBy(zoomFactor = factor, centroid = centroid)
        }
    }
    // A locked page keeps its position: swiping must not turn the page while the zoom stays as the user set it.
    val zoomReset = controller.zoomReset
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pagerViewportWidth = constraints.maxWidth
        val pagerViewportHeight = constraints.maxHeight
        LaunchedEffect(controller, pager, dual, pagerViewportWidth, pagerViewportHeight, controller.settings.fitWidth) {
            if (pagerViewportWidth <= 0) return@LaunchedEffect
            snapshotFlow { pager.currentPage }.collectLatest { slot ->
                val targets = if (dual) {
                    val base = slot * 2
                    listOf(base + 2, base + 3, base - 2, base - 1)
                } else {
                    listOf(slot + 1, slot + 2, slot - 1)
                }
                val maxW = if (dual) (pagerViewportWidth / 2).coerceAtLeast(1) else pagerViewportWidth
                val fitH = dual || !controller.settings.fitWidth
                for (target in targets) {
                    if (target !in 0 until controller.pageCount) continue
                    yield()
                    val r = controller.peekRatio(target) ?: runCatching { controller.ratio(target) }.getOrDefault(1.414f)
                    val targetW = if (fitH && pagerViewportHeight > 0) {
                        minOf(maxW, (pagerViewportHeight / r.coerceAtLeast(0.1f)).toInt().coerceAtLeast(1))
                    } else {
                        maxW
                    }
                    controller.prefetch(target, targetW)
                }
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1, userScrollEnabled = !controller.settings.zoomLock) { p ->
            // "Fit the page" gives every page a fresh zoom state: the temporary pinch and pan are dropped, and a locked
            // page opens again at the fit scale instead of keeping the scale of the page that was reset.
            val zoomState = key(zoomReset) { rememberZoomableState(zoomSpec = ZoomSpec(maximum = ZoomLimit(factor = 5f))) }
            if (controller.settings.zoomLock) {
                // The page under the finger records its zoom; every page that comes into view opens at that level.
                LaunchedEffect(zoomState) {
                    snapshotFlow { zoomState.contentTransformation.scale.scaleX }.collect { scale ->
                        if (scale > 1.01f && pager.currentPage == p) controller.lockedZoom = scale
                    }
                }
                // Also keyed on the current page: the next page may already be composed with the old zoom.
                LaunchedEffect(zoomState, p, pager.currentPage) {
                    val target = controller.lockedZoom
                    val current = zoomState.contentTransformation.scale.scaleX
                    if (target > 1.01f && current > 0.01f && current < target - 0.01f) zoomState.zoomBy(target / current)
                    else if (target <= 1.01f && current > 1.01f) zoomState.resetZoom()
                }
            }
            val zoomedIn = zoomState.contentTransformation.scale.scaleX > 1.25f
            val pageRenderScale = if (zoomedIn) 2f else 1f
            var boxCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
            val onPageDoubleTap: (Offset) -> Unit = { root ->
                boxCoords?.takeIf { it.isAttached }?.let { box ->
                    val local = root - box.positionInRoot()
                    scope.launch { doubleClick.onDoubleClick(zoomState, local) }
                }
            }
            Box(
                Modifier.fillMaxSize().onGloballyPositioned { boxCoords = it }.zoomable(
                    zoomState,
                    onClick = { pos -> boxCoords?.takeIf { it.isAttached }?.localToRoot(pos)?.let(onTap) },
                    onDoubleClick = doubleClick,
                ),
                contentAlignment = Alignment.Center,
            ) {
                if (dual) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        PdfPage(controller, p * 2, listener, onTap, Modifier.weight(1f), renderScale = pageRenderScale, initialWidthPx = pagerViewportWidth / 2, initialHeightPx = pagerViewportHeight, fitHeight = true, onDoubleTap = onPageDoubleTap)
                        if (p * 2 + 1 < controller.pageCount) {
                            PdfPage(controller, p * 2 + 1, listener, onTap, Modifier.weight(1f), renderScale = pageRenderScale, initialWidthPx = pagerViewportWidth / 2, initialHeightPx = pagerViewportHeight, fitHeight = true, onDoubleTap = onPageDoubleTap)
                        }
                    }
                } else if (controller.settings.fitWidth) {
                    Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                        PdfPage(controller, p, listener, onTap, Modifier.fillMaxWidth(), renderScale = pageRenderScale, initialWidthPx = pagerViewportWidth, initialHeightPx = pagerViewportHeight, onDoubleTap = onPageDoubleTap)
                    }
                } else {
                    PdfPage(controller, p, listener, onTap, Modifier, renderScale = pageRenderScale, initialWidthPx = pagerViewportWidth, initialHeightPx = pagerViewportHeight, fitHeight = true, onDoubleTap = onPageDoubleTap)
                }
            }
        }
    }
}

/** One rendered page with highlight, search and selection overlays. */
@Composable
private fun PdfPage(
    controller: PdfController,
    index: Int,
    listener: PdfListener,
    onTap: (Offset) -> Unit,
    modifier: Modifier,
    renderScale: Float,
    initialWidthPx: Int = 0,
    initialHeightPx: Int = 0,
    fitHeight: Boolean = false,
    onDoubleTap: ((Offset) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var ratio by remember(controller, index) { mutableFloatStateOf(controller.peekRatio(index) ?: 1.414f) }
    val predictedWidthPx = remember(initialWidthPx, initialHeightPx, fitHeight, ratio) {
        if (fitHeight && initialWidthPx > 0 && initialHeightPx > 0) {
            minOf(initialWidthPx, (initialHeightPx / ratio.coerceAtLeast(0.1f)).toInt().coerceAtLeast(1))
        } else {
            initialWidthPx
        }
    }
    var widthPx by remember(controller, index) { mutableIntStateOf(predictedWidthPx) }
    var heightPx by remember(controller, index) { mutableIntStateOf(0) }
    var bitmap by remember(controller, index) {
        mutableStateOf(
            if (predictedWidthPx > 0) controller.peekBitmap(index, (predictedWidthPx * renderScale).toInt())?.asImageBitmap() else null,
        )
    }
    var coords by remember(controller, index) { mutableStateOf<LayoutCoordinates?>(null) }
    var overlay by remember(controller, index) { mutableStateOf<List<Pair<RectF, Color>>>(emptyList()) }
    var hlRects by remember(controller, index) { mutableStateOf<List<Pair<Highlight, List<RectF>>>>(emptyList()) }
    val settings = controller.settings
    val smartNightEffect = remember(settings.night, settings.grayscale) {
        if (settings.night && !settings.grayscale) createSmartPdfNightRenderEffect() else null
    }
    val imageFilter = remember(settings.night, settings.contrast, settings.grayscale, smartNightEffect) {
        buildPdfColorFilter(
            night = settings.night,
            contrast = settings.contrast,
            grayscale = settings.grayscale,
            useSmartShader = smartNightEffect != null,
        )
    }
    val renderKey = settings.renderKey
    val isVisiblePage = index in controller.visiblePages(controller.page)
    LaunchedEffect(controller, index, renderKey.crop) { ratio = controller.ratio(index) }
    LaunchedEffect(controller, index, widthPx, renderScale, renderKey) {
        val targetW = widthPx.takeIf { it > 0 } ?: predictedWidthPx
        if (targetW > 0) {
            val scaledW = (targetW * renderScale).toInt()
            controller.peekBitmap(index, scaledW)?.let { cached ->
                bitmap = cached.asImageBitmap()
                return@LaunchedEffect
            }
            bitmap = runCatchingApp { controller.bitmap(index, scaledW, highPriority = isVisiblePage).asImageBitmap() }.getOrNull()
        }
    }
    val selection = controller.selection
    val hit = controller.currentHit
    val tts = controller.ttsMark
    LaunchedEffect(controller, index, selection, hit, tts) {
        val list = mutableListOf<Pair<RectF, Color>>()
        if (selection != null && selection.page == index) selection.rects.forEach { list += it to Color(0x553F51B5) }
        if (hit != null && hit.page == index) runCatchingApp { controller.pdf.rects(index, hit.start, hit.length) }.getOrDefault(emptyList()).forEach { list += it to Color(0x66FFB300) }
        if (tts != null && tts.first == index) runCatchingApp { controller.pdf.rects(index, tts.second, tts.third - tts.second) }.getOrDefault(emptyList()).forEach { list += it to Color(0x446750A4) }
        overlay = list
    }
    val highlights = controller.highlights
    LaunchedEffect(controller, index, highlights) {
        val pageHighlights = highlights.filter { it.locator.chapter == index && it.locator.offset != null }
        if (pageHighlights.isEmpty()) {
            hlRects = emptyList()
        } else {
            val ranges = pageHighlights.map { h ->
                val start = h.locator.offset ?: 0
                val end = h.locator.endOffset ?: (start + h.text.length)
                start to (end - start).coerceAtLeast(0)
            }
            val batched = runCatchingApp { controller.pdf.rectsBatch(index, ranges) }.getOrNull()
            hlRects = pageHighlights.mapIndexed { i, h -> h to batched?.getOrNull(i).orEmpty() }
        }
    }
    var viewRects by remember(controller, index) { mutableStateOf<List<Triple<RectF, Color, HighlightStyle?>>>(emptyList()) }
    LaunchedEffect(controller, index, overlay, hlRects, widthPx, heightPx, ratio, renderKey.crop) {
        if (widthPx <= 0) return@LaunchedEffect
        val w = widthPx.toFloat()
        val h = if (heightPx > 0) heightPx.toFloat() else w * ratio
        val out = mutableListOf<Triple<RectF, Color, HighlightStyle?>>()
        hlRects.forEach { (hl, rects) -> rects.forEach { out += Triple(controller.toView(index, it, w, h), Color(hl.color.argb).copy(alpha = 0.4f), hl.style) } }
        overlay.forEach { (r, c) -> out += Triple(controller.toView(index, r, w, h), c, null) }
        viewRects = out
    }
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val base = if (fitHeight) modifier.aspectRatio(1f / ratio, matchHeightConstraintsFirst = ratio > 1.3f) else modifier.aspectRatio(1f / ratio)
    Box(
        base
            .background(if (settings.night) Color(0xFF121212) else Color.White)
            .onGloballyPositioned {
                coords = it
                // Ignore 1–2px layout rounding jitter so predictedWidthPx matches without triggering a second PDF render.
                if (widthPx <= 0 || kotlin.math.abs(it.size.width - widthPx) > 2) widthPx = it.size.width
                heightPx = it.size.height
            }
            .pointerInput(index, onDoubleTap != null) {
                detectTapGestures(
                    onDoubleTap = if (onDoubleTap != null) {
                        { pos ->
                            coords?.takeIf { it.isAttached }?.let { coordinates ->
                                currentOnDoubleTap?.invoke(coordinates.localToRoot(pos))
                            }
                        }
                    } else {
                        null
                    },
                    onTap = { pos ->
                        scope.launch(QuietErrors) {
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val (px, py) = controller.toPage(index, pos.x, pos.y, w, h)
                            controller.links(index).firstOrNull { it.bounds.contains(px, py) }?.let { link ->
                                when {
                                    link.page != null -> controller.goTo(link.page!!)
                                    link.uri != null -> listener.onLink(link.uri!!)
                                }
                                return@launch
                            }
                            hlRects.firstOrNull { (_, rects) -> rects.any { it.contains(px, py) } }?.let { (hl, _) ->
                                val point = coords?.takeIf { it.isAttached }?.localToWindow(pos) ?: return@launch
                                listener.onHighlightTap(hl, Rect(point, point))
                                return@launch
                            }
                            if (controller.selection != null) {
                                controller.selection = null
                                listener.onSelection(null, null)
                                return@launch
                            }
                            // Only the viewport fractions go to the zone resolver: the gesture position here is
                            // local to the page, which is not the navigation area once the page is zoomed, cropped
                            // or shown beside another page. A drag or pinch never reaches this tap handler.
                            val coordinates = coords?.takeIf { it.isAttached } ?: return@launch
                            currentOnTap(coordinates.localToRoot(pos))
                        }
                    },
                )
            }
            .pointerInput(index) {
                var anchor = -1
                var pressWindow = Offset.Unspecified
                var pageMenuOpened = false
                var hitJob: Job? = null
                var dragJob: Job? = null
                var releaseJob: Job? = null
                detectDragGesturesAfterLongPress(
                    onDragStart = { pos ->
                        hitJob?.cancel()
                        dragJob?.cancel()
                        releaseJob?.cancel()
                        controller.selection = null
                        pageMenuOpened = false
                        anchor = -1
                        pressWindow = coords?.takeIf { it.isAttached }?.localToWindow(pos) ?: Offset.Unspecified
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        hitJob = scope.launch(QuietErrors) {
                            val (px, py) = controller.toPage(index, pos.x, pos.y, w, h)
                            // A miss selects nothing and opens the page menu while the finger stays down so
                            // dragging seamlessly steers the radial wheel.
                            anchor = controller.pdf.charIndexAt(index, px, py, 12f)
                            if (anchor >= 0) {
                                controller.selectWord(index, anchor)
                            } else if (pressWindow.isSpecified) {
                                pageMenuOpened = true
                                listener.onPageLongPress(index, pressWindow)
                            }
                        }
                    },
                    onDrag = { change, _ ->
                        if (pageMenuOpened) return@detectDragGesturesAfterLongPress
                        val pos = change.position
                        dragJob?.cancel()
                        dragJob = scope.launch(QuietErrors) {
                            hitJob?.join()
                            if (anchor < 0) return@launch
                            val (px, py) = controller.toPage(index, pos.x, pos.y, size.width.toFloat(), size.height.toFloat())
                            val ci = controller.pdf.charIndexAt(index, px, py, 12f)
                            if (ci >= 0) controller.select(index, minOf(anchor, ci), maxOf(anchor, ci) + 1)
                        }
                    },
                    onDragEnd = {
                        if (pageMenuOpened) return@detectDragGesturesAfterLongPress
                        releaseJob = scope.launch(QuietErrors) {
                            hitJob?.join()
                            dragJob?.join()
                            if (pageMenuOpened) return@launch
                            val sel = controller.selection
                            if (sel != null && sel.page == index) {
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                val rects = sel.rects.map { controller.toView(index, it, w, h) }
                                val coordinates = coords?.takeIf { it.isAttached } ?: return@launch
                                val union = rects.fold<RectF, RectF?>(null) { acc, r -> acc?.apply { union(r) } ?: RectF(r) } ?: RectF()
                                val start = coordinates.localToWindow(Offset(union.left, union.top))
                                val end = coordinates.localToWindow(Offset(union.right, union.bottom))
                                listener.onSelection(sel, Rect(start, end))
                            }
                        }
                    },
                    onDragCancel = {
                        hitJob?.cancel()
                        dragJob?.cancel()
                        releaseJob?.cancel()
                        pageMenuOpened = false
                        controller.selection = null
                    },
                )
            },
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bmp,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                colorFilter = imageFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .let { m -> if (smartNightEffect != null) m.graphicsLayer { renderEffect = smartNightEffect } else m },
            )
        } else {
            Text("${index + 1}", color = Color.Gray, modifier = Modifier.align(Alignment.Center))
        }
        if (viewRects.isNotEmpty()) {
            Canvas(Modifier.fillMaxSize()) {
                viewRects.forEach { (r, c, style) ->
                    when (style) {
                        HighlightStyle.UNDERLINE -> drawRect(c.copy(alpha = 0.9f), Offset(r.left, r.bottom - 3f), Size(r.width(), 3f))
                        HighlightStyle.STRIKETHROUGH -> drawRect(c.copy(alpha = 0.9f), Offset(r.left, r.centerY() - 1.5f), Size(r.width(), 3f))
                        else -> drawRect(c, Offset(r.left, r.top), Size(r.width(), r.height()))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReflowView(controller: PdfController, listener: PdfListener, s: TextReaderSettings, onTap: (Offset) -> Unit) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = controller.page)
    PdfListNavigation(state, controller, listener)
    val bg = Color(s.background)
    val fg = Color(s.foreground)
    val family = when (s.fontFamily) {
        "sans-serif", "roboto" -> FontFamily.SansSerif
        "monospace" -> FontFamily.Monospace
        else -> FontFamily.Serif
    }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().background(bg),
    ) {
        items(controller.pageCount, key = { it }) { index ->
            var pageCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
            var paragraphs by remember(index) { mutableStateOf<List<String>?>(null) }
            var rawPageText by remember(index) { mutableStateOf<String?>(null) }
            var showPage by remember(index) { mutableStateOf(false) }
            var textError by remember(index) { mutableStateOf(false) }
            val tts = controller.ttsMark
            val activeSentence = remember(tts, rawPageText, index) {
                val raw = rawPageText ?: return@remember null
                if (tts == null || tts.first != index || raw.isEmpty()) return@remember null
                val start = tts.second.coerceIn(0, raw.length)
                val end = tts.third.coerceIn(start, raw.length)
                raw.substring(start, end).trim().takeIf { it.isNotEmpty() }
            }
            val highlightBg = MaterialTheme.colorScheme.primaryContainer
            val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer
            LaunchedEffect(index) {
                try {
                    // Geometric reflow from the page's text lines; calling lines() first also warms PdfSource.texts
                    // so text() is an immediate memory hit without opening the native text page a second time.
                    val pageLines = controller.pdf.lines(index)
                    val extracted = controller.pdf.text(index).orEmpty()
                    rawPageText = extracted
                    paragraphs = if (pageLines.isEmpty()) {
                        withContext(Dispatchers.Default) { PdfReflowText.paragraphs(extracted) }
                    } else {
                        val (width, _) = controller.pdf.pageSize(index)
                        withContext(Dispatchers.Default) { PdfReflow.paragraphs(pageLines, width.toFloat()) }
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { textError = true; paragraphs = emptyList() }
            }
            Column(
                Modifier.fillMaxWidth().onGloballyPositioned { pageCoordinates = it }
                    .pointerInput(index) {
                        detectTapGestures(
                            onTap = { point ->
                                pageCoordinates?.takeIf { it.isAttached }?.localToRoot(point)?.let(onTap)
                            },
                            onLongPress = { point ->
                                pageCoordinates?.takeIf { it.isAttached }?.localToWindow(point)
                                    ?.let { listener.onPageLongPress(index, it) }
                            },
                        )
                    }
                    .padding(horizontal = s.marginHorizontal.dp, vertical = 8.dp),
            ) {
                Text("— ${index + 1} —", color = fg.copy(alpha = 0.5f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterHorizontally))
                paragraphs?.forEach { p ->
                    Text(
                        highlightReflowParagraph(p, activeSentence, highlightBg, highlightFg),
                        color = fg,
                        fontFamily = family,
                        fontSize = (16 * s.fontSizePercent / 100f).sp,
                        lineHeight = (16 * s.fontSizePercent / 100f * s.lineHeight).sp,
                        modifier = Modifier.padding(bottom = (s.paragraphSpacing * 16).dp),
                    )
                }
                if (paragraphs != null) {
                    if (paragraphs.orEmpty().isEmpty()) {
                        Text(stringResource(if (textError) R.string.pdf_reflow_text_error else R.string.pdf_reflow_no_text), color = fg.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
                        PdfPage(controller, index, listener, onTap, Modifier.fillMaxWidth(), renderScale = 1f)
                    } else {
                        YomuTextButton(onClick = { showPage = !showPage }) {
                            Text(stringResource(if (showPage) R.string.pdf_reflow_hide_page else R.string.pdf_reflow_show_page))
                        }
                        if (showPage) PdfPage(controller, index, listener, onTap, Modifier.fillMaxWidth(), renderScale = 1f)
                    }
                }
            }
        }
    }
}

/** Highlights the active TTS sentence inside a PDF reflow paragraph when present. */
internal fun highlightReflowParagraph(
    paragraph: String,
    activeSentence: String?,
    highlightBg: Color,
    highlightFg: Color,
): AnnotatedString {
    if (activeSentence.isNullOrBlank()) return AnnotatedString(paragraph)
    val direct = paragraph.indexOf(activeSentence, ignoreCase = true)
    val range: IntRange? = if (direct >= 0) {
        direct until (direct + activeSentence.length)
    } else {
        val compact = Regex("\\s+").replace(activeSentence.trim(), " ")
        val words = compact.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) null else {
            val pattern = words.joinToString("\\s+") { Regex.escape(it) }
            Regex(pattern, RegexOption.IGNORE_CASE).find(paragraph)?.range
        }
    }
    if (range == null) return AnnotatedString(paragraph)
    return buildAnnotatedString {
        append(paragraph.substring(0, range.first))
        withStyle(SpanStyle(background = highlightBg, color = highlightFg)) {
            append(paragraph.substring(range.first, range.last + 1))
        }
        append(paragraph.substring(range.last + 1))
    }
}

@Composable
private fun PdfListNavigation(state: LazyListState, controller: PdfController, listener: PdfListener) {
    LaunchedEffect(controller, state) {
        var seekAnchor: Pair<Int, Int>? = null
        var seeking = false
        fun report(page: Int) {
            controller.page = page
            listener.onPageChanged(page)
        }
        launch {
            controller.pageRequests.collect { page ->
                seeking = true
                try {
                    state.scrollToItem(page)
                    seekAnchor = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
                    report(page)
                } finally {
                    seeking = false
                }
            }
        }
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { anchor ->
            if (!seeking && anchor != seekAnchor) {
                seekAnchor = null
                val page = if (!state.canScrollForward && state.canScrollBackward) {
                    state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: anchor.first
                } else {
                    anchor.first
                }
                if (page != controller.page) report(page)
            }
        }
    }
}
