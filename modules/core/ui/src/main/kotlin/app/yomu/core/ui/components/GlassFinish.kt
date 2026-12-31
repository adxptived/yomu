package app.yomu.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.Accent
import app.yomu.core.ui.theme.LocalThemeConfig
import app.yomu.core.ui.theme.darkAccentLens
import app.yomu.core.ui.theme.hueSaturation
import app.yomu.core.ui.theme.isDarkScheme
import app.yomu.core.ui.theme.onWhite
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/** Material only. Existing shapes, shadows, input and layout belong to the control. */
enum class GlassFinishRole(
    val blur: Dp,
    private val darkTint: Float,
    private val amoledTint: Float,
    private val lightTint: Float,
    internal val upperRim: Float,
    internal val lowerRim: Float,
    internal val lift: Float,
) {
    Search(18.dp, 0.82f, 0.82f, 0.84f, upperRim = 0.11f, lowerRim = 0.07f, lift = 0.035f),
    Tool(18.dp, 0.80f, 0.80f, 0.84f, upperRim = 0.13f, lowerRim = 0.16f, lift = 0.025f),
    TopBar(17.dp, 0.82f, 0.80f, 0.88f, upperRim = 0f, lowerRim = 0f, lift = 0f),
    Dock(28.dp, 0.82f, 0.80f, 0.86f, upperRim = 0.10f, lowerRim = 0.21f, lift = 0.025f),
    Menu(22.dp, 0.86f, 0.86f, 0.92f, upperRim = 0.17f, lowerRim = 0.24f, lift = 0.022f);

    internal fun tint(base: Color, dark: Boolean, page: Color): Color {
        // Black backgrounds leave more contrast headroom for the blurred content.
        val alpha = when {
            !dark -> lightTint
            page == Color.Black -> amoledTint
            else -> darkTint
        }
        return base.copy(alpha = alpha)
    }

    internal fun base(page: Color, surface: Color, dark: Boolean): Color = when {
        !dark -> surface
        this == TopBar -> page
        this == Menu -> lerp(page, surface, if (page == Color.Black) 0.91f else 0.48f)
        this == Search && page == Color.Black -> Color.White.copy(alpha = 0.045f).compositeOver(surface)
        this == Tool || this == Dock -> if (page == Color.Black) {
            Color.White.copy(alpha = 0.055f).compositeOver(surface)
        } else {
            lerp(page, surface, 0.76f)
        }
        else -> surface
    }
}

/** A page of the opposite brightness can wash out translucent controls.
 * Resolve the backing into the tint so joined and separate glass sample it exactly once. */
val LocalGlassBacking = androidx.compose.runtime.compositionLocalOf { Color.Transparent }

@Composable
internal fun GlassFinishRole.surfaceTint(base: Color, dark: Boolean, page: Color, backdrop: GlassBackdrop): Color {
    val tint = when {
        backdrop == GlassBackdrop.Solid -> return base
        backdrop == GlassBackdrop.AlreadyBlurred && (this == GlassFinishRole.Tool || this == GlassFinishRole.Search) ->
            base.onBlurredBar(dark)
        else -> tint(base, dark, page)
    }
    val backing = LocalGlassBacking.current
    return if (backing.alpha == 0f) tint else tint.compositeOver(backing)
}

sealed interface GlassBackdrop {
    data class Capture(val state: HazeState, val untinted: Boolean = false) : GlassBackdrop
    data object AlreadyBlurred : GlassBackdrop
    data object Solid : GlassBackdrop
}

@Composable
fun Modifier.glassFinishedPress(
    interaction: MutableInteractionSource,
    role: GlassFinishRole,
    backdrop: GlassBackdrop = GlassBackdrop.Solid,
    tintOverlay: Color = Color.Transparent,
    rimTint: Color = Color.Transparent,
    underlay: Modifier = Modifier,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val base = tintOverlay.compositeOver(role.base(scheme.background, scheme.surfaceContainerHigh, dark))
    val fill = role.surfaceTint(base, dark, scheme.background, backdrop)
    return glassControlPress(
        interaction, fill, underlay.glassFinish(role, CircleShape, backdrop, tintOverlay, rimTint),
    )
}

