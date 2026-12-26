package app.yomu.feature.reader

import androidx.compose.foundation.Canvas
import app.yomu.core.ui.components.animateMotionFloat
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.widthIn
import kotlinx.coroutines.launch
import app.yomu.core.ui.components.LocalReduceMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.East
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.South
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.West
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.TimeFormat
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ExpressiveSlider
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.AnimatedCounter
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.OptionTiles
import app.yomu.core.ui.components.SettingsGearSpinIcon
import app.yomu.core.ui.components.UndoRedoArrowIcon
import app.yomu.core.ui.components.PreferenceChoice
import app.yomu.core.ui.components.PreferenceHeader
import app.yomu.core.ui.components.PreferenceItem
import app.yomu.core.ui.components.PreferenceSlider
import app.yomu.core.ui.components.PreferenceSwitch
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuOptions
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.model.CommonReaderSettings
import app.yomu.domain.model.MangaDirection
import app.yomu.domain.model.MangaSettings
import app.yomu.domain.model.PdfMode
import app.yomu.domain.model.PdfSettings
import app.yomu.domain.model.ScreenTimeout
import app.yomu.domain.model.TextReaderSettings
import app.yomu.domain.reader.ReaderEngine
import app.yomu.domain.reader.ReaderOption
import app.yomu.domain.reader.ReaderOptions
import app.yomu.core.ui.R as CoreR

/** Screen timeout after switching "keep the screen on" off again. */
internal val DEFAULT_TIMEOUT = ScreenTimeout.MIN_10

/** Flips "keep the screen on": [ScreenTimeout.ALWAYS] versus the usual timeout. */
internal fun CommonReaderSettings.withKeepAwake(on: Boolean): CommonReaderSettings =
    copy(screenTimeout = if (on) ScreenTimeout.ALWAYS else if (screenTimeout == ScreenTimeout.ALWAYS) DEFAULT_TIMEOUT else screenTimeout)

