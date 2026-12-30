package app.yomu.feature.reader.manga

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.RefreshSpinIcon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.CropOriginal
import androidx.compose.material.icons.filled.East
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.South
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.West
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.yomu.core.ui.components.CollapsibleSection
import app.yomu.core.ui.components.ColorSwatches
import app.yomu.core.ui.components.OptionTiles
import app.yomu.core.ui.components.PreferenceSlider
import app.yomu.core.ui.components.PreferenceSwitch
import app.yomu.core.ui.components.TileOption
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.model.MangaBackground
import app.yomu.domain.model.MangaDirection
import app.yomu.domain.model.MangaSettings
import app.yomu.domain.model.ScaleType
import app.yomu.domain.model.StartZoomAnchor
import app.yomu.domain.model.TapZoneLayout
import app.yomu.domain.reader.PageSplit
import kotlin.math.roundToInt

/** Changes the settings: receives a transformation of the current value. */
typealias MangaSettingsUpdate = ((MangaSettings) -> MangaSettings) -> Unit

/**
 * How pages look: reading mode, page size, page options and image filters, in collapsible groups.
 * Shared by the reader sheet (for this title or for all) and the app settings.
 */
@Composable
fun MangaPageSettings(s: MangaSettings, update: MangaSettingsUpdate, query: String = "") {
    CollapsibleSection(
        title = stringResource(R.string.mr_mode),
        summary = stringResource(R.string.mr_group_mode_summary),
        icon = Icons.Outlined.AutoStories,
        initiallyExpanded = true,
        query = query,
    ) {
        OptionTiles(
            listOf(
                TileOption(MangaDirection.LTR, stringResource(R.string.mr_dir_ltr), Icons.Filled.East),
                TileOption(MangaDirection.RTL, stringResource(R.string.mr_dir_rtl), Icons.Filled.West),
                TileOption(MangaDirection.VERTICAL, stringResource(R.string.mr_dir_vertical), Icons.Filled.South),
                TileOption(MangaDirection.WEBTOON, stringResource(R.string.mr_dir_webtoon), Icons.Filled.ViewDay),
            ),
            s.direction,
            { d -> update { it.copy(direction = d) } },
        )
        Text(
            stringResource(
                when (s.direction) {
                    MangaDirection.LTR -> R.string.mr_dir_ltr_sum
                    MangaDirection.RTL -> R.string.mr_dir_rtl_sum
                    MangaDirection.VERTICAL -> R.string.mr_dir_vertical_sum
                    MangaDirection.WEBTOON -> R.string.mr_dir_webtoon_sum
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
        )
    }

    if (s.direction != MangaDirection.WEBTOON) {
        CollapsibleSection(
            title = stringResource(R.string.mr_scale),
            summary = stringResource(R.string.mr_group_scale_summary),
            icon = Icons.Filled.FitScreen,
            query = query,
        ) {
            OptionTiles(
                listOf(
                    TileOption(ScaleType.FIT_SCREEN, stringResource(R.string.mr_scale_screen), Icons.Filled.FitScreen),
                    TileOption(ScaleType.FIT_WIDTH, stringResource(R.string.mr_scale_width), Icons.Filled.Height, iconRotation = 90f),
                    TileOption(ScaleType.FIT_HEIGHT, stringResource(R.string.mr_scale_height), Icons.Filled.Height),
                    TileOption(ScaleType.ORIGINAL, stringResource(R.string.mr_scale_original), Icons.Filled.CropOriginal),
                ),
                s.scale,
                { v -> update { it.copy(scale = v) } },
            )
        }
    }

    CollapsibleSection(
        title = stringResource(R.string.mr_background),
        summary = stringResource(R.string.mr_group_background_summary),
        icon = Icons.Outlined.Palette,
        query = query,
    ) {
        ColorSwatches(
            listOf(
                Triple(MangaBackground.BLACK.argb, stringResource(R.string.mr_bg_black), MangaBackground.BLACK),
                Triple(MangaBackground.GRAY.argb, stringResource(R.string.mr_bg_gray), MangaBackground.GRAY),
                Triple(MangaBackground.WHITE.argb, stringResource(R.string.mr_bg_white), MangaBackground.WHITE),
            ),
            s.background,
            { v -> update { it.copy(background = v as MangaBackground) } },
        )
    }

    CollapsibleSection(
        title = stringResource(R.string.mr_pages),
        summary = stringResource(R.string.mr_group_pages_summary),
        icon = Icons.Filled.ViewDay,
        initiallyExpanded = true,
        query = query,
    ) {
        if (s.direction == MangaDirection.WEBTOON) {
            val off = stringResource(R.string.mr_off)
            PreferenceSlider(
                stringResource(R.string.mr_webtoon_padding),
                s.webtoonSidePadding.toFloat(),
                0f..30f,
                { v -> update { it.copy(webtoonSidePadding = (v / 5f).roundToInt() * 5) } },
                { if (it < 1f) off else "${it.roundToInt()}%" },
                steps = 5,
            )
            PreferenceSwitch(stringResource(R.string.mr_webtoon_gaps), s.webtoonGaps, { v -> update { it.copy(webtoonGaps = v) } })
        } else {
            PreferenceSwitch(stringResource(R.string.mr_dual), s.dualPageLandscape, { v -> update { it.copy(dualPageLandscape = v) } }, summary = stringResource(R.string.mr_dual_sum))
            if (s.dualPageLandscape) {
                PreferenceSwitch(
                    stringResource(R.string.mr_cover_alone),
                    s.coverAlone,
                    { v -> update { it.copy(coverAlone = v) } },
                    summary = stringResource(R.string.mr_cover_alone_sum),
                )
            }
            // Split pages: a wide scan shown as its two halves, one after another. A view transform only — the saved
            // position, a bookmark and the tracker still use the physical page.
            Text(
                stringResource(R.string.mr_split),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
            )
            OptionTiles(
                listOf(
                    TileOption(PageSplit.OFF, stringResource(R.string.mr_split_off), Icons.Filled.ViewDay),
                    TileOption(PageSplit.LEFT_TO_RIGHT, stringResource(R.string.mr_split_ltr), Icons.Filled.East),
                    TileOption(PageSplit.RIGHT_TO_LEFT, stringResource(R.string.mr_split_rtl), Icons.Filled.West),
                ),
                s.splitPages,
                { v -> update { it.copy(splitPages = v) } },
            )
            Text(
                stringResource(R.string.mr_split_sum),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
            )
        }
        PreferenceSwitch(
            stringResource(R.string.mr_animation),
            s.pageAnimation,
            { v -> update { it.copy(pageAnimation = v) } },
            summary = stringResource(R.string.mr_animation_sum),
        )
        PreferenceSwitch(stringResource(R.string.mr_crop), s.cropBorders, { v -> update { it.copy(cropBorders = v) } }, summary = stringResource(R.string.mr_crop_sum))
        if (s.direction != MangaDirection.WEBTOON) {
            PreferenceSwitch(
                stringResource(R.string.mr_rotate_wide),
                s.rotateWidePages,
                { v -> update { it.copy(rotateWidePages = v) } },
                summary = stringResource(R.string.mr_rotate_wide_sum),
            )
            PreferenceSwitch(
                stringResource(R.string.mr_blank_chapter_page),
                s.blankPageBetweenChapters,
                { v -> update { it.copy(blankPageBetweenChapters = v) } },
                summary = stringResource(R.string.mr_blank_chapter_page_sum),
            )
            PreferenceSlider(
                stringResource(R.string.mr_swipe_friction),
                s.swipeFriction,
                0.5f..2f,
                { v -> update { it.copy(swipeFriction = (v * 4).roundToInt() / 4f) } },
                { "%.2f×".format(it) },
                steps = 5,
                summary = stringResource(R.string.mr_swipe_friction_sum),
            )
        }
        PreferenceSwitch(
            stringResource(R.string.mr_smart_fit),
            s.smartFit,
            { v -> update { it.copy(smartFit = v) } },
            summary = stringResource(R.string.mr_smart_fit_sum),
        )
        if (!s.smartFit) {
            PreferenceSlider(
                stringResource(R.string.mr_start_zoom),
                s.startZoom,
                1f..3f,
                { v -> update { it.copy(startZoom = (v * 4).roundToInt() / 4f) } },
                { "%.2f×".format(it) },
                steps = 7,
                summary = stringResource(R.string.mr_start_zoom_sum),
            )
        }
        if (s.smartFit || s.startZoom > 1.01f) {
            Text(
                stringResource(R.string.mr_zoom_anchor),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
            )
            OptionTiles(
                listOf(
                    TileOption(StartZoomAnchor.CENTER, stringResource(R.string.mr_zoom_anchor_center), Icons.Filled.FitScreen),
                    TileOption(StartZoomAnchor.START, stringResource(R.string.mr_zoom_anchor_start), Icons.Filled.West),
                    TileOption(StartZoomAnchor.END, stringResource(R.string.mr_zoom_anchor_end), Icons.Filled.East),
                ),
                s.startZoomAnchor,
                { v -> update { it.copy(startZoomAnchor = v) } },
            )
        }
        if (s.direction == MangaDirection.WEBTOON) {
            PreferenceSwitch(
                stringResource(R.string.mr_webtoon_double_tap), s.webtoonDoubleTapZoom, { v -> update { it.copy(webtoonDoubleTapZoom = v) } },
                stringResource(R.string.mr_webtoon_double_tap_sum),
            )
            if (s.zoomLock) {
                YomuTextButton(onClick = { update { it.copy(zoomLock = false) } }) {
                    Text(stringResource(R.string.mr_unlock))
                }
            }
        }
        PreferenceSlider(
            stringResource(R.string.mr_double_tap_zoom),
            s.doubleTapZoom,
            1.1f..2.5f,
            { v -> update { it.copy(doubleTapZoom = (v * 10).roundToInt() / 10f) } },
            { "%.1f×".format(it) },
            steps = 13,
            summary = stringResource(R.string.mr_double_tap_zoom_sum),
        )
        PreferenceSwitch(
            stringResource(R.string.mr_zoom_lock), s.zoomLock, { v -> update { it.copy(zoomLock = v) } },
            summary = stringResource(if (s.direction == MangaDirection.WEBTOON) R.string.mr_strip_lock_summary else R.string.mr_zoom_lock_summary),
        )
        PreferenceSwitch(stringResource(R.string.mr_page_number), s.showPageNumber, { v -> update { it.copy(showPageNumber = v) } }, summary = stringResource(R.string.mr_page_number_sum))
        PreferenceSlider(
            stringResource(R.string.mr_preload),
            s.preload.toFloat(),
            0f..8f,
            { v -> update { it.copy(preload = v.roundToInt()) } },
            { it.roundToInt().toString() },
            steps = 7,
            summary = stringResource(R.string.mr_preload_sum),
        )
    }

    CollapsibleSection(
        title = stringResource(R.string.mr_image),
        summary = stringResource(R.string.mr_group_image_summary),
        icon = Icons.Filled.BrightnessMedium,
        query = query,
    ) {
        PreferenceSlider(
            stringResource(R.string.mr_brightness),
            s.brightness,
            -0.5f..0.5f,
            { v -> update { it.copy(brightness = (v * 20).roundToInt() / 20f) } },
            { val p = (it * 100).roundToInt(); if (p > 0) "+$p" else "$p" },
            icon = Icons.Filled.BrightnessMedium,
            summary = stringResource(R.string.mr_brightness_sum),
        )
        PreferenceSlider(
            stringResource(R.string.mr_contrast),
            s.contrast,
            0.5f..2f,
            { v -> update { it.copy(contrast = (v * 10).roundToInt() / 10f) } },
            { "%.1f×".format(it) },
            icon = Icons.Filled.Contrast,
            summary = stringResource(R.string.mr_contrast_sum),
        )
        PreferenceSwitch(stringResource(R.string.mr_gray), s.grayscale, { v -> update { it.copy(grayscale = v) } }, summary = stringResource(R.string.mr_gray_sum))
        PreferenceSwitch(stringResource(R.string.mr_invert), s.invert, { v -> update { it.copy(invert = v) } }, summary = stringResource(R.string.mr_invert_sum))
        if (s.hasImageFilters) {
            var resetTrigger by remember { mutableIntStateOf(0) }
            YomuTextButton(
                onClick = {
                    resetTrigger += 1
                    update { it.copy(brightness = 0f, contrast = 1f, grayscale = false, invert = false) }
                },
                modifier = Modifier.padding(horizontal = Dimens.s),
            ) {
                RefreshSpinIcon(spinning = false, trigger = resetTrigger, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.mr_reset_filters), Modifier.padding(start = Dimens.s))
            }
        }
    }
}

/** Where taps go and the hardware keys. [onPreviewZones] shows the zones over the open manga. */
@Composable
fun MangaControlSettings(s: MangaSettings, update: MangaSettingsUpdate, onPreviewZones: (() -> Unit)? = null, query: String = "") {
    CollapsibleSection(
        title = stringResource(R.string.mr_tap_zones),
        summary = stringResource(R.string.mr_group_zones_summary),
        icon = Icons.Filled.TouchApp,
        initiallyExpanded = true,
        query = query,
    ) {
        val rtl = s.direction == MangaDirection.RTL
        OptionTiles(
            TapZoneLayout.entries.map { layout ->
                TileOption(layout, zoneLabel(layout), preview = { _ -> TapZonesDiagram(layout, s.zonesInvertedX, s.zonesInvertedY, rtl) })
            },
            s.tapZones,
            { v -> update { it.copy(tapZones = v) } },
        )
        val zones = s.tapZones != TapZoneLayout.DISABLED
        PreferenceSwitch(stringResource(R.string.mr_invert_zones_x), s.zonesInvertedX, { v -> update { it.copy(invertTapZonesX = v, invertTapZones = false) } }, enabled = zones)
        PreferenceSwitch(stringResource(R.string.mr_invert_zones_y), s.zonesInvertedY, { v -> update { it.copy(invertTapZonesY = v) } }, enabled = zones)
        PreferenceSwitch(stringResource(R.string.mr_show_zones), s.showTapZonesOnOpen, { v -> update { it.copy(showTapZonesOnOpen = v) } }, enabled = zones)
        if (onPreviewZones != null && zones && s.direction != MangaDirection.WEBTOON) {
            YomuTextButton(onClick = onPreviewZones, modifier = Modifier.padding(horizontal = Dimens.s)) {
                Icon(Icons.Filled.TouchApp, null)
                Text(stringResource(R.string.mr_preview_zones), Modifier.padding(start = Dimens.s))
            }
        }
        PreferenceSwitch(stringResource(R.string.mr_volume_keys), s.volumeKeys, { v -> update { it.copy(volumeKeys = v) } }, summary = stringResource(R.string.mr_volume_keys_sum))
        if (s.volumeKeys) {
            PreferenceSwitch(stringResource(R.string.mr_invert_volume), s.invertVolumeKeys, { v -> update { it.copy(invertVolumeKeys = v) } }, summary = stringResource(R.string.mr_volume_invert_sum))
        }
    }
}

@Composable
fun zoneLabel(layout: TapZoneLayout): String = stringResource(
    when (layout) {
        TapZoneLayout.L_SHAPE -> R.string.mr_zone_l
        TapZoneLayout.KINDLE -> R.string.mr_zone_kindle
        TapZoneLayout.EDGES -> R.string.mr_zone_edges
        TapZoneLayout.LEFT_RIGHT -> R.string.mr_zone_lr
        TapZoneLayout.DISABLED -> R.string.mr_zone_off
    },
)