/** Applies the material without blurring the control or capturing a second time on top of a blurred toolbar. */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun Modifier.glassFinish(
    role: GlassFinishRole,
    shape: Shape,
    backdrop: GlassBackdrop = GlassBackdrop.Solid,
    tintOverlay: Color = Color.Transparent,
    rimTint: Color = Color.Transparent,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val neutral = role.base(scheme.background, scheme.surfaceContainerHigh, dark)
    val base = if (tintOverlay == Color.Transparent) neutral else tintOverlay.compositeOver(neutral)
    val tint = role.surfaceTint(base, dark, scheme.background, backdrop)
    val tail = if (role == GlassFinishRole.TopBar) {
        // Fade only the bottom margin. A percentage mask reaches into the last
        // row of a tall catalog header, especially with larger system text.
        val edge = with(LocalDensity.current) { 12.dp.toPx() }
        remember(edge) {
            object : ShaderBrush() {
                override fun createShader(size: Size) = LinearGradientShader(
                    from = Offset(0f, (size.height - edge).coerceAtLeast(0f)),
                    to = Offset(0f, size.height.coerceAtLeast(1f)),
                    colors = listOf(Color.Black, Color.Black.copy(alpha = 0.65f), Color.Transparent),
                )
            }
        }
    } else null
    val insideSheet = LocalInsideSheet.current
    val fill = when (backdrop) {
        is GlassBackdrop.Capture -> Modifier.hazeEffect(backdrop.state) {
            // Inside a translucent YomuSheet, an opaque backgroundColor erases the sheet's frosted window blur.
            backgroundColor = if (insideSheet && role == GlassFinishRole.TopBar) Color.Transparent else scheme.background
            blurRadius = role.blur
            inputScale = HazeInputScale.Auto
            if (HazeDefaults.blurEnabled()) mask = tail
            tints = if (backdrop.untinted) emptyList() else listOf(HazeTint(tint))
            fallbackTint = HazeTint(when {
                insideSheet && role == GlassFinishRole.TopBar -> Color.Transparent
                role == GlassFinishRole.TopBar && backdrop.untinted -> base.copy(alpha = 0.22f)
                else -> base
            })
            noiseFactor = 0f
        }
        GlassBackdrop.AlreadyBlurred -> Modifier.background(tint)
        GlassBackdrop.Solid -> Modifier.background(base)
    }
    val material = if (shape == RectangleShape) then(fill) else clip(shape).then(fill)
    return if (role == GlassFinishRole.TopBar) material else material.glassReflection(role, shape, dark, rimTint)
}

private var hazeShaderWarmed = false

/**
 * Warms Skia/OpenGL's blur shader for Haze once per process during a quiet screen (such as onboarding),
 * moving the one-time ~120-150 ms shader compile off the animated transition into the Library.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun HazeShaderWarmup() {
    if (hazeShaderWarmed || android.os.Build.VERSION.SDK_INT < 31) return
    val stage = remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(250L)
        stage.value = 1
        androidx.compose.runtime.withFrameNanos {}
        androidx.compose.runtime.withFrameNanos {}
        hazeShaderWarmed = true
        stage.value = 2
    }
    if (stage.value != 1) return
    val warmupState = rememberHazeState()
    val page = MaterialTheme.colorScheme.background
    Box(
        Modifier
            .layout { measurable, _ ->
                val placeable = measurable.measure(Constraints.fixed(4, 4))
                layout(0, 0) { placeable.place(0, 0) }
            }
            .graphicsLayer { alpha = 0.01f },
    ) {
        Box(Modifier.fillMaxSize().hazeSource(warmupState).background(page))
        Box(
            Modifier.fillMaxSize().hazeEffect(warmupState) {
                backgroundColor = page
                blurRadius = GlassFinishRole.Dock.blur
                inputScale = HazeInputScale.Auto
                tints = emptyList()
                fallbackTint = HazeTint(page)
                noiseFactor = 0f
            },
        )
    }
}

/**
 * Mounts the shared offscreen Haze layer only while any surface in [group] is actively pressed or settling,
 * avoiding a permanent ~28 MB offscreen RenderTarget while the dock is at rest.
 */