/** Keep the page visible above the sheet while the user adjusts its appearance. */
@Composable
internal fun ReaderQuickPanel(
    content: ReaderContent?,
    common: CommonReaderSettings,
    text: TextReaderSettings?,
    manga: MangaSettings?,
    pdf: PdfSettings?,
    perBook: Boolean,
    vm: ReaderViewModel,
    onOpenAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hazeState = rememberHazeState()
    val density = LocalDensity.current
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    var topBarHeightPx by remember { mutableIntStateOf(0) }
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    val topMask = remember { Brush.verticalGradient(0f to Color.Black, 0.72f to Color.Black, 1f to Color.Transparent) }
    val bottomMask = remember { Brush.verticalGradient(0f to Color.Transparent, 0.28f to Color.Black, 1f to Color.Black) }
    val topScrim = remember(surfaceColor) {
        Brush.verticalGradient(0f to surfaceColor.copy(alpha = 0.88f), 0.72f to surfaceColor.copy(alpha = 0.56f), 1f to Color.Transparent)
    }
    val bottomScrim = remember(surfaceColor) {
        Brush.verticalGradient(0f to Color.Transparent, 0.28f to surfaceColor.copy(alpha = 0.60f), 1f to surfaceColor.copy(alpha = 0.90f))
    }
    val topPad = with(density) { topBarHeightPx.toDp() }.coerceAtLeast(56.dp)
    val bottomPad = with(density) { bottomBarHeightPx.toDp() }.coerceAtLeast(64.dp)

    Box(modifier.fillMaxWidth().heightIn(max = 700.dp).fillMaxHeight(0.78f)) {
        Column(
            Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .verticalScroll(rememberScrollState())
                .padding(top = topPad, bottom = bottomPad),
        ) {
            when {
                text != null && content is ReaderContent.Text -> TextQuick(text, vm)
                manga != null && content is ReaderContent.Manga -> SettingsGroup { MangaQuick(manga, vm) }
                pdf != null && content is ReaderContent.Pdf -> SettingsGroup { PdfQuick(pdf, vm) }
            }
            PreferenceHeader(stringResource(R.string.rs_group_screen))
            SettingsGroup {
                if (perBook) {
                    Text(
                        stringResource(R.string.rs_scope_common_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                    )
                }
                CommonQuick(common, vm)
            }
        }
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { topBarHeightPx = it.height }
                .hazeEffect(hazeState) {
                    backgroundColor = surfaceColor
                    blurRadius = 18.dp
                    mask = topMask
                    tints = listOf(HazeTint(surfaceColor.copy(alpha = 0.36f)))
                    fallbackTint = HazeTint(surfaceColor.copy(alpha = 0.85f))
                    noiseFactor = 0f
                }
                .background(topScrim)
                .padding(start = Dimens.l, end = Dimens.m, bottom = Dimens.m),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.reader_quick_display), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(if (perBook) R.string.rs_scope_book else R.string.rs_scope_global),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!perBook && (vm.bookId > 0 || vm.isOnline)) {
                GlassButton(onClick = { vm.setPerBook(true) }) { Text(stringResource(R.string.rs_scope_book)) }
            }
            GlassIconButton(onClick = onClose) { Icon(ActionIcons.Close, stringResource(CoreR.string.close)) }
        }
        val canUndo by vm.canUndo.collectAsStateWithLifecycle()
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { bottomBarHeightPx = it.height }
                .hazeEffect(hazeState) {
                    backgroundColor = surfaceColor
                    blurRadius = 18.dp
                    mask = bottomMask
                    tints = listOf(HazeTint(surfaceColor.copy(alpha = 0.36f)))
                    fallbackTint = HazeTint(surfaceColor.copy(alpha = 0.88f))
                    noiseFactor = 0f
                }
                .background(bottomScrim)
                .padding(horizontal = Dimens.l)
                .padding(top = Dimens.m, bottom = Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canUndo) {
                var undoTrigger by remember { mutableIntStateOf(0) }
                GlassIconButton(onClick = { undoTrigger += 1; vm.undoLastChange() }) {
                    UndoRedoArrowIcon(redo = false, trigger = undoTrigger, contentDescription = stringResource(R.string.rs_undo_change))
                }
                Spacer(Modifier.size(Dimens.s))
            }
            var allSettingsTrigger by remember { mutableIntStateOf(0) }
            GlassButton(onClick = { allSettingsTrigger += 1; onOpenAll() }, modifier = Modifier.weight(1f)) {
                SettingsGearSpinIcon(trigger = allSettingsTrigger, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.rs_open_all), Modifier.padding(start = Dimens.s))
            }
        }
    }
}