@Composable
internal fun JoinedGlassOverlay(
    group: GlassSurfaceGroup,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
) {
    if (group.isPressed.value) {
        androidx.compose.runtime.DisposableEffect(group) {
            onDispose { group.layerCoordinates = null }
        }
        androidx.compose.foundation.layout.Spacer(modifier.joinedGlass(group, backdrop))
    }
}

/** A single capture underneath both moving controls. The mask and the tint use
 * the same distance field, so the blur continues right across the join. */
@OptIn(ExperimentalHazeApi::class)
@Composable
internal fun Modifier.joinedGlass(group: GlassSurfaceGroup, backdrop: GlassBackdrop): Modifier {
    if (android.os.Build.VERSION.SDK_INT < 33) return this
    val renderer = GlassSurfaceBlend.shared
    val mask = GlassSurfaceBlend.shared
    val page = MaterialTheme.colorScheme.background
    val capture = backdrop as? GlassBackdrop.Capture
    val layer = layout { measurable, constraints ->
        // Leave room for the spring and stacked dock capsules (mini player, incognito, vertical action rail) above the nav bar.
        val padX = 64.dp.roundToPx()
        var minTop = Float.POSITIVE_INFINITY
        var maxBottom = Float.NEGATIVE_INFINITY
        for (member in group.members) {
            if (member.material?.role != GlassFinishRole.Dock) continue
            val b = member.bounds() ?: continue
            if (b.top < minTop) minTop = b.top
            if (b.bottom > maxBottom) maxBottom = b.bottom
        }
        val span = if (minTop < maxBottom) (maxBottom - minTop).toInt() else 0
        val padTop = maxOf(148.dp.roundToPx(), (span - constraints.maxHeight).coerceAtLeast(0) + 64.dp.roundToPx())
            .coerceAtMost(480.dp.roundToPx())
        val padBottom = 64.dp.roundToPx()
        val child = measurable.measure(
            Constraints.fixed(constraints.maxWidth + 2 * padX, constraints.maxHeight + padTop + padBottom),
        )
        layout(constraints.maxWidth, constraints.maxHeight) { child.place(-padX, -padTop) }
    }.onPlaced { group.layerCoordinates = it }
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            val pair = group.join(this) ?: return@drawWithContent
            val dock = pair.dockMaterial ?: return@drawWithContent
            val origin = group.layerCoordinates?.takeIf { it.isAttached }?.positionInRoot() ?: return@drawWithContent
            val canvas = drawContext.canvas.nativeCanvas
            if (!canvas.isHardwareAccelerated) return@drawWithContent
            val first = pair.primary
            val second = requireNotNull(pair.moving.material)
            val firstRadius = first.material.radius(first.rest, this, layoutDirection)
            val secondRadius = second.radius(pair.movingRest, this, layoutDirection)
            val thirdRadius = pair.extra?.let { it.material.radius(it.rest, this, layoutDirection) }
            if (capture != null) {
                drawContent()
                mask.mask(canvas, size.toRect(), pair, origin, firstRadius, secondRadius, thirdRadius)
            }
            renderer.drawMaterial(
                canvas, first.box.translate(-origin), first.rest, first.material.color.value, dock.role, dock.dark, density,
                pair.box.translate(-origin), pair.movingRest, second.color.value, first.width, pair.extra, origin,
                firstRadius = firstRadius,
                secondRadius = secondRadius,
                thirdRadius = thirdRadius,
            )
        }
    return if (capture == null) layer else layer.hazeEffect(capture.state) {
        backgroundColor = page
        blurRadius = GlassFinishRole.Dock.blur
        inputScale = HazeInputScale.Auto
        tints = emptyList()
        fallbackTint = HazeTint(page)
        noiseFactor = 0f
    }
}

@Composable
internal fun rememberGlassMaterial(
    group: GlassSurfaceGroup?,
    backdrop: GlassBackdrop,
    overlay: Color = Color.Transparent,
    shape: Shape? = null,
    liftWhenAnchored: Boolean = false,
): GlassMaterial? {
    if (group == null) return null
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val role = GlassFinishRole.Dock
    val base = overlay.compositeOver(role.base(scheme.background, scheme.surfaceContainerHigh, dark))
    val color = role.surfaceTint(base, dark, scheme.background, backdrop)
    val material = remember(group, dark, shape, liftWhenAnchored) {
        GlassMaterial(group, role, dark, shape = shape, liftWhenAnchored = liftWhenAnchored)
    }
    material.color = rememberUpdatedState(color)
    return material
}

internal fun Modifier.unjoinedGlass(material: GlassMaterial?): Modifier =
    if (material == null) this else drawWithContent {
        val pair = material.row.join(this)
        if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated || pair == null ||
            !pair.contains(material)
        ) drawContent()
    }

/**
 * Floating dock capsule (e.g. mini player) that registers in the window's Liquid Glass dock group
 * so dragging either this capsule or [FloatingNavBar] towards each other blends them seamlessly.
 */
@Composable
fun GlassDockCapsule(
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    tintOverlay: Color = Color.Transparent,
    rimTint: Color = Color.Transparent,
    pressure: () -> Float = { 0f },
    translationX: () -> Float = { 0f },
    translationY: () -> Float = { 0f },
    scaleX: () -> Float = { 1f },
    scaleY: () -> Float = { 1f },
    alpha: () -> Float = { 1f },
    moving: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val group = if (supportsGlassMaterial()) LocalGlassSurfaces.current else null
    val material = rememberGlassMaterial(
        group,
        backdrop,
        tintOverlay,
        shape = shape.takeIf { it != CircleShape },
        liftWhenAnchored = true,
    )
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val role = GlassFinishRole.Dock
    val base = if (tintOverlay == Color.Transparent) {
        role.base(scheme.background, scheme.surfaceContainerHigh, dark)
    } else {
        tintOverlay.compositeOver(role.base(scheme.background, scheme.surfaceContainerHigh, dark))
    }
    val contactTint = role.surfaceTint(base, dark, scheme.background, backdrop)
    val latestTx = rememberUpdatedState(translationX)
    val latestTy = rememberUpdatedState(translationY)
    val latestSx = rememberUpdatedState(scaleX)
    val latestSy = rememberUpdatedState(scaleY)
    val latestPressure = rememberUpdatedState(pressure)
    val pose: androidx.compose.ui.unit.Density.(Size) -> GlassPose = remember {
        { GlassPose(latestTx.value(), latestTy.value(), latestSx.value(), latestSy.value()) }
    }
    val registered = if (LocalGlassOverlayView.current === androidx.compose.ui.platform.LocalView.current) {
        modifier.glassContacts(
            moving = moving,
            glassSize = null,
            tint = contactTint,
            pose = pose,
            protectRing = false,
            material = material,
            pressure = { latestPressure.value() },
        )
    } else {
        modifier
    }
    Box(
        modifier = registered.graphicsLayer {
            this.translationX = translationX()
            this.translationY = translationY()
            this.scaleX = scaleX()
            this.scaleY = scaleY()
            this.alpha = alpha()
        },
    ) {
        androidx.compose.foundation.layout.Spacer(
            Modifier
                .matchParentSize()
                .unjoinedGlass(material)
                .glassFinish(
                    role = GlassFinishRole.Dock,
                    shape = shape,
                    backdrop = backdrop,
                    tintOverlay = tintOverlay,
                    rimTint = rimTint,
                ),
        )
        CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides scheme.onSurface) {
            content()
        }
    }
}

/** Keep the toolbar button's optical edge even on tall lists. */
@Composable
internal fun Modifier.glassDropdownFinish(shape: Shape): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val role = GlassFinishRole.Tool
    val base = role.base(colors.background, colors.surfaceContainerHigh, dark)
    // A popup has no toolbar blur underneath. Resolve the same translucent
    // glass against the page so text behind the window cannot bleed through.
    val fill = base.onBlurredBar(dark).compositeOver(colors.background)
    return clip(shape).background(fill).glassReflection(role, shape, dark, compactEdges = true)
}