@Composable
private fun TextQuick(s: TextReaderSettings, vm: ReaderViewModel) {
    val locale = TimeFormat.numberLocale(LocalContext.current)
    var fontsOpen by remember { mutableStateOf(false) }
    SettingsGroup {
        FontSizeRow(s, vm)
        PreferenceItem(
            title = stringResource(R.string.rs_font_current, fontLabelText(s.fontFamily)),
            icon = Icons.Filled.TextFields,
            onClick = { fontsOpen = true },
        )
        PreferenceSlider(
            stringResource(R.string.rs_line_height), s.lineHeight, 1f..2.5f,
            { value -> vm.updateText { it.copy(lineHeight = value) } },
            { "%.2f".format(locale, it) }, steps = 29,
        )
        PreferenceSlider(
            stringResource(R.string.rs_margin_h), s.marginHorizontal.toFloat(), 0f..80f,
            { value -> vm.updateText { it.copy(marginHorizontal = value.toInt()) } },
            { it.toInt().toString() }, steps = 15,
        )
        PreferenceSwitch(stringResource(R.string.rs_bionic), s.bionicReading, { v -> vm.updateText { it.copy(bionicReading = v) } })
    }
    if (fontsOpen) BookFontDialog(s.fontFamily, vm) { fontsOpen = false }
    PreferenceHeader(stringResource(R.string.rs_group_theme))
    SettingsGroup {
        ThemePicker(s, { t -> vm.updateText { it.copy(theme = t) } }, themes = TextPresets.quickThemes, title = "")
        PreferenceSwitch(stringResource(R.string.rs_auto_night), s.autoNight, { v -> vm.updateText { it.copy(autoNight = v) } })
    }
    PreferenceHeader(stringResource(R.string.rs_mode))
    SettingsGroup {
        val mode = when {
            s.longStrip -> 2
            s.paged -> 0
            else -> 1
        }
        OptionTiles(textReadingModeTiles(), mode, { v -> vm.updateText { it.copy(paged = v != 1, longStrip = v == 2) } })
        Text(
            stringResource(
                when {
                    s.longStrip -> R.string.rs_mode_strip_sum
                    s.paged -> R.string.rs_mode_paged_sum
                    else -> R.string.rs_mode_scroll_sum
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
        )
    }
}

@Composable
private fun MangaQuick(s: MangaSettings, vm: ReaderViewModel) {
    Text(
        stringResource(R.string.rs_mode),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = Dimens.l, top = Dimens.m, bottom = Dimens.xs),
    )
    OptionTiles(
        listOf(
            app.yomu.core.ui.components.TileOption(MangaDirection.LTR, stringResource(R.string.rs_dir_ltr), Icons.Filled.East),
            app.yomu.core.ui.components.TileOption(MangaDirection.RTL, stringResource(R.string.rs_dir_rtl), Icons.Filled.West),
            app.yomu.core.ui.components.TileOption(MangaDirection.VERTICAL, stringResource(R.string.rs_dir_vertical), Icons.Filled.South),
            app.yomu.core.ui.components.TileOption(MangaDirection.WEBTOON, stringResource(R.string.rs_dir_webtoon), Icons.Filled.ViewDay),
        ),
        s.direction,
        { d -> vm.updateManga { it.copy(direction = d) } },
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.l), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(
                when (s.direction) {
                    MangaDirection.WEBTOON -> R.string.rs_manga_strip_hint
                    MangaDirection.VERTICAL -> app.yomu.feature.reader.manga.R.string.mr_dir_vertical_sum
                    else -> R.string.rs_manga_paged_hint
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
    if (ReaderOptions.shows(ReaderEngine.MANGA, ReaderOptions.mode(s), ReaderOption.MANGA_WEBTOON_GAPS)) {
        PreferenceSwitch(
            stringResource(app.yomu.feature.reader.manga.R.string.mr_webtoon_gaps), s.webtoonGaps,
            { v -> vm.updateManga { it.copy(webtoonGaps = v) } },
        )
    } else {
        val options = listOf(
            app.yomu.domain.model.ScaleType.FIT_SCREEN to R.string.rs_scale_screen,
            app.yomu.domain.model.ScaleType.FIT_WIDTH to R.string.rs_scale_width,
        )
        YomuOptions(
            labels = options.map { stringResource(it.second) },
            selectedIndex = options.indexOfFirst { (scale, _) -> s.scale == scale },
            onSelect = { index ->
                val (scale, _) = options[index]
                vm.updateManga { it.copy(scale = scale) }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
        )
    }
    val imageBrightness = stringResource(R.string.rs_manga_brightness)
    var brightness by remember(s.brightness) { mutableFloatStateOf(s.brightness) }
    Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.l), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.BrightnessMedium, null, Modifier.size(20.dp))
        ExpressiveSlider(
            value = brightness,
            onValueChange = { brightness = it },
            onValueChangeFinished = { vm.updateManga { it.copy(brightness = brightness) } },
            valueRange = -0.5f..0.5f,
            valueLabel = { "${(it * 100).toInt()}%" },
            showValueBadge = false,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = imageBrightness },
        )
        Text("${(brightness * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
    }
    FitPageRow(vm, s.scale == app.yomu.domain.model.ScaleType.FIT_WIDTH)
}

@Composable
private fun PdfQuick(s: PdfSettings, vm: ReaderViewModel) {
    Text(
        stringResource(R.string.rs_pdf_representation),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = Dimens.l, top = Dimens.m, bottom = Dimens.xs),
    )
    OptionTiles(pdfRepresentationTiles(), s.reflow, { reflow -> vm.updatePdf { it.copy(reflow = reflow) } })
    if (!s.reflow) {
        Text(
            stringResource(R.string.rs_pdf_mode),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = Dimens.l, top = Dimens.s),
        )
        val options = listOf(
            PdfMode.SCROLL to R.string.rs_pdf_scroll,
            PdfMode.PAGED to R.string.rs_pdf_paged,
            PdfMode.DUAL to R.string.rs_pdf_dual,
        )
        YomuOptions(
            labels = options.map { stringResource(it.second) },
            selectedIndex = options.indexOfFirst { (mode, _) -> s.mode == mode },
            onSelect = { index ->
                val (mode, _) = options[index]
                vm.updatePdf { it.copy(mode = mode) }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
        )
        if (s.mode == PdfMode.DUAL) {
            Text(
                stringResource(R.string.rs_pdf_dual_landscape_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
            )
        }
        if (s.mode == PdfMode.PAGED) {
            PreferenceChoice(
                stringResource(R.string.rs_pdf_fit),
                listOf(false to stringResource(R.string.rs_scale_screen), true to stringResource(R.string.rs_scale_width)),
                s.fitWidth,
                { v -> vm.updatePdf { it.copy(fitWidth = v) } },
            )
        }
        PreferenceSwitch(stringResource(R.string.rs_pdf_crop), s.autoCrop, { v -> vm.updatePdf { it.copy(autoCrop = v) } })
        PreferenceSwitch(stringResource(R.string.rs_pdf_zoom_lock), s.zoomLock, { v -> vm.updatePdf { it.copy(zoomLock = v) } })
        PreferenceSwitch(stringResource(R.string.rs_pdf_night), s.night, { v -> vm.updatePdf { it.copy(night = v) } })
        // Reflow has no page zoom to reset: the text is laid out to the screen width.
        FitPageRow(vm, s.fitWidth, s.autoCrop)
    }
}

/**
 * "Fit the page" sits next to the zoom-related switches of PDF and comics: one tap returns from a pinch or a pan to
 * the whole page without touching the reading position or the saved layout.
 */
@Composable
private fun FitPageRow(vm: ReaderViewModel, width: Boolean, crop: Boolean = false) {
    val fit = animateMotionFloat(if (width) 1f else 0f, "fit-width")
    val inset = animateMotionFloat(if (crop) 1f else 0f, "crop-guides")
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    PreferenceItem(
        title = stringResource(R.string.rs_fit_page),
        summary = stringResource(R.string.rs_fit_page_hint),
        onClick = vm::fitPage,
        showChevron = false,
        trailing = {
            Canvas(Modifier.size(24.dp)) {
                val u = size.width / 24f
                val w = (7f + 3f * fit.value - inset.value) * u
                val h = (10f - 3f * fit.value - inset.value) * u
                repeat(4) { corner ->
                    val x = if (corner % 2 == 0) -1 else 1
                    val y = if (corner < 2) -1 else 1
                    val point = center + Offset(w * x, h * y)
                    drawLine(ink, point, point - Offset(4f * u * x, 0f), 2f * u, StrokeCap.Round)
                    drawLine(ink, point, point - Offset(0f, 4f * u * y), 2f * u, StrokeCap.Round)
                }
            }
        },
    )
}

@Composable
private fun CommonQuick(common: CommonReaderSettings, vm: ReaderViewModel) {
    ReaderBarsSwitches(common, vm)
    val auto = common.brightness < 0f
    if (auto) {
        // In "Auto" the system brightness rules: a disabled slider that looked like a divider only confused.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Icon(Icons.Default.BrightnessMedium, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            YomuFilterChip(
                selected = true,
                onClick = { vm.updateCommon { it.copy(brightness = 0.5f) } },
                label = { Text(stringResource(R.string.reader_brightness_auto)) },
            )
        }
    } else {
        val brightnessLabel = stringResource(R.string.rs_brightness)
        var brightness by remember(common.brightness) { mutableFloatStateOf(common.brightness) }
        Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.l), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.BrightnessMedium, null, Modifier.size(20.dp))
            ExpressiveSlider(
                value = brightness,
                valueRange = 0f..1f,
                valueLabel = { "${(it * 100).toInt()}%" },
                showValueBadge = false,
                onValueChange = { brightness = it },
                onValueChangeFinished = { vm.updateCommon { it.copy(brightness = brightness.coerceAtLeast(0.01f)) } },
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = brightnessLabel },
            )
            YomuFilterChip(
                selected = false,
                onClick = { vm.updateCommon { it.copy(brightness = -1f) } },
                label = { Text(stringResource(R.string.reader_brightness_auto)) },
            )
        }
    }
    val warmLabel = stringResource(R.string.rs_warm)
    var warm by remember(common.warmFilter) { mutableFloatStateOf(common.warmFilter) }
    Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.l), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.WbTwilight, null, Modifier.size(20.dp))
        ExpressiveSlider(
            value = warm,
            onValueChange = { warm = it },
            onValueChangeFinished = { vm.updateCommon { it.copy(warmFilter = warm) } },
            valueRange = 0f..0.8f,
            valueLabel = { "${(it * 100).toInt()}%" },
            showValueBadge = false,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = warmLabel },
        )
    }
    PreferenceSwitch(
        stringResource(R.string.reader_keep_awake),
        common.screenTimeout == ScreenTimeout.ALWAYS,
        { on -> vm.updateCommon { it.withKeepAwake(on) } },
    )
}