/** Liquid Glass surface for bottom sheets: frosted translucent tint with a soft upper specular rim. */
@Composable
internal fun Modifier.glassSheetFinish(shape: Shape, blurredWindow: Boolean): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val role = GlassFinishRole.Menu
    val page = colors.background
    val isAmoled = dark && page == Color.Black
    val base = when {
        isAmoled -> lerp(Color.Black, colors.surfaceContainerLow, 0.94f)
        dark -> lerp(page, colors.surfaceContainerLow, 0.86f)
        else -> colors.surfaceContainerLow
    }
    val alpha = when {
        blurredWindow && isAmoled -> 0.95f
        blurredWindow && dark -> 0.94f
        blurredWindow -> 0.95f
        isAmoled -> 0.98f
        dark -> 0.97f
        else -> 0.98f
    }
    val fill = if (blurredWindow) base.copy(alpha = alpha) else base.copy(alpha = alpha).compositeOver(page)
    return clip(shape).background(fill).glassReflection(role, shape, dark, compactEdges = true, openBottom = true)
}

/** Crisp 1px specular rim for frosted tonal cards nested inside a Liquid Glass sheet (no thick glow halo). */
internal fun Modifier.glassSheetCardRim(shape: Shape, dark: Boolean): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val edge = (36.dp.toPx() / size.height.coerceAtLeast(1f)).coerceAtMost(1f)
    val rim = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (dark) 0.14f else 0.35f),
        0.35f * edge to Color.White.copy(alpha = if (dark) 0.04f else 0.10f),
        (1f - 0.35f * edge) to Color.Transparent,
        1f to (if (dark) Color.White else Color.Black).copy(alpha = if (dark) 0.08f else 0.06f),
    )
    val stroke = Stroke(width = 1.5f)
    onDrawBehind {
        drawOutline(outline, rim, style = stroke)
    }
}

/** A narrow reflection along the shape: two bright arcs, almost no light on the sides, and a darker centre. */
internal fun Modifier.glassReflection(
    role: GlassFinishRole,
    shape: Shape,
    dark: Boolean,
    rimTint: Color = Color.Transparent,
    compactEdges: Boolean = false,
    openBottom: Boolean = false,
): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val strength = rimTint.alpha.coerceIn(0f, 1f)
    val neutralScale = 1f - 0.35f * strength
    val edge = if (compactEdges) (40.dp.toPx() / size.height.coerceAtLeast(1f)).coerceAtMost(1f) else 1f
    val lowerAlpha = if (openBottom) 0f else role.lowerRim
    val lowerLift = if (openBottom) 0f else role.lift
    val rim = Brush.verticalGradient(
        0f to Color.White.copy(alpha = role.upperRim * if (dark) 1f else 1.6f),
        0.23f * edge to Color.White.copy(alpha = role.upperRim * 0.22f),
        0.46f * edge to Color.Transparent,
        (1f - 0.36f * edge) to Color.Transparent,
        (1f - 0.16f * edge) to Color.White.copy(alpha = lowerAlpha * 0.32f),
        1f to (if (dark) Color.White else Color.Black).copy(alpha = lowerAlpha * if (dark) 1f else 0.55f),
    )
    val reflection = Brush.verticalGradient(
        0f to Color.White.copy(alpha = role.lift * if (dark) 1f else 1.5f),
        0.27f * edge to Color.Transparent,
        0.64f to Color.Black.copy(alpha = if (dark) 0.035f else 0.02f),
        (1f - 0.18f * edge) to Color.Transparent,
        1f to Color.White.copy(alpha = lowerLift * if (dark) 1.25f else 1f),
    )
    val glow = Stroke(width = 5.dp.toPx())
    val bevel = Stroke(width = 2.dp.toPx())
    val contour = Stroke(width = 2f) // The shape clips the outer half, leaving one physical pixel.
    // Concentrate the reflection on the facing edges of the privacy button and the dock.
    val accent = if (strength > 0f) {
        val button = size.width <= size.height
        val end = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr) size.width - 24.dp.toPx() else 24.dp.toPx()
        Brush.radialGradient(
            0f to rimTint,
            0.42f to rimTint.copy(alpha = strength * 0.42f),
            1f to rimTint.copy(alpha = 0f),
            center = if (button) Offset(size.width / 2, size.height) else Offset(end, 0f),
            radius = if (button) size.width * 0.74f else 84.dp.toPx(),
        )
    } else null
    val highlight = Stroke(width = 3.dp.toPx())
    onDrawBehind {
        drawRect(reflection)
        drawOutline(outline, rim, alpha = 0.16f * neutralScale, style = glow)
        drawOutline(outline, rim, alpha = 0.22f * neutralScale, style = bevel)
        drawOutline(outline, rim, alpha = neutralScale, style = contour)
        if (accent != null) {
            drawRect(accent, alpha = if (dark) 0.26f else 0.14f)
            drawOutline(outline, accent, alpha = 0.24f, style = glow)
            drawOutline(outline, accent, alpha = 0.88f, style = highlight)
        }
    }
}

private data class GlassLens(val tint: Color, val ink: Color)

@Composable
private fun glassLens(destructive: Boolean = false): GlassLens {
    val colors = MaterialTheme.colorScheme
    val accent = if (destructive) colors.error else colors.primary
    val dark = isDarkScheme()
    val theme = LocalThemeConfig.current
    val vivid = theme.vividGlassButtons
    val lavender = dark && !destructive && !theme.dynamicColor && theme.accent == Accent.YOMU
    return remember(accent, dark, vivid, lavender) {
        val (h, s) = hueSaturation(accent.toArgb().toLong())
        val saturation = (s * 1.15f).coerceAtMost(0.72f)
        when {
            // Keep one unified accent across screens, sheets, and Haze-captured buttons (Continue == Add == Save).
            lavender && vivid -> GlassLens(
                onWhite(h, (saturation + 0.15f).coerceAtMost(0.85f), 0.62f, min = 3.7),
                Color.White,
            )
            vivid -> GlassLens(
                onWhite(h, saturation, 0.54f, min = if (!dark) 7.0 else 4.3),
                Color.White,
            )
            dark -> darkAccentLens(h, s, lavender).let { (tint, ink) -> GlassLens(tint, ink) }
            else -> GlassLens(
                Color.hsl(h, saturation, 0.76f).copy(alpha = 0.82f),
                Color.hsl(h, saturation, 0.16f),
            )
        }
    }
}

@Composable
fun Modifier.glassAccent(shape: Shape = CircleShape): Modifier = glassTinted(glassLens(), shape)

@Composable
fun glassAccentContentColor(): Color = glassLens().ink

@Composable
fun glassAccentOverlay(): Color = glassLens().tint

@Composable
fun glassAccentTint(captured: Boolean = false): Color = glassLens().contactColor(captured = captured)

internal fun Color.onBlurredBar(dark: Boolean) = copy(alpha = if (dark) 0.82f else 0.86f)

/** Match both passes of the tinted tool glass, including the translucent backdrop. */
@Composable
private fun GlassLens.contactColor(captured: Boolean): Color {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val role = GlassFinishRole.Tool
    val base = tint.compositeOver(role.base(scheme.background, scheme.surfaceContainerHigh, dark))
    val finish = if (captured) role.tint(base, dark, scheme.background) else base.onBlurredBar(dark)
    return finish
}

@Composable
fun Modifier.glassDestructive(shape: Shape = CircleShape): Modifier = glassTinted(glassLens(destructive = true), shape)

@Composable
fun glassDestructiveContentColor(): Color = glassLens(destructive = true).ink

/** Same glass, contour and reflection as GlassIconButton. Only the tint and content colour change. */
@Composable
private fun Modifier.glassTinted(lens: GlassLens, shape: Shape, backdrop: HazeState? = null): Modifier =
    glassFinish(
        role = GlassFinishRole.Tool,
        shape = shape,
        backdrop = backdrop?.let { GlassBackdrop.Capture(it) } ?: GlassBackdrop.AlreadyBlurred,
        tintOverlay = lens.tint,
    )

/** A neutral selection that stays legible even when a very bright cover passes behind the dock. */
fun ColorScheme.glassSelection(): Color =
    onSurface.copy(alpha = 0.16f).compositeOver(surfaceContainerHigh)