@Composable
internal fun ReaderBarsSwitches(common: CommonReaderSettings, vm: ReaderViewModel) {
    PreferenceSwitch(
        stringResource(CoreR.string.reader_transparent_bars),
        common.transparentBars,
        { enabled -> vm.updateCommon { it.copy(transparentBars = enabled) } },
        summary = stringResource(CoreR.string.reader_transparent_bars_summary),
    )
    PreferenceSwitch(
        stringResource(CoreR.string.reader_bars_follow_page),
        common.barsFollowPage,
        { enabled -> vm.updateCommon { it.copy(barsFollowPage = enabled) } },
        summary = stringResource(CoreR.string.reader_bars_follow_page_summary),
    )
}

/**
 * Text size with one source of truth: A−, the current value and A+; tapping the value opens a field for an exact size.
 * The full sheet and the quick panel use the same row, so there is never a second slider with the same number.
 */
@Composable
internal fun FontSizeRow(s: TextReaderSettings, vm: ReaderViewModel, showLabel: Boolean = true) {
    var exact by remember { mutableStateOf(false) }
    val flash = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val reduce = LocalReduceMotion.current
    val shine = MaterialTheme.colorScheme.primary
    var side by remember { mutableStateOf(1f) }
    fun feedback(direction: Float) {
        if (reduce) return
        side = direction
        scope.launch {
            flash.snapTo(0f)
            flash.animateTo(1f, tween(150))
        }
    }
    val smaller = stringResource(R.string.rs_font_smaller)
    val larger = stringResource(R.string.rs_font_larger)
    val exactLabel = stringResource(R.string.rs_size_exact_title)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (showLabel) {
            Text(
                stringResource(R.string.rs_font_size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
        }
        GlassIconButton(
            onClick = { feedback(-1f); vm.updateText { it.copy(fontSizePercent = (it.fontSizePercent - 10).coerceAtLeast(50)) } },
            enabled = s.fontSizePercent > 50,
            modifier = Modifier.semantics { contentDescription = smaller },
        ) { Text("A−", style = MaterialTheme.typography.labelLarge) }
        Box(
            modifier = Modifier
                .padding(horizontal = Dimens.m)
                .widthIn(min = 54.dp)
                .drawBehind {
                    if (flash.value < 1f) drawCircle(
                        shine.copy(alpha = .16f * (1f - flash.value)), 19.dp.toPx(),
                        Offset(center.x + side * (1f - flash.value) * 44.dp.toPx(), center.y),
                    )
                }
                .semantics { contentDescription = exactLabel }
                .clickable { exact = true }
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedCounter(
                count = s.fontSizePercent,
                suffix = "%",
                style = MaterialTheme.typography.titleSmall,
            )
        }
        GlassIconButton(
            onClick = { feedback(1f); vm.updateText { it.copy(fontSizePercent = (it.fontSizePercent + 10).coerceAtMost(250)) } },
            enabled = s.fontSizePercent < 250,
            modifier = Modifier.semantics { contentDescription = larger },
        ) { Text("A+", style = MaterialTheme.typography.titleMedium) }
    }
    if (exact) {
        TextInputDialog(
            title = stringResource(R.string.rs_size_exact_title),
            initial = s.fontSizePercent.toString(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            onConfirm = { v -> v.toIntOrNull()?.let { size -> vm.updateText { it.copy(fontSizePercent = size.coerceIn(50, 250)) } } },
            onDismiss = { exact = false },
        )
    }
}