/** Keep semantics and the minimum touch target outside the 40 dp visual. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val glassSize = remember { mutableStateOf(IntSize.Zero) }
    val shared = enabled && supportsGlassMaterial() && LocalGlassSurfaces.current != null
    val press = if (shared) {
        modifier.glassMaterialPress(interaction, GlassFinishRole.Tool, Color.Transparent, glassSize = glassSize)
    } else modifier.glassPress(interaction, enabled, glassSize = glassSize)
    // The shared contact light already handles presses. A Material ripple would
    // paint a second circle over the joined material until its fade-out ends.
    val ripple = if (shared) null else LocalRippleConfiguration.current
    CompositionLocalProvider(LocalRippleConfiguration provides ripple) {
        IconButton(
            onClick = onClick,
            modifier = press,
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = lerp(MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.primary, 0.14f),
            ),
            enabled = enabled,
            interactionSource = interaction,
        ) {
            Box(
                modifier = Modifier.fillMaxSize().onSizeChanged { glassSize.value = it }
                    .then(if (shared) Modifier else Modifier.glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.AlreadyBlurred))
                    .then(if (enabled) Modifier.actionIconPress(interaction) else Modifier),
                contentAlignment = Alignment.Center,
            ) { content() }
        }
    }
}

/** Reserve the theme accent for the action that advances or completes the current task. */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    interactionSource: MutableInteractionSource? = null,
    accent: Boolean = false,
    destructive: Boolean = false,
    backdrop: HazeState? = null,
    loading: Boolean = false,
    done: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val paired = LocalPairedAction.current
    val effectiveEnabled = enabled && !loading
    val tint = when {
        !effectiveEnabled -> null
        destructive || accent -> glassLens(destructive)
        else -> null
    }
    val fill = when {
        paired -> colors.onSurface.copy(alpha = if (dark) 0.16f else 0.08f)
        else -> colors.onSurface.copy(alpha = if (dark) 0.10f else 0.07f)
    }
    val finish = when {
        tint != null -> Modifier.glassTinted(tint, shape, backdrop)
        !effectiveEnabled && backdrop != null -> Modifier.glassFinish(GlassFinishRole.Tool, shape, GlassBackdrop.Capture(backdrop))
        !effectiveEnabled -> Modifier.clip(shape).background(colors.onSurface.copy(alpha = 0.06f))
        backdrop != null -> Modifier.glassFinish(GlassFinishRole.Tool, shape, GlassBackdrop.Capture(backdrop))
        else -> Modifier.clip(shape).background(fill).glassReflection(GlassFinishRole.Tool, shape, dark)
    }
    GlassControlSurface(modifier, interaction, tint?.contactColor(backdrop != null) ?: fill, shape, effectiveEnabled) { surface, joined ->
        Button(
            onClick = onClick,
            modifier = if (joined) surface else surface.then(finish),
            enabled = effectiveEnabled,
            shape = shape,
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                focusedElevation = 0.dp,
                hoveredElevation = 0.dp,
                disabledElevation = 0.dp,
            ),
            interactionSource = interaction,
            contentPadding = if (paired) {
                PaddingValues(horizontal = 14.dp, vertical = 4.dp)
            } else {
                PaddingValues(horizontal = 16.dp, vertical = 9.dp)
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = tint?.ink ?: colors.onSurface,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = colors.onSurface.copy(alpha = 0.38f),
            ),
        ) {
            val label = MaterialTheme.typography.labelLarge
            ProvideTextStyle(label.copy(textAlign = TextAlign.Center)) {
                val stateKey = when {
                    loading -> 1
                    done -> 2
                    else -> 0
                }
                val labelAlpha = androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (stateKey == 0) 1f else 0f,
                    animationSpec = motionSpec(androidx.compose.animation.core.tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase)),
                    label = "glass-button-label-alpha",
                )
                Box(contentAlignment = Alignment.Center) {
                    // Keep the label measured invisibly while loading/done so button width never jumps.
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier
                            .graphicsLayer { alpha = labelAlpha.value }
                            .then(if (effectiveEnabled) Modifier.actionIconPress(interaction) else Modifier),
                        verticalAlignment = Alignment.CenterVertically,
                        content = content,
                    )
                    if (stateKey != 0) {
                        MotionContent(targetState = stateKey, label = "glass-button-state") { state ->
                            when (state) {
                                1 -> ExpressiveLoadingIndicator(Modifier.size(18.dp))
                                2 -> AnimatedCheckIcon(visible = true, modifier = Modifier.size(18.dp))
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Keep counts outside the circular clip and inside the button's layout bounds. */
@Composable
fun CountedIcon(count: Int, content: @Composable () -> Unit) {
    Box {
        content()
        YomuBadge(
            text = if (count > 99) "99+" else count.toString(),
            visible = count > 0,
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}
