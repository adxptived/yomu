package app.yomu.feature.settings

import androidx.compose.animation.core.animateDpAsState
import app.yomu.core.ui.components.motionSpec
import androidx.compose.animation.core.tween
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.Files
import app.yomu.core.common.TimeFormat
import app.yomu.core.datastore.LibraryCoverBadge
import app.yomu.core.datastore.LibraryHeaderStyle
import app.yomu.core.datastore.LibraryLayout
import app.yomu.core.datastore.Pref
import app.yomu.core.datastore.SecretPref
import app.yomu.core.datastore.SecretState
import app.yomu.core.network.DataSaver
import app.yomu.core.network.DataSaverCoverPolicy
import app.yomu.core.network.DataSaverMode
import app.yomu.core.network.DataSaverPreloadPolicy
import app.yomu.core.network.DataSaverPreset
import app.yomu.core.network.TrafficCategory
import app.yomu.core.network.TrafficMeter
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.AnimatedCheckIcon
import app.yomu.core.ui.components.ExpressiveSlider
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.FilterActionOverlay
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.LauncherIcon
import app.yomu.core.ui.components.LauncherIconImage
import app.yomu.core.ui.components.LocalLauncherIcons
import app.yomu.core.ui.components.NavTab
import app.yomu.core.ui.components.PreferenceHeader
import app.yomu.core.ui.components.SheetListCard
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuRadioButton
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.animateMotionFloat
import app.yomu.core.ui.components.glassAccent
import app.yomu.core.ui.components.glassAccentContentColor
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassSelection
import app.yomu.core.ui.components.pressPulse
import app.yomu.core.ui.components.rememberHaptic
import dev.chrisbanes.haze.hazeSource
import app.yomu.core.ui.theme.Accent
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.hueSaturation
import app.yomu.core.ui.theme.isDarkScheme
import app.yomu.core.ui.theme.schemeFor
import app.yomu.data.backup.BackupCategory
import app.yomu.data.backup.BackupOptions
import app.yomu.domain.model.DictionaryApp
import app.yomu.domain.model.PdfMode
import app.yomu.domain.model.ReaderOrientation
import app.yomu.domain.model.ReaderTheme
import app.yomu.domain.model.ScreenTimeout
import app.yomu.domain.model.WebSearchEngine
import app.yomu.domain.model.WordTapGesture
import app.yomu.domain.reader.HeaderRedundancy
import app.yomu.domain.reader.TtsVoiceSlots
import app.yomu.domain.translation.TranslationMode
import app.yomu.feature.reader.manga.MangaControlSettings
import app.yomu.feature.reader.manga.MangaPageSettings
import app.yomu.feature.reader.manga.MangaSettingsUpdate
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import java.util.Locale
import app.yomu.core.ui.R as CoreR

// region Generic bindings

@Composable
internal fun SwitchPref(
    vm: SettingsViewModel,
    pref: Pref<*, Boolean>,
    title: Int,
    summary: Int? = null,
    enabled: Boolean = true,
    icon: ImageVector? = settingIcon(title),
    /** The preference means "off" while the switch reads as "on" (a "hidden" flag shown as "show"). */
    inverted: Boolean = false,
    after: (suspend () -> Unit)? = null,
) {
    val v by pref.state()
    PreferenceSwitch(
        stringResource(title), if (inverted) !v else v, { vm.set(pref, if (inverted) !it else it, after) },
        summary?.let { stringResource(it) }, icon = icon, enabled = enabled,
    )
}

@Composable
internal fun <T> ChoicePref(
    vm: SettingsViewModel,
    pref: Pref<*, T>,
    title: Int,
    options: List<Pair<T, String>>,
    icon: ImageVector? = settingIcon(title),
    optionIcons: Map<T, ImageVector> = emptyMap(),
    after: (suspend () -> Unit)? = null,
) {
    val v by pref.state()
    PreferenceChoice(stringResource(title), options, v, { vm.set(pref, it, after) }, icon = icon, optionIcons = optionIcons)
}

@Composable
internal fun IntSliderPref(
    vm: SettingsViewModel,
    pref: Pref<*, Int>,
    title: Int,
    range: IntRange,
    step: Int = 1,
    label: (Int) -> String = { it.toString() },
    icon: ImageVector? = settingIcon(title),
    after: (suspend () -> Unit)? = null,
) {
    val v by pref.state()
    SliderSetting(stringResource(title), v.toFloat(), range.first.toFloat()..range.last.toFloat(), steps = ((range.last - range.first) / step - 1).coerceAtLeast(0), label = { label(it.toInt()) }, icon = icon) {
        vm.set(pref, it.toInt(), after)
    }
}

@Composable
internal fun TextPref(
    vm: SettingsViewModel,
    pref: Pref<*, String>,
    title: Int,
    multiline: Boolean = false,
    summaryWhenEmpty: Int? = null,
    icon: ImageVector? = settingIcon(title),
    /** Called after a confirmed edit; lets a caller (e.g. the sync wizard) react to a changed value. */
    onChanged: (() -> Unit)? = null,
) {
    val v by pref.state()
    var edit by remember { mutableStateOf(false) }
    val summary = when {
        v.isBlank() -> summaryWhenEmpty?.let { stringResource(it) } ?: stringResource(R.string.set_not_set)
        else -> v.lines().first().take(80)
    }
    PreferenceItem(stringResource(title), summary, icon, onClick = { edit = true })
    if (edit) {
        TextInputDialog(stringResource(title), v, singleLine = !multiline, onConfirm = { vm.set(pref, if (multiline) it else it.trim()); onChanged?.invoke(); edit = false }, onDismiss = { edit = false })
    }
}

/**
 * A secret setting. Its summary tells "not set" from a value the Keystore cannot open, and the value can be entered
 * again from the same row, so a lost key never leaves a silently blank field.
 */
@Composable
internal fun SecretPrefRow(
    vm: SettingsViewModel,
    pref: SecretPref,
    title: Int,
    summaryWhenEmpty: Int? = null,
    icon: ImageVector? = settingIcon(title),
    onChanged: (() -> Unit)? = null,
) {
    val state by pref.storedSecret()
    var edit by remember { mutableStateOf(false) }
    val summary = when (val current = state) {
        SecretState.Empty -> summaryWhenEmpty?.let { stringResource(it) } ?: stringResource(R.string.set_not_set)
        is SecretState.Available -> "•".repeat(minOf(current.value.length, 12))
        SecretState.Unavailable -> stringResource(R.string.set_secret_unavailable)
        SecretState.Lost -> stringResource(R.string.set_secret_lost)
    }
    PreferenceItem(stringResource(title), summary, icon, onClick = { edit = true })
    if (edit) {
        val initial = (state as? SecretState.Available)?.value.orEmpty()
        SecretInputDialog(stringResource(title), initial, onConfirm = { vm.set(pref, it.trim()); onChanged?.invoke(); edit = false }, onDismiss = { edit = false })
    }
}

private fun hoursLabel(context: android.content.Context, h: Int): String =
    if (h <= 0) context.getString(R.string.set_off) else context.resources.getQuantityString(R.plurals.set_every_hours, h, h)

private fun formatTime(context: android.content.Context, timeFormat: String, ts: Long): String? =
    if (ts <= 0) null else TimeFormat.formatDateTime(context, timeFormat, ts)

internal fun languageOptions(context: android.content.Context, codes: List<String>, emptyLabel: Int?): List<Pair<String, String>> = buildList {
    if (emptyLabel != null) add("" to context.getString(emptyLabel))
    codes.forEach { c -> add(c to Locale.forLanguageTag(c).getDisplayLanguage(Locale.getDefault()).replaceFirstChar { it.titlecase() }) }
}

internal val LANGS =
    listOf("en", "ru", "uk", "be", "ja", "zh", "ko", "de", "fr", "es", "it", "pt", "pl", "cs", "tr", "ar", "hi", "vi", "id", "th", "nl", "sv")

// endregion

@Composable
internal fun ColumnScope.AppearanceSection(vm: SettingsViewModel) {
    val s = vm.settings
    val mode by s.themeMode.state()
    val dynamic by s.dynamicColor.state()
    val amoled by s.amoled.state()
    val accent by s.accent.state()
    val custom by s.accentCustom.state()
    val dynamicOn = dynamic && Build.VERSION.SDK_INT >= 31
    val yomuAccent = runCatching { Accent.valueOf(accent) }.getOrDefault(Accent.YOMU)

    // Accents first, then the three theme previews on Yomu's own colours: the choice is seen, not read (B2).
    val accentLabel = stringResource(R.string.set_accent)
    SettingsAnchor(accentLabel) { PreferenceHeader(accentLabel) }
    SettingsCard {
        AccentPicker(
            selected = yomuAccent,
            custom = custom,
            amoled = amoled,
            dimmed = dynamicOn,
            onSelect = { vm.set(s.accent, it.name) },
            onCustom = { vm.set(s.accentCustom, it) },
        )
    }
    val accentHint = when {
        dynamicOn -> R.string.set_accent_dynamic_hint
        accent == Accent.YOMU.name -> R.string.set_accent_yomu_hint
        accent == Accent.CLASSIC.name -> R.string.set_accent_classic_hint
        else -> null
    }
    if (accentHint != null) {
        Text(stringResource(accentHint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs))
    }

    SettingsAnchor(stringResource(R.string.set_theme)) {
        Column {
            PreferenceHeader(stringResource(R.string.set_theme))
            ThemeModeCards(
                selected = mode,
                accent = yomuAccent,
                custom = custom,
                amoled = amoled,
                onSelect = { vm.set(s.themeMode, it.name) },
            )
        }
    }
    val order by s.navTabOrder.state()
    val hidden by s.navTabsHidden.state()
    ThemePreview(NavTab.visible(order, hidden), Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s))

    PreferenceHeader(stringResource(R.string.set_interface))
    SettingsCard {
        SwitchPref(vm, s.vividGlassButtons, R.string.set_vivid_glass, R.string.set_vivid_glass_sum)
        SwitchPref(vm, s.dimTopBars, R.string.set_dim_top_bars, R.string.set_dim_top_bars_sum)
        SwitchPref(vm, s.amoled, R.string.set_amoled, R.string.set_amoled_sum)
        if (Build.VERSION.SDK_INT >= 31) SwitchPref(vm, s.dynamicColor, R.string.set_dynamic_color, R.string.set_dynamic_color_sum)
        SwitchPref(vm, s.coverAccentColors, R.string.set_cover_accent, R.string.set_cover_accent_sum)
        var locale by remember { mutableStateOf(AppCompatDelegate.getApplicationLocales().toLanguageTags()) }
        PreferenceChoice(
            stringResource(R.string.set_language),
            listOf(
                "" to stringResource(R.string.set_language_system),
                "en" to "English",
                "ru" to "Русский",
                "de" to "Deutsch",
                "fr" to "Français",
                "es" to "Español",
            ),
            locale.substringBefore(',').substringBefore('-'),
            { tag ->
                locale = tag
                AppCompatDelegate.setApplicationLocales(if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag))
            },
            icon = settingIcon(R.string.set_language),
        )
        ChoicePref(
            vm, s.timeFormat, R.string.set_time_format,
            listOf(
                TimeFormat.SYSTEM to stringResource(R.string.set_time_format_system),
                TimeFormat.HOUR_12 to stringResource(R.string.set_time_format_12),
                TimeFormat.HOUR_24 to stringResource(R.string.set_time_format_24),
            ),
        )
        SwitchPref(vm, s.haptics, R.string.set_haptics)
        SwitchPref(vm, s.reduceMotion, R.string.set_reduce_motion, R.string.set_reduce_motion_sum)
        SwitchPref(vm, s.openLastBookOnStartup, app.yomu.core.ui.R.string.set_open_last_book, app.yomu.core.ui.R.string.set_open_last_book_sum)
        SwitchPref(vm, s.paperPressIndicationEnabled, R.string.set_paper_press, R.string.set_paper_press_sum)
    }
    PreferenceHeader(stringResource(R.string.set_widgets))
    SettingsCard {
        ChoicePref(
            vm,
            s.widgetStyle,
            R.string.set_widget_style,
            listOf(
                "MATERIAL" to stringResource(R.string.set_widget_style_material),
                "GLASS" to stringResource(R.string.set_widget_style_glass),
                "CLEAR" to stringResource(R.string.set_widget_style_clear),
            ),
        )
        ChoicePref(
            vm, s.widgetAudioLayout, R.string.set_audio_widget_layout,
            listOf(
                "TRANSPORT" to stringResource(R.string.set_audio_widget_transport),
                "COVER" to stringResource(R.string.set_audio_widget_cover),
            ),
        )
        SwitchPref(vm, s.widgetAudioCoverBackground, R.string.set_audio_widget_background)
        SwitchPref(vm, s.widgetShowCovers, R.string.set_widget_show_covers, R.string.set_widget_show_covers_sum)
        SwitchPref(vm, s.widgetShowPercent, R.string.set_widget_show_percent, R.string.set_widget_show_percent_sum)
        SwitchPref(vm, s.widgetShowBadges, R.string.set_widget_show_badges, R.string.set_widget_show_badges_sum)
    }
    PreferenceHeader(stringResource(R.string.set_discover_preferences))
    val bannerStyle by s.discoverBannerStyle.state()
    val bannerRotate by s.discoverBannerAutoRotate.state()
    val hideAllCarousels by s.discoverHiddenCarousels.state()
    ChoicePref(
        vm,
        s.discoverBannerStyle,
        R.string.set_discover_banner_style,
        listOf(
            "CARD" to stringResource(R.string.set_discover_style_card),
            "PANELS" to stringResource(R.string.set_discover_style_panels),
            "SPOTLIGHT" to stringResource(R.string.set_discover_style_spotlight),
        ),
    )
    DiscoverBannerPreviewCard(style = bannerStyle, autoRotate = bannerRotate)
    SwitchPref(vm, s.discoverBannerAutoRotate, R.string.set_discover_auto_rotate)
    SwitchPref(vm, s.discoverHiddenCarousels, R.string.set_discover_hide_carousels)
    DiscoverCarouselsControls(vm = vm, s = s, hideAll = hideAllCarousels)

    LocalLauncherIcons.current?.let { launcher ->
        val current by launcher.current.collectAsStateWithLifecycle()
        PreferenceHeader(stringResource(R.string.set_app_icon))
        AppIconPicker(launcher.icons, current, onSelect = launcher::select)
        Text(stringResource(R.string.set_app_icon_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs))
    }
}

@Composable
private fun DiscoverBannerPreviewCard(style: String, autoRotate: Boolean) {
    val previewBrush = Brush.linearGradient(
        listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.tertiaryContainer,
        ),
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
        Text(
            stringResource(R.string.set_discover_preview_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        YomuCard(Modifier.fillMaxWidth()) {
            when (style) {
                "PANELS" -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(84.dp).height(96.dp).background(previewBrush))
                    DiscoverPreviewLabels(autoRotate = autoRotate, modifier = Modifier.weight(1f))
                }
                "SPOTLIGHT" -> Box(Modifier.fillMaxWidth().height(112.dp), contentAlignment = Alignment.BottomStart) {
                    Box(Modifier.fillMaxSize().background(previewBrush).alpha(0.65f))
                    DiscoverPreviewLabels(autoRotate = autoRotate)
                }
                else -> Column {
                    Box(Modifier.fillMaxWidth().height(64.dp).background(previewBrush))
                    DiscoverPreviewLabels(autoRotate = autoRotate)
                }
            }
        }
    }
}

@Composable
private fun DiscoverPreviewLabels(autoRotate: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
        Text(stringResource(R.string.set_discover_preview_title), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            buildString {
                append(stringResource(R.string.set_discover_preview_tags))
                if (autoRotate) {
                    append(" · ")
                    append(stringResource(R.string.set_discover_auto_rotate))
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoverCarouselsControls(
    vm: SettingsViewModel,
    s: app.yomu.core.datastore.AppSettings,
    hideAll: Boolean,
) {
    val disabled by s.discoverDisabledCarousels.state()
    val items = listOf(
        "HERO" to R.string.set_discover_carousel_hero,
        "TRENDING" to R.string.set_discover_carousel_trending,
        "POPULAR" to R.string.set_discover_carousel_popular,
        "NEW" to R.string.set_discover_carousel_new,
        "RECOMMENDED_EXTENSIONS" to R.string.set_discover_carousel_extensions,
    )
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s).alpha(if (hideAll) 0.5f else 1f),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        Text(
            stringResource(R.string.set_discover_carousels_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            items.forEach { (id, labelRes) ->
                val enabled = !hideAll && id !in disabled
                YomuFilterChip(
                    selected = enabled,
                    enabled = !hideAll,
                    onClick = {
                        val next = if (id in disabled) disabled - id else disabled + id
                        vm.set(s.discoverDisabledCarousels, next)
                    },
                    leadingIcon = { Icon(ActionIcons.Check, null, Modifier.size(16.dp)) },
                    showLeadingIconOnlyWhenSelected = true,
                    shape = RoundedCornerShape(Dimens.m),
                    label = { Text(stringResource(labelRes)) },
                )
            }
        }
    }
}

/**
 * "System / Light / Dark" as three small mocks drawn in the picked accent: the selected one carries a check and its
 * name, the others stay quiet. A press answers immediately (B3) and haptics follow the system setting.
 */
@Composable
private fun ThemeModeCards(selected: String, accent: Accent, custom: Long, amoled: Boolean, onSelect: (ThemeMode) -> Unit) {
    val haptic = rememberHaptic()
    val darkNow = isDarkScheme()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        listOf(
            Triple(ThemeMode.SYSTEM, R.string.set_theme_system, darkNow),
            Triple(ThemeMode.LIGHT, R.string.set_theme_light, false),
            Triple(ThemeMode.DARK, R.string.set_theme_dark, true),
        ).forEach { (mode, label, dark) ->
            val scheme = remember(accent, custom, amoled, dark) { schemeFor(accent, dark, amoled && dark, custom) }
            val isSelected = selected == mode.name
            val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Column(
                Modifier.weight(1f)
                    .clip(MaterialTheme.shapes.medium)
                    .pressPulse(interaction, scaleOnPress = true)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f))
                    .border(
                        if (isSelected) 2.dp else 0.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        MaterialTheme.shapes.medium,
                    )
                    .selectable(
                        selected = isSelected,
                        interactionSource = interaction,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        role = Role.RadioButton,
                        onClick = {
                            if (!isSelected) haptic.perform()
                            onSelect(mode)
                        },
                    )
                    .padding(Dimens.s),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                Surface(color = scheme.background, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Dimens.s), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.fillMaxWidth(0.55f).height(8.dp).clip(CircleShape).background(scheme.primary))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(scheme.surfaceVariant))
                        Box(Modifier.fillMaxWidth(0.75f).height(4.dp).clip(CircleShape).background(scheme.surfaceVariant))
                        Box(Modifier.fillMaxWidth(0.35f).height(8.dp).clip(CircleShape).background(scheme.secondary))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isSelected) AnimatedCheckIcon(visible = true, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The launcher icons as the launcher draws them, in the same tiles as the accents above. */
@Composable
private fun AppIconPicker(icons: List<LauncherIcon>, selected: String, onSelect: (String) -> Unit) {
    val haptic = rememberHaptic()
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.s),
        horizontalArrangement = Arrangement.Start,
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        icons.forEach { icon ->
            val isSelected = icon.id == selected
            Column(
                Modifier.width(76.dp).clip(MaterialTheme.shapes.medium)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = {
                        if (!isSelected) haptic.perform()
                        onSelect(icon.id)
                    })
                    .padding(vertical = Dimens.s),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier.size(58.dp)
                        .border(if (isSelected) 2.5.dp else 0.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                        .padding(if (isSelected) 5.dp else 2.dp),
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    LauncherIconImage(icon, Modifier.fillMaxSize())
                    if (isSelected) {
                        Box(
                            Modifier.size(18.dp).clip(CircleShape).background(yomuAccentContainerColor()),
                            contentAlignment = Alignment.Center,
                        ) { AnimatedCheckIcon(visible = true, modifier = Modifier.size(12.dp), tint = yomuAccentContentColor()) }
                    }
                }
                Text(
                    stringResource(icon.label),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A small mock of the library in the current colours: it changes as soon as a theme or an accent is picked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePreview(tabs: List<NavTab>, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = c.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.m), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(width = 52.dp, height = 76.dp).clip(MaterialTheme.shapes.small)
                        .background(Brush.linearGradient(listOf(c.primary, c.tertiary))),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xxs)) {
                    Text(stringResource(R.string.set_preview_book), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.set_preview_meta), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    Box(Modifier.padding(top = Dimens.xs).fillMaxWidth().height(6.dp).clip(CircleShape).background(c.surfaceContainerHighest)) {
                        Box(Modifier.fillMaxWidth(0.42f).height(6.dp).clip(CircleShape).background(c.primary))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().glassAccent().padding(Dimens.s), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.set_preview_continue), color = glassAccentContentColor(), style = MaterialTheme.typography.labelLarge)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                PreviewPill(stringResource(R.string.set_preview_all), selected = true)
                PreviewPill(stringResource(R.string.set_preview_manga), selected = false)
                PreviewPill(stringResource(R.string.set_preview_online), selected = false)
            }
            Row(
                Modifier.fillMaxWidth().glassFinish(GlassFinishRole.Dock, CircleShape).padding(Dimens.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val current = if (NavTab.LIBRARY in tabs) NavTab.LIBRARY else tabs.first()
                tabs.forEach { tab ->
                    val active = current == tab
                    Box(
                        Modifier.weight(1f).height(36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (active) tab.selectedIcon else tab.icon,
                            null,
                            Modifier.size(20.dp),
                            tint = if (active) c.onSurface else c.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewPill(text: String, selected: Boolean) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier = if (selected) {
            Modifier.glassAccent(CircleShape)
        } else {
            Modifier.glassFinish(GlassFinishRole.Search, CircleShape)
        },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) glassAccentContentColor() else c.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
        )
    }
}

/**
 * Accent swatches drawn in the colour each accent really gets in the current theme, with their names; "Custom" adds
 * hue and saturation sliders (saved when a slider is released).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccentPicker(selected: Accent, custom: Long, amoled: Boolean, dimmed: Boolean, onSelect: (Accent) -> Unit, onCustom: (Long) -> Unit) {
    val dark = isDarkScheme()
    val (h0, s0) = remember(custom) { hueSaturation(custom) }
    var hue by remember(custom) { mutableFloatStateOf(h0) }
    var sat by remember(custom) { mutableFloatStateOf(s0.coerceIn(SAT_MIN, SAT_MAX)) }
    val customArgb = Color.hsl(hue, sat, 0.6f).toArgb().toLong() and 0xFFFFFFFFL
    val swatchWidth = (76f * LocalDensity.current.fontScale.coerceIn(1f, 1.7f)).dp
    val swatches = remember(dark, amoled, customArgb) {
        Accent.entries.associateWith { schemeFor(it, dark, amoled, customArgb).primary }
    }
    FlowRow(
        Modifier.fillMaxWidth().alpha(if (dimmed) 0.45f else 1f).padding(horizontal = Dimens.s),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        Accent.entries.forEach { a ->
            val isSelected = a == selected
            val name = stringResource(a.label())
            Column(
                Modifier.width(swatchWidth).clip(MaterialTheme.shapes.medium)
                    .background(if (isSelected) MaterialTheme.colorScheme.glassSelection() else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(a) })
                    .padding(vertical = Dimens.s),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val color = swatches.getValue(a)
                val inset = animateDpAsState(
                    if (isSelected) 5.dp else 0.dp, motionSpec(tween(380)), label = "accent-rim",
                )
                Box(
                    Modifier.size(46.dp)
                        .border(inset.value / 2, if (inset.value > 0.dp) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                        .padding(inset.value)
                        .clip(CircleShape)
                        .background(
                            if (a == Accent.CUSTOM) {
                                Brush.sweepGradient(listOf(Color(0xFFE57373), Color(0xFFFFD54F), Color(0xFF81C784), Color(0xFF4FC3F7), Color(0xFF9575CD), Color(0xFFE57373)))
                            } else {
                                SolidColor(color)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (a == Accent.CUSTOM) Box(Modifier.size(24.dp).clip(CircleShape).background(color))
                    when {
                        isSelected && a != Accent.CUSTOM -> AnimatedCheckIcon(visible = true, modifier = Modifier.size(22.dp), tint = markOn(color))
                        // Yomu's own palette carries its mark: 読 ("read").
                        a == Accent.YOMU -> Text("読", color = markOn(color), fontFamily = FontFamily.Serif, style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(
                    name,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = Dimens.xxs),
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (selected == Accent.CUSTOM && !dimmed) {
        val save = { onCustom(Color.hsl(hue, sat, 0.6f).toArgb().toLong() and 0xFFFFFFFFL) }
        GradientSlider(
            title = stringResource(R.string.set_accent_hue),
            value = hue,
            range = 0f..359f,
            brush = Brush.horizontalGradient((0..6).map { Color.hsl(it * 60f % 360f, sat, 0.6f) }),
            label = "${hue.toInt()}°",
            onChange = { hue = it },
            onDone = save,
        )
        GradientSlider(
            title = stringResource(R.string.set_accent_saturation),
            value = sat,
            range = SAT_MIN..SAT_MAX,
            brush = Brush.horizontalGradient(listOf(Color.hsl(hue, SAT_MIN, 0.6f), Color.hsl(hue, SAT_MAX, 0.6f))),
            label = "${(sat * 100).toInt()}%",
            onChange = { sat = it },
            onDone = save,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GradientSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    brush: Brush,
    label: String,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        ExpressiveSlider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onDone,
            valueRange = range,
            valueLabel = { label },
            showValueBadge = false,
            trackBrush = brush,
            trackHeight = 14.dp,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

private fun Accent.label(): Int = when (this) {
    Accent.YOMU -> R.string.set_accent_yomu
    Accent.PURPLE -> R.string.set_accent_purple
    Accent.INDIGO -> R.string.set_accent_indigo
    Accent.BLUE -> R.string.set_accent_blue
    Accent.TEAL -> R.string.set_accent_teal
    Accent.GREEN -> R.string.set_accent_green
    Accent.ORANGE -> R.string.set_accent_orange
    Accent.RED -> R.string.set_accent_red
    Accent.PINK -> R.string.set_accent_pink
    Accent.CLASSIC -> R.string.set_accent_classic
    Accent.CUSTOM -> R.string.set_accent_custom
}

/** Dark ink on light swatches, white on dark ones. */
private fun markOn(color: Color): Color = if (color.luminance() > 0.4f) Color(0xFF1A1530) else Color.White

private const val SAT_MIN = 0.18f
private const val SAT_MAX = 0.72f

@Composable
internal fun ColumnScope.LibrarySection(vm: SettingsViewModel) {
    val s = vm.settings
    val folders by s.scanFolders.state()
    var removeFolder by remember { mutableStateOf<String?>(null) }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(vm::addScanFolder) }
    val currentLayout by s.libraryLayout.state()
    val headerStyle by s.libraryHeaderStyle.state()
    val resume by s.showContinueReading.state()
    val mixed by s.libraryUnified.state()

    PreferenceHeader(stringResource(R.string.set_lib_group_display))
    SettingsCard {
        ChoicePref(
            vm = vm,
            pref = s.libraryLayout,
            title = R.string.set_lib_layout,
            options = listOf(
                LibraryLayout.GRID to stringResource(R.string.set_lib_layout_grid),
                LibraryLayout.COMPACT_GRID to stringResource(R.string.set_lib_layout_cover_grid),
                LibraryLayout.DETAILED_LIST to stringResource(R.string.set_lib_layout_detailed_list),
                LibraryLayout.LIST to stringResource(R.string.set_lib_layout_list),
            ),
            after = { s.libraryGrid.set(s.libraryLayout.get().isGrid) },
        )
        if (currentLayout.isGrid) {
            val auto = stringResource(R.string.set_auto)
            IntSliderPref(vm, s.gridColumns, R.string.set_columns, 0..6, label = { if (it == 0) auto else it.toString() })
        }
        ChoicePref(vm, s.libraryCoverBadge, R.string.set_cover_badge, listOf(
            LibraryCoverBadge.ICON to stringResource(R.string.set_badge_icon),
            LibraryCoverBadge.TYPE to stringResource(R.string.set_badge_type),
            LibraryCoverBadge.FORMAT to stringResource(R.string.set_badge_format),
            LibraryCoverBadge.ICON_FORMAT to stringResource(R.string.set_badge_both),
            LibraryCoverBadge.NONE to stringResource(R.string.set_badge_none),
        ))
        SwitchPref(vm, s.libraryShowAuthor, R.string.set_lib_show_author)
        SwitchPref(vm, s.libraryShowProgress, R.string.set_lib_show_progress)
        SwitchPref(vm, s.libraryShowUnreadBadge, R.string.set_lib_show_unread)
        SwitchPref(vm, s.hideCovers, R.string.set_hide_covers, R.string.set_hide_covers_sum)
    }

    PreferenceHeader(stringResource(R.string.set_lib_group_sections))
    SettingsCard {
        ChoicePref(
            vm = vm,
            pref = s.libraryHeaderStyle,
            title = R.string.set_lib_header_style,
            options = listOf(
                LibraryHeaderStyle.FOCUS to stringResource(R.string.set_lib_header_focus),
                LibraryHeaderStyle.SEPARATE to stringResource(R.string.set_lib_header_separate),
            ),
        )
        SwitchPref(vm, s.showContinueReading, R.string.set_show_continue)
        if (resume) SwitchPref(vm, s.libraryRecentRow, R.string.set_lib_recent)
        if (headerStyle == LibraryHeaderStyle.SEPARATE) {
            SwitchPref(vm, s.libraryCompactPins, R.string.set_lib_compact)
        }
        SwitchPref(vm, s.libraryMovingControls, R.string.set_lib_move)
        SwitchPref(vm, s.libraryUnified, R.string.set_lib_unified)
        if (!mixed) {
            SwitchPref(vm, s.libraryShelfHidden, R.string.set_catalog_shelf, R.string.set_catalog_shelf_sum, inverted = true)
        }
    }

    PreferenceHeader(stringResource(R.string.set_lib_group_files))
    SettingsCard {
        ChoicePref(vm, s.importMode, R.string.set_import_mode, listOf(
            "COPY" to stringResource(R.string.set_import_copy),
            "LINK" to stringResource(R.string.set_import_link),
        ))
        SwitchPref(vm, s.askDeleteFiles, R.string.set_ask_delete)
    }
    PreferenceHeader(stringResource(R.string.set_folders))
    SettingsCard {
        folders.sorted().forEach { f ->
            PreferenceItem(
                title = android.net.Uri.decode(f.substringAfterLast("/tree/").substringAfterLast(':').ifBlank { f }),
                summary = android.net.Uri.decode(f.substringAfterLast("/tree/")),
                icon = Icons.Filled.Folder,
                trailing = { GlassIconButton(onClick = { removeFolder = f }) { Icon(ActionIcons.Delete, stringResource(CoreR.string.delete)) } },
            )
        }
        PreferenceItem(stringResource(R.string.set_add_folder), stringResource(R.string.set_add_folder_sum), settingIcon(R.string.set_add_folder), onClick = { pick.launch(null) })
        SwitchPref(vm, s.autoScan, R.string.set_auto_scan, R.string.set_auto_scan_sum, after = { vm.rescheduleScan() })
        val context = LocalContext.current
        ChoicePref(vm, s.autoScanHours, R.string.set_scan_interval, listOf(1, 6, 12, 24, 48).map { it to hoursLabel(context, it) }, after = { vm.rescheduleScan() })
        PreferenceItem(stringResource(R.string.set_scan_now), onClick = vm::scanNow, icon = settingIcon(R.string.set_scan_now))
    }
    // A missing SAF root is "temporarily unavailable", not "the library is empty": report it and keep every entry.
    val lastScan by vm.lastScan.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadLastScan() }
    lastScan?.let { report ->
        Text(
            stringResource(R.string.set_scan_last, report.added),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
        )
        report.unavailable.forEach { folder ->
            val reason = folder.reason
            Text(
                if (reason.isNullOrBlank()) stringResource(R.string.set_scan_unavailable, folder.name)
                else stringResource(R.string.set_scan_unavailable_reason, folder.name, reason),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
            )
        }
    }
    removeFolder?.let { f ->
        ConfirmDialog(stringResource(R.string.set_remove_folder), android.net.Uri.decode(f), stringResource(CoreR.string.delete), onConfirm = { vm.removeScanFolder(f) }, onDismiss = { removeFolder = null }, destructive = true)
    }
}

@Composable
internal fun ColumnScope.ProfileSection(vm: SettingsViewModel) {
    val s = vm.settings
    PreferenceHeader(stringResource(R.string.set_profile_blocks))
    SettingsCard {
        SwitchPref(vm, s.profileShowStats, R.string.set_profile_stats, R.string.set_profile_stats_sum)
        SwitchPref(vm, s.profileShowMilestones, R.string.set_profile_milestones, R.string.set_profile_milestones_sum)
        SwitchPref(vm, s.profileShowTop, R.string.set_profile_top, R.string.set_profile_top_sum)
        SwitchPref(vm, s.profileShowRecent, R.string.set_profile_recent, R.string.set_profile_recent_sum)
        SwitchPref(vm, s.profileShowShare, R.string.set_profile_share, R.string.set_profile_share_sum)
    }
}

@Composable
internal fun ColumnScope.ReaderSection(vm: SettingsViewModel, links: SettingsLinks) {
    val s = vm.settings
    val context = LocalContext.current
    val locale = remember(context) { TimeFormat.numberLocale(context) }
    val c by s.commonReader.state()
    val t by s.textSettings.state()
    PreferenceHeader(stringResource(R.string.set_reader_general))
    SettingsCard {
        PreferenceSwitch(stringResource(R.string.set_fullscreen), c.fullscreen, { v -> vm.update(s.commonReader) { it.copy(fullscreen = v) } }, stringResource(R.string.set_fullscreen_sum), icon = settingIcon(R.string.set_fullscreen))
        PreferenceSwitch(
            stringResource(CoreR.string.reader_transparent_bars),
            c.transparentBars,
            { enabled -> vm.update(s.commonReader) { it.copy(transparentBars = enabled) } },
            summary = stringResource(CoreR.string.reader_transparent_bars_summary),
            icon = Icons.Outlined.Layers,
        )
        PreferenceSwitch(
            stringResource(CoreR.string.reader_bars_follow_page),
            c.barsFollowPage,
            { enabled -> vm.update(s.commonReader) { it.copy(barsFollowPage = enabled) } },
            summary = stringResource(CoreR.string.reader_bars_follow_page_summary),
            icon = Icons.Outlined.Layers,
        )
        PreferenceSwitch(stringResource(R.string.set_cutout), c.drawUnderCutout, { v -> vm.update(s.commonReader) { it.copy(drawUnderCutout = v) } }, stringResource(R.string.set_cutout_sum), icon = settingIcon(R.string.set_cutout))
        PreferenceSwitch(stringResource(R.string.set_tap_turn), c.tapToTurn, { v -> vm.update(s.commonReader) { it.copy(tapToTurn = v) } }, stringResource(R.string.set_tap_turn_sum), icon = settingIcon(R.string.set_tap_turn))
        PreferenceSwitch(stringResource(R.string.set_volume_keys), c.volumeKeys, { v -> vm.update(s.commonReader) { it.copy(volumeKeys = v) } }, stringResource(R.string.set_volume_keys_sum), icon = settingIcon(R.string.set_volume_keys))
        PreferenceChoice(
            stringResource(R.string.set_screen_timeout),
            ScreenTimeout.entries.map { it to timeoutLabel(it) },
            c.screenTimeout,
            { v -> vm.update(s.commonReader) { it.copy(screenTimeout = v) } },
            icon = settingIcon(R.string.set_screen_timeout),
            summary = stringResource(R.string.set_screen_timeout_sum),
        )
        PreferenceChoice(
            stringResource(R.string.set_orientation),
            listOf(
                ReaderOrientation.AUTO to stringResource(R.string.set_orientation_auto),
                ReaderOrientation.PORTRAIT to stringResource(R.string.set_orientation_portrait),
                ReaderOrientation.LANDSCAPE to stringResource(R.string.set_orientation_landscape),
                ReaderOrientation.LOCKED to stringResource(R.string.set_orientation_locked),
            ),
            c.orientation,
            { v -> vm.update(s.commonReader) { it.copy(orientation = v) } },
            icon = settingIcon(R.string.set_orientation),
            summary = stringResource(R.string.set_orientation_sum),
        )
        val never = stringResource(R.string.set_never)
        SliderSetting(
            stringResource(R.string.set_autohide), c.autoHideMenuSeconds.toFloat(), 0f..10f, steps = 9,
            label = { if (it < 1f) never else "${it.toInt()} s" }, icon = settingIcon(R.string.set_autohide),
            summary = stringResource(R.string.set_autohide_sum),
        ) { v ->
            vm.update(s.commonReader) { it.copy(autoHideMenuSeconds = v.toInt()) }
        }
        SwitchPref(vm, s.showReadingStats, R.string.set_reading_stats, R.string.set_reading_stats_sum)
        PreferenceItem(stringResource(R.string.set_open_stats), onClick = links.onOpenStats, icon = settingIcon(R.string.set_open_stats))
    }

    PreferenceHeader(stringResource(R.string.set_reader_text))
    SettingsCard {
        SliderSetting(
            stringResource(R.string.set_font_size), t.fontSizePercent.toFloat(), 50f..250f, steps = 39,
            label = { "${it.toInt()}%" }, icon = settingIcon(R.string.set_font_size), summary = stringResource(R.string.set_font_size_sum),
        ) { v ->
            vm.update(s.textSettings) { it.copy(fontSizePercent = v.toInt()) }
        }
        SliderSetting(
            stringResource(R.string.set_line_height), t.lineHeight, 1f..2.5f, steps = 14,
            label = { String.format(locale, "%.1f", it) }, icon = settingIcon(R.string.set_line_height), summary = stringResource(R.string.set_line_height_sum),
        ) { v ->
            vm.update(s.textSettings) { it.copy(lineHeight = v) }
        }
        SliderSetting(
            stringResource(R.string.set_margins), t.marginHorizontal.toFloat(), 0f..80f, steps = 15,
            label = { "${it.toInt()} dp" }, icon = settingIcon(R.string.set_margins), summary = stringResource(R.string.set_margins_sum),
        ) { v ->
            vm.update(s.textSettings) { it.copy(marginHorizontal = v.toInt()) }
        }
    }
    SettingsCard {
        PreferenceChoice(
            stringResource(R.string.set_reader_theme),
            ReaderTheme.entries.filter { it != ReaderTheme.CUSTOM }.map { it to readerThemeLabel(it) },
            t.theme,
            { v -> vm.update(s.textSettings) { it.copy(theme = v) } },
            icon = settingIcon(R.string.set_reader_theme),
            summary = stringResource(R.string.set_reader_theme_sum),
        )
        PreferenceSwitch(stringResource(R.string.set_paged), t.paged, { v -> vm.update(s.textSettings) { it.copy(paged = v) } }, stringResource(R.string.set_paged_sum), icon = settingIcon(R.string.set_paged))
        PreferenceSwitch(stringResource(R.string.set_chapter_buttons), t.chapterButtons, { v -> vm.update(s.textSettings) { it.copy(chapterButtons = v) } }, stringResource(R.string.set_chapter_buttons_sum), icon = settingIcon(R.string.set_chapter_buttons))
        PreferenceSwitch(stringResource(R.string.set_overscroll_pull), t.overscrollChapterPull, { v -> vm.update(s.textSettings) { it.copy(overscrollChapterPull = v) } }, stringResource(R.string.set_overscroll_pull_sum), icon = settingIcon(R.string.set_overscroll_pull))
        SwitchPref(vm, s.docxPageLayout, R.string.set_docx_pages, R.string.set_docx_pages_sum)
        PreferenceSwitch(stringResource(R.string.set_hyphenation), t.hyphenation, { v -> vm.update(s.textSettings) { it.copy(hyphenation = v) } }, stringResource(R.string.set_hyphenation_sum), icon = settingIcon(R.string.set_hyphenation))
        PreferenceSwitch(stringResource(R.string.set_bionic_reading), t.bionicReading, { v -> vm.update(s.textSettings) { it.copy(bionicReading = v) } }, stringResource(R.string.set_bionic_reading_sum), icon = settingIcon(R.string.set_bionic_reading))
        PreferenceChoice(
            title = stringResource(R.string.set_header_redundancy),
            options = listOf(
                HeaderRedundancy.OFF to stringResource(R.string.set_header_redundancy_off),
                HeaderRedundancy.NUMBER to stringResource(R.string.set_header_redundancy_number),
                HeaderRedundancy.NAME to stringResource(R.string.set_header_redundancy_name),
                HeaderRedundancy.BOTH to stringResource(R.string.set_header_redundancy_both),
            ),
            selected = t.removeHeaderRedundancy,
            onSelect = { v -> vm.update(s.textSettings) { it.copy(removeHeaderRedundancy = v) } },
            icon = settingIcon(R.string.set_header_redundancy),
        )
        PreferenceSwitch(stringResource(R.string.set_publisher_styles), t.publisherStyles, { v -> vm.update(s.textSettings) { it.copy(publisherStyles = v) } }, stringResource(R.string.set_publisher_styles_sum), icon = settingIcon(R.string.set_publisher_styles))
        PreferenceSwitch(stringResource(R.string.set_highlight_words), t.highlightSavedWords, { v -> vm.update(s.textSettings) { it.copy(highlightSavedWords = v) } }, stringResource(R.string.set_highlight_words_sum), icon = settingIcon(R.string.set_highlight_words))
    }

    PreferenceHeader(stringResource(R.string.set_reader_gestures))
    SettingsCard {
        ChoicePref(vm, s.wordTap, R.string.set_word_tap, listOf(
            WordTapGesture.OFF to stringResource(R.string.set_off),
            WordTapGesture.SINGLE_TAP to stringResource(R.string.set_single_tap),
            WordTapGesture.DOUBLE_TAP to stringResource(R.string.set_double_tap),
        ))
        val engine by s.webSearch.state()
        ChoicePref(vm, s.webSearch, R.string.set_web_search, listOf(
            WebSearchEngine.GOOGLE to "Google",
            WebSearchEngine.DUCKDUCKGO to "DuckDuckGo",
            WebSearchEngine.YANDEX to "Yandex",
            WebSearchEngine.WIKIPEDIA to "Wikipedia",
            WebSearchEngine.CUSTOM to stringResource(R.string.set_custom),
        ))
        if (engine == WebSearchEngine.CUSTOM) TextPref(vm, s.customSearchUrl, R.string.set_custom_search_url, summaryWhenEmpty = R.string.set_custom_search_url_sum)
        // Selected words can go to an installed dictionary app instead of the in-app dictionary.
        ChoicePref(
            vm, s.dictionaryApp, R.string.set_dictionary_app,
            listOf(
                DictionaryApp.SYSTEM to stringResource(R.string.set_dictionary_system),
                DictionaryApp.LINGVO to "Lingvo",
                DictionaryApp.COLORDICT to "ColorDict",
                DictionaryApp.GOLDENDICT to "GoldenDict",
            ),
        )
    }

    PreferenceHeader(stringResource(R.string.set_tts))
    SettingsCard {
        SliderSetting(
            stringResource(R.string.set_tts_speed), c.ttsSpeed, 0.5f..2.5f, steps = 19,
            label = { String.format(locale, "%.1f×", it) }, icon = settingIcon(R.string.set_tts_speed),
            summary = stringResource(R.string.set_tts_speed_sum),
        ) { v ->
            vm.update(s.commonReader) { it.copy(ttsSpeed = v) }
        }
        SliderSetting(
            stringResource(R.string.set_tts_pitch), c.ttsPitch, 0.5f..2f, steps = 14,
            label = { String.format(locale, "%.1f", it) }, icon = settingIcon(R.string.set_tts_pitch),
            summary = stringResource(R.string.set_tts_pitch_sum),
        ) { v ->
            vm.update(s.commonReader) { it.copy(ttsPitch = v) }
        }
    }
    val pronRaw by s.ttsPronunciationRulesJson.state()
    val skipRaw by s.ttsSkipRulesJson.state()
    val voicesRaw by s.ttsLanguageVoicesJson.state()
    val totalRules = remember(pronRaw, skipRaw) {
        decodeSettingsTtsRules(pronRaw).size + decodeSettingsTtsRules(skipRaw).size
    }
    val voiceSlots = remember(voicesRaw) { TtsVoiceSlots.decode(voicesRaw) }
    var ttsRulesOpen by rememberSaveable { mutableStateOf(false) }
    var ttsVoicesOpen by rememberSaveable { mutableStateOf(false) }

    SettingsCard {
        PreferenceItem(
            title = stringResource(R.string.set_tts_rules),
            summary = if (totalRules == 0) {
                stringResource(R.string.set_tts_rules_sum)
            } else {
                pluralStringResource(R.plurals.set_tts_rules_count, totalRules, totalRules)
            },
            icon = settingIcon(R.string.set_tts_rules),
            onClick = { ttsRulesOpen = true },
        )
        PreferenceItem(
            title = stringResource(R.string.set_tts_voices),
            summary = if (voiceSlots.isEmpty()) {
                stringResource(R.string.set_tts_voices_sum_default)
            } else {
                pluralStringResource(R.plurals.set_tts_voices_count, voiceSlots.size, voiceSlots.size)
            },
            icon = settingIcon(R.string.set_tts_voices),
            onClick = { ttsVoicesOpen = true },
        )
        PreferenceItem(
            title = stringResource(R.string.set_tts_install),
            summary = stringResource(R.string.set_tts_install_sum),
            icon = settingIcon(R.string.set_tts_install),
            onClick = { openSystemTtsVoiceInstall(context) },
        )
    }
    if (ttsRulesOpen) SettingsTtsRulesDialog(s, onDismiss = { ttsRulesOpen = false })
    if (ttsVoicesOpen) SettingsTtsVoicesDialog(s, onDismiss = { ttsVoicesOpen = false })
}

@Composable
private fun timeoutLabel(t: ScreenTimeout): String = when (t) {
    ScreenTimeout.SYSTEM -> stringResource(R.string.set_timeout_system)
    ScreenTimeout.ALWAYS -> stringResource(R.string.set_timeout_always)
    else -> stringResource(R.string.set_minutes, t.minutes)
}

@Composable
private fun readerThemeLabel(t: ReaderTheme): String = stringResource(
    when (t) {
        ReaderTheme.LIGHT -> R.string.set_rtheme_light
        ReaderTheme.SEPIA -> R.string.set_rtheme_sepia
        ReaderTheme.GRAY -> R.string.set_rtheme_gray
        ReaderTheme.DARK -> R.string.set_rtheme_dark
        ReaderTheme.BLACK -> R.string.set_rtheme_black
        ReaderTheme.CUSTOM -> R.string.set_custom
    },
)

@Composable
internal fun ColumnScope.MangaSection(vm: SettingsViewModel) {
    val s = vm.settings
    val m by s.mangaSettings.state()
    val p by s.pdfSettings.state()
    val updateManga: MangaSettingsUpdate = { transform -> vm.update(s.mangaSettings, transform) }
    SettingsCard {
        MangaPageSettings(m, updateManga)
        MangaControlSettings(m, updateManga)
        SwitchPref(vm, s.skipFractionalChapters, R.string.set_skip_fractional_chapters, R.string.set_skip_fractional_chapters_sum)
    }

    PreferenceHeader("PDF")
    SettingsCard {
        PreferenceChoice(
            stringResource(R.string.set_pdf_mode),
            listOf(
                PdfMode.SCROLL to stringResource(R.string.set_pdf_scroll),
                PdfMode.PAGED to stringResource(R.string.set_pdf_paged),
                PdfMode.DUAL to stringResource(R.string.set_pdf_dual),
            ),
            p.mode,
            { v -> vm.update(s.pdfSettings) { it.copy(mode = v) } },
            icon = settingIcon(R.string.set_pdf_mode),
        )
        PreferenceSwitch(stringResource(R.string.set_pdf_night), p.night, { v -> vm.update(s.pdfSettings) { it.copy(night = v) } }, icon = settingIcon(R.string.set_pdf_night))
        PreferenceSwitch(stringResource(R.string.set_pdf_autocrop), p.autoCrop, { v -> vm.update(s.pdfSettings) { it.copy(autoCrop = v) } }, icon = settingIcon(R.string.set_pdf_autocrop))
        SwitchPref(vm, s.pdfWriteAnnotations, R.string.set_pdf_write_annotations, R.string.set_pdf_write_annotations_sum)
    }

    PreferenceHeader(stringResource(R.string.set_ocr))
    ChoicePref(vm, s.ocrLanguage, R.string.set_ocr_language, listOf(
        "ja" to "日本語", "zh" to "中文", "ko" to "한국어", "latin" to stringResource(R.string.set_ocr_latin),
    ))
}

@Composable
internal fun ColumnScope.TranslationSection(vm: SettingsViewModel, links: SettingsLinks) {
    val s = vm.settings
    val context = LocalContext.current
    val engine by s.onlineEngine.state()
    val translationService = org.koin.compose.koinInject<app.yomu.data.translation.TranslationService>()
    val cacheCount by translationService.observeCacheSize().collectAsStateWithLifecycle(0)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var testStatus by remember(engine) { mutableStateOf<String?>(null) }
    var testing by remember(engine) { mutableStateOf(false) }
    var deeplUsage by remember(engine) { mutableStateOf<String?>(null) }
    var llmModels by remember(engine) { mutableStateOf<List<String>?>(null) }

    SettingsCard {
        ChoicePref(vm, s.translationMode, R.string.set_translation_mode, listOf(
            TranslationMode.OFFLINE_FIRST to stringResource(R.string.set_mode_offline_first),
            TranslationMode.OFFLINE_ONLY to stringResource(R.string.set_mode_offline),
            TranslationMode.ONLINE_ONLY to stringResource(R.string.set_mode_online),
        ))
        ChoicePref(vm, s.onlineEngine, R.string.set_engine, listOf(
            "google" to "Google Translate",
            "deepl" to "DeepL",
            "libre" to "LibreTranslate",
            "llm" to stringResource(R.string.set_engine_llm),
        ))
        ChoicePref(vm, s.targetLang, R.string.set_target_lang, languageOptions(context, LANGS, R.string.set_system_language))
        ChoicePref(vm, s.sourceLang, R.string.set_source_lang, languageOptions(context, LANGS, R.string.set_auto_detect))
        ChoicePref(vm, s.ocrLanguage, R.string.set_ocr_language, listOf(
            "ja" to "日本語", "zh" to "中文", "ko" to "한국어", "latin" to stringResource(R.string.set_ocr_latin),
        ))
        TextPref(vm, s.translationContext, R.string.set_translation_context, multiline = true)
    }
    when (engine) {
        "deepl" -> SettingsCard {
            val resources = androidx.compose.ui.platform.LocalResources.current
            SecretPrefRow(vm, s.deeplKey, R.string.set_deepl_key)
            PreferenceItem(
                stringResource(R.string.set_deepl_usage),
                deeplUsage,
                onClick = {
                    scope.launch {
                        val u = translationService.fetchDeepLUsage()
                        deeplUsage = if (u != null) resources.getString(R.string.set_deepl_usage_value, u.characterCount, u.characterLimit)
                        else resources.getString(R.string.set_translation_test_fail, "API")
                    }
                },
            )
            PreferenceItem(
                stringResource(R.string.set_translation_test),
                testStatus,
                enabled = !testing,
                onClick = {
                    testing = true
                    scope.launch {
                        testStatus = runCatching {
                            val (ms, res) = translationService.testConnection("deepl")
                            resources.getString(R.string.set_translation_test_ok, ms, res)
                        }.getOrElse { resources.getString(R.string.set_translation_test_fail, it.message ?: it.javaClass.simpleName) }
                        testing = false
                    }
                },
            )
        }
        "libre" -> SettingsCard {
            val resources = androidx.compose.ui.platform.LocalResources.current
            TextPref(vm, s.libreUrl, R.string.set_libre_url)
            SecretPrefRow(vm, s.libreKey, R.string.set_libre_key)
            PreferenceItem(
                stringResource(R.string.set_translation_test),
                testStatus,
                enabled = !testing,
                onClick = {
                    testing = true
                    scope.launch {
                        testStatus = runCatching {
                            val (ms, res) = translationService.testConnection("libre")
                            resources.getString(R.string.set_translation_test_ok, ms, res)
                        }.getOrElse { resources.getString(R.string.set_translation_test_fail, it.message ?: it.javaClass.simpleName) }
                        testing = false
                    }
                },
            )
        }
        "llm" -> SettingsCard {
            val resources = androidx.compose.ui.platform.LocalResources.current
            Column(Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                Text(stringResource(R.string.set_llm_presets), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val presets = listOf(
                    Triple("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
                    Triple("OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-2.5-flash"),
                    Triple("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
                    Triple("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash"),
                    Triple("Ollama", "http://127.0.0.1:11434/v1", "qwen2.5:7b"),
                    Triple("LM Studio", "http://192.168.1.2:1234/v1", "local-model"),
                )
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    presets.forEach { (label, url, model) ->
                        app.yomu.core.ui.components.YomuAssistChip(
                            onClick = {
                                vm.set(s.llmUrl, url)
                                vm.set(s.llmModel, model)
                            },
                            label = { Text(label) },
                        )
                    }
                }
            }
            TextPref(vm, s.llmUrl, R.string.set_llm_url)
            SecretPrefRow(vm, s.llmKey, R.string.set_llm_key)
            TextPref(vm, s.llmModel, R.string.set_llm_model)
            PreferenceItem(
                stringResource(R.string.set_llm_load_models),
                llmModels?.let { if (it.isEmpty()) stringResource(R.string.set_llm_models_empty) else "${it.size}" },
                onClick = {
                    scope.launch { llmModels = translationService.fetchLlmModels() }
                },
            )
            llmModels?.takeIf { it.isNotEmpty() }?.let { list ->
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    list.take(12).forEach { m ->
                        app.yomu.core.ui.components.YomuAssistChip(
                            onClick = { vm.set(s.llmModel, m); llmModels = null },
                            label = { Text(m, maxLines = 1) },
                        )
                    }
                }
            }
            TextPref(vm, s.llmPrompt, R.string.set_llm_prompt, multiline = true)
            PreferenceItem(
                stringResource(R.string.set_translation_test),
                testStatus,
                enabled = !testing,
                onClick = {
                    testing = true
                    scope.launch {
                        testStatus = runCatching {
                            val (ms, res) = translationService.testConnection("llm")
                            resources.getString(R.string.set_translation_test_ok, ms, res)
                        }.getOrElse { resources.getString(R.string.set_translation_test_fail, it.message ?: it.javaClass.simpleName) }
                        testing = false
                    }
                },
            )
        }
    }
    Text(stringResource(R.string.set_online_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs))
    TranslationConsentSettings()
    SettingsCard {
        SwitchPref(vm, s.translationCache, R.string.set_translation_cache)
        PreferenceItem(
            stringResource(R.string.set_translation_cache_clear),
            androidx.compose.ui.res.pluralStringResource(R.plurals.set_translation_cache_entries, cacheCount, cacheCount),
            enabled = cacheCount > 0,
            onClick = { scope.launch { translationService.clearCache() } },
        )
        PreferenceItem(
            stringResource(R.string.set_ocr_cache_clear),
            onClick = { scope.launch { translationService.clearOcrCache() } },
        )
        SwitchPref(vm, s.modelsWifiOnly, R.string.set_models_wifi)
        PreferenceItem(stringResource(R.string.set_language_packs), stringResource(R.string.set_language_packs_sum), onClick = links.onOpenLanguagePacks, icon = settingIcon(R.string.set_language_packs))
    }

    PreferenceHeader(stringResource(R.string.set_dictionary))
    SettingsCard {
        SwitchPref(vm, s.onlineDictionary, R.string.set_online_dictionary, R.string.set_online_dictionary_sum)
        ChoicePref(vm, s.dictionaryLang, R.string.set_dictionary_lang, languageOptions(context, LANGS, R.string.set_system_language))
        PreferenceItem(stringResource(R.string.set_dictionaries), stringResource(R.string.set_dictionaries_sum), onClick = links.onOpenDictionaries, icon = settingIcon(R.string.set_dictionaries))
    }

    // N04: building an index is explicit and off by default; title search stays a title search without it.
    PreferenceHeader(stringResource(R.string.set_text_search))
    SwitchPref(vm, s.fulltextIndex, R.string.set_fulltext_index, R.string.set_fulltext_index_sum)

    PreferenceHeader(stringResource(R.string.set_words))
    SettingsCard {
        IntSliderPref(vm, s.dailyGoal, R.string.set_daily_goal, 5..100, step = 5)
        val reminder by s.reminderEnabled.state()
        val notifyDisabled by s.notifyDisabled.state()
        val hour by s.reminderHour.state()
        val minute by s.reminderMinute.state()
        var pickTime by remember { mutableStateOf(false) }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) vm.set(s.reminderEnabled, true) { vm.rescheduleReminder() }
        }
        val remindersMuted = app.yomu.data.work.NotifyKind.REMINDERS.name in notifyDisabled
        val reminderSummary = stringResource(R.string.set_reminder_sum) +
            if (reminder && remindersMuted) " · " + stringResource(R.string.set_notify_muted) else ""
        PreferenceSwitch(stringResource(R.string.set_reminder), reminder, { on ->
            if (on && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else vm.set(s.reminderEnabled, on) { vm.rescheduleReminder() }
        }, reminderSummary, icon = settingIcon(R.string.set_reminder))
        PreferenceItem(stringResource(R.string.set_reminder_time), String.format(Locale.getDefault(), "%02d:%02d", hour, minute), enabled = reminder, onClick = { pickTime = true }, icon = settingIcon(R.string.set_reminder_time))
        if (pickTime) {
            TimeDialog(hour, minute, onDismiss = { pickTime = false }) { h, m ->
                vm.set(s.reminderHour, h)
                vm.set(s.reminderMinute, m) { vm.rescheduleReminder() }
                pickTime = false
            }
        }
    }
    val modes by s.reviewModes.state()
    PreferenceHeader(stringResource(R.string.set_review_modes))
    SettingsCard {
        listOf(
            "WORD_TO_TRANSLATION" to R.string.set_review_word,
            "TRANSLATION_TO_WORD" to R.string.set_review_translation,
            "CLOZE" to R.string.set_review_cloze,
        ).forEachIndexed { index, (key, label) ->
            if (index > 0) androidx.compose.material3.HorizontalDivider(
                modifier = Modifier.padding(horizontal = Dimens.l),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            )
            val checked = key in modes
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .toggleable(value = checked, role = Role.Checkbox) {
                        vm.update(s.reviewModes) { if (key in it && it.size > 1) it - key else it + key }
                    }
                    .padding(horizontal = Dimens.l, vertical = Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                YomuCheckbox(checked = checked, onCheckedChange = null)
            }
        }
    }
}

@Composable
private fun TranslationConsentSettings() {
    val consent = org.koin.compose.koinInject<app.yomu.data.translation.TranslationConsentStore>()
    val providers = remember { mutableStateOf(consent.approvedProviders()) }
    if (providers.value.isNotEmpty()) {
        PreferenceHeader(stringResource(R.string.set_translation_privacy))
        SettingsCard {
            providers.value.sorted().forEach { provider ->
                val displayName = when (provider) {
                    "google" -> "Google Translate"
                    "deepl" -> "DeepL"
                    "libre" -> "LibreTranslate"
                    "llm" -> stringResource(R.string.set_engine_llm)
                    else -> provider.replaceFirstChar { it.uppercase() }
                }
                PreferenceItem(displayName, stringResource(R.string.set_translation_revoke), onClick = {
                    consent.revoke(provider)
                    providers.value = consent.approvedProviders()
                })
            }
        }
    }
}

internal val LocalSettingsCard = compositionLocalOf { false }

/** Rows within a group share one surface and one outer inset. */
@Composable
internal fun SettingsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f),
        modifier = modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
    ) {
        CompositionLocalProvider(LocalSettingsCard provides true) {
            Column(Modifier.padding(vertical = Dimens.xs), content = content)
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        Modifier.padding(start = 60.dp, end = Dimens.m),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
    )
}

/** One update filter: the condition and what it means, with the whole row as the switch target. */
@Composable
private fun RestrictionRow(label: String, summary: String, checked: Boolean, onToggle: (Boolean) -> Unit) = SettingsAnchor(label) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Checkbox, onValueChange = onToggle)
            .padding(horizontal = Dimens.l, vertical = Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        YomuCheckbox(checked = checked, onCheckedChange = null)
    }
}

private fun app.yomu.domain.catalog.UpdateRestriction.label(): Int = when (this) {
    app.yomu.domain.catalog.UpdateRestriction.STARTED -> R.string.set_update_restriction_started
    app.yomu.domain.catalog.UpdateRestriction.UNREAD -> R.string.set_update_restriction_unread
    app.yomu.domain.catalog.UpdateRestriction.UNSTARTED -> R.string.set_update_restriction_unstarted
    app.yomu.domain.catalog.UpdateRestriction.COMPLETED -> R.string.set_update_restriction_completed
    app.yomu.domain.catalog.UpdateRestriction.PUBLICATION_ENDED -> R.string.set_update_restriction_publication_ended
}

private fun app.yomu.domain.catalog.UpdateRestriction.summary(): Int = when (this) {
    app.yomu.domain.catalog.UpdateRestriction.STARTED -> R.string.set_update_restriction_started_sum
    app.yomu.domain.catalog.UpdateRestriction.UNREAD -> R.string.set_update_restriction_unread_sum
    app.yomu.domain.catalog.UpdateRestriction.UNSTARTED -> R.string.set_update_restriction_unstarted_sum
    app.yomu.domain.catalog.UpdateRestriction.COMPLETED -> R.string.set_update_restriction_completed_sum
    app.yomu.domain.catalog.UpdateRestriction.PUBLICATION_ENDED -> R.string.set_update_restriction_publication_ended_sum
}

@Composable
internal fun ColumnScope.CatalogSection(vm: SettingsViewModel, links: SettingsLinks) {
    val s = vm.settings
    val context = LocalContext.current
    val trusted by s.trustedExtensions.state()
    var revoke by remember { mutableStateOf(false) }
    // C1: which service the title card asks for a cover and a description, per kind of title.
    val providerLabel = stringResource(R.string.set_metadata_provider)
    SettingsAnchor(providerLabel) { PreferenceHeader(providerLabel) }
    val providers = app.yomu.domain.model.MetadataProvider.entries.map { it to it.displayName }
    SettingsCard {
        ChoicePref(vm, s.metadataProviderManga, R.string.set_metadata_provider_manga, providers, icon = ActionIcons.Manga)
        ChoicePref(vm, s.metadataProviderNovel, R.string.set_metadata_provider_novel, providers, icon = Icons.AutoMirrored.Outlined.MenuBook)
    }
    Hint(stringResource(R.string.set_metadata_provider_hint))

    PreferenceHeader(stringResource(R.string.set_updates_section))
    SettingsCard {
        ChoicePref(vm, s.updateIntervalHours, R.string.set_update_interval, listOf(0, 3, 6, 12, 24, 48).map { it to hoursLabel(context, it) }, after = { vm.rescheduleUpdates() })
        SwitchPref(vm, s.updateWifiOnly, R.string.set_update_wifi, after = { vm.rescheduleUpdates() })
    }

    // What the automatic check is allowed to look at. Nothing selected means every title, which is the old behaviour.
    val restrictions by s.updateRestrictions.state()
    val excludedShelves by s.updateExcludedShelves.state()
    val shelves by vm.shelves.collectAsStateWithLifecycle()
    var pickExcludedShelves by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.loadShelves() }
    val excludedNames = shelves.filter { it.id.toString() in excludedShelves }.joinToString(", ") { it.name }
    val restrictionsLabel = stringResource(R.string.set_update_restrictions)
    SettingsAnchor(restrictionsLabel) { PreferenceHeader(restrictionsLabel) }
    SettingsCard {
        Text(
            stringResource(if (restrictions.isEmpty()) R.string.set_update_restrictions_all else R.string.set_update_restrictions_some),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
        )
        app.yomu.domain.catalog.UpdateRestriction.entries.forEachIndexed { index, restriction ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = Dimens.l))
            RestrictionRow(
                label = stringResource(restriction.label()),
                summary = stringResource(restriction.summary()),
                checked = restriction.name in restrictions,
            ) { on -> vm.set(s.updateRestrictions, if (on) restrictions + restriction.name else restrictions - restriction.name) }
        }
        HorizontalDivider(Modifier.padding(horizontal = Dimens.l))
        // A shelf excluded here is never passed to the update worker, even by a manual check of everything.
        PreferenceItem(
            stringResource(R.string.set_update_excluded_shelves),
            excludedNames.ifEmpty { stringResource(R.string.set_update_excluded_none) },
            icon = settingIcon(R.string.set_update_excluded_shelves),
            onClick = { pickExcludedShelves = true },
        )
    }
    if (pickExcludedShelves) {
        var chosen by remember { mutableStateOf(excludedShelves) }
        YomuDialog(
            onDismissRequest = { pickExcludedShelves = false },
            title = { Text(stringResource(R.string.set_update_excluded_title)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.set_update_excluded_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = Dimens.s),
                    )
                    if (shelves.isEmpty()) {
                        Text(stringResource(R.string.set_update_excluded_empty))
                    }
                    shelves.forEach { shelf ->
                        val id = shelf.id.toString()
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                chosen = if (id in chosen) chosen - id else chosen + id
                            }.padding(vertical = Dimens.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            YomuCheckbox(checked = id in chosen, onCheckedChange = null)
                            Text(shelf.name, Modifier.padding(start = Dimens.s))
                        }
                    }
                }
            },
            confirmButton = {
                GlassButton(accent = true, onClick = { vm.set(s.updateExcludedShelves, chosen); pickExcludedShelves = false }) {
                    Text(stringResource(app.yomu.core.ui.R.string.save))
                }
            },
            dismissButton = {
                YomuSecondaryButton(onClick = { pickExcludedShelves = false }) { Text(stringResource(app.yomu.core.ui.R.string.cancel)) }
            },
        )
    }
    SettingsCard {
        ChoicePref(
            vm, s.widgetShelfId, R.string.set_widget_shelf,
            listOf(0L to stringResource(R.string.set_widget_shelf_all)) + shelves.map { it.id to it.name },
        )
        TextPref(vm, s.userAgent, R.string.set_user_agent, summaryWhenEmpty = R.string.set_user_agent_default)
        DohChoicePref(vm, s.dnsProvider)
    }
    Hint(stringResource(R.string.set_dns_note))
    SettingsCard {
        ChoicePref(
            vm, s.contentPreference, R.string.set_content_preference,
            listOf(
                app.yomu.domain.catalog.ContentPreference.SAFE to stringResource(R.string.set_content_safe),
                app.yomu.domain.catalog.ContentPreference.MIXED to stringResource(R.string.set_content_mixed),
                app.yomu.domain.catalog.ContentPreference.NSFW to stringResource(R.string.set_content_adult),
            ),
        )
        SwitchPref(vm, s.hideNsfwInCatalogFeed, R.string.set_catalog_hide_nsfw_feed, R.string.set_catalog_hide_nsfw_feed_sum)
        val hideFeed by s.hideNsfwInCatalogFeed.state()
        val contentMode by s.contentPreference.state()
        if (hideFeed && contentMode != app.yomu.domain.catalog.ContentPreference.SAFE) {
            SwitchPref(vm, s.concealAdultSearchTags, R.string.conceal_adult_search_tags, R.string.conceal_adult_search_tags_sum)
        }
    }
    SettingsCard {
        SwitchPref(vm, s.alwaysOpenInBrowser, R.string.set_always_open_browser, R.string.set_always_open_browser_sum)
        SwitchPref(vm, s.incognito, R.string.set_incognito, R.string.set_incognito_sum)
    }
    val hiddenSources by s.hiddenSources.state()
    val hiddenExtensions by s.hiddenExtensions.state()
    var unhide by remember { mutableStateOf(false) }
    SettingsCard {
        PreferenceItem(stringResource(R.string.set_extensions), stringResource(R.string.set_extensions_sum), onClick = links.onOpenExtensions, icon = settingIcon(R.string.set_extensions))
        ChoicePref(
            vm,
            s.extensionInstallMode,
            R.string.set_ext_install_mode,
            listOf(
                app.yomu.data.source.ExtensionInstallMode.PRIVATE.name to stringResource(R.string.set_ext_install_private),
                app.yomu.data.source.ExtensionInstallMode.PACKAGE_INSTALLER.name to stringResource(R.string.set_ext_install_system),
                app.yomu.data.source.ExtensionInstallMode.SHIZUKU.name to stringResource(R.string.set_ext_install_shizuku),
            ),
        )
        SwitchPref(
            vm,
            s.autoUpdateExtensions,
            R.string.set_ext_auto_update,
            R.string.set_ext_auto_update_sum,
            after = { vm.rescheduleExtensionUpdates() },
        )
        val extAuto by s.autoUpdateExtensions.state()
        if (extAuto) {
            SwitchPref(
                vm,
                s.autoUpdateExtensionsWifiOnly,
                R.string.set_ext_auto_update_wifi,
                after = { vm.rescheduleExtensionUpdates() },
            )
        }
        PreferenceItem(
            stringResource(R.string.set_hidden_sources),
            stringResource(R.string.set_hidden_sources_sum, hiddenExtensions.size, hiddenSources.size),
            enabled = hiddenSources.isNotEmpty() || hiddenExtensions.isNotEmpty(),
            onClick = { unhide = true },
            icon = settingIcon(R.string.set_hidden_sources),
        )
        PreferenceItem(stringResource(R.string.set_revoke_trust), stringResource(R.string.set_trusted_count, trusted.size), enabled = trusted.isNotEmpty(), onClick = { revoke = true }, icon = settingIcon(R.string.set_revoke_trust))
    }
    if (unhide) {
        ConfirmDialog(
            stringResource(R.string.set_hidden_sources),
            stringResource(R.string.set_hidden_sources_text),
            stringResource(R.string.set_hidden_sources_show),
            onConfirm = { vm.set(s.hiddenSources, emptySet()); vm.set(s.hiddenExtensions, emptySet()) },
            onDismiss = { unhide = false },
        )
    }
    if (revoke) {
        ConfirmDialog(stringResource(R.string.set_revoke_trust), stringResource(R.string.set_revoke_trust_text), stringResource(R.string.set_revoke), onConfirm = { vm.set(s.trustedExtensions, emptySet()) }, onDismiss = { revoke = false }, destructive = true)
    }
}

@Composable
internal fun ColumnScope.DownloadsSection(vm: SettingsViewModel, links: SettingsLinks, onOpenStorage: () -> Unit) {
    val s = vm.settings
    SettingsCard {
        SwitchPref(vm, s.downloadWifiOnly, R.string.set_download_wifi, after = { vm.rescheduleDownloads() })
        IntSliderPref(vm, s.maxParallelDownloads, R.string.set_parallel, 1..5)
        IntSliderPref(vm, s.pageDownloadThreads, R.string.set_page_threads, 1..6)
        SwitchPref(vm, s.autoDownloadNew, R.string.set_auto_download_new, R.string.set_auto_download_new_sum)
        ChoicePref(
            vm, s.downloadAhead, R.string.set_download_ahead,
            listOf(0 to stringResource(R.string.set_download_ahead_off)) + listOf(2, 3, 5, 10).map { it to pluralStringResource(R.plurals.set_download_ahead_n, it, it) },
        )
        val noRetries = stringResource(R.string.set_download_retries_off)
        IntSliderPref(vm, s.downloadRetries, R.string.set_download_retries, 0..5, label = { if (it == 0) noRetries else it.toString() })
    }
    SettingsCard {
        SwitchPref(vm, s.autoDeleteRead, R.string.set_auto_delete, R.string.set_auto_delete_sum)
        // Retention: the newest chapters of a title and a device-wide cap. Protected shelves are stored but chosen on the
        // shelf itself, not here.
        val off = stringResource(R.string.set_off)
        ChoicePref(
            vm, s.downloadKeepLast, R.string.set_download_keep_last,
            listOf(0, 3, 5, 10, 20, 50).map { n -> n to if (n == 0) off else n.toString() },
        )
        ChoicePref(
            vm, s.downloadMaxMb, R.string.set_download_max,
            listOf(0, 500, 1000, 2000, 5000, 10_000).map { mb -> mb to if (mb == 0) off else "$mb MB" },
        )
    }
    // Protected shelves: a download there is never removed automatically, and "delete read" on the shelf still honours it.
    val shelves by vm.shelves.collectAsStateWithLifecycle()
    val protectedShelves by s.downloadProtectedShelves.state()
    val autoShelves by s.autoDownloadShelves.state()
    var pickProtected by remember { mutableStateOf(false) }
    var pickAuto by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.loadShelves() }
    fun shelfNames(ids: Set<String>) = shelves.filter { it.id.toString() in ids }.joinToString(", ") { it.name }
    SettingsCard {
        PreferenceItem(
            stringResource(R.string.set_download_protected),
            shelfNames(protectedShelves).ifEmpty { stringResource(R.string.set_download_protected_none) },
            onClick = { pickProtected = true },
            icon = settingIcon(R.string.set_download_protected),
        )
        PreferenceItem(
            stringResource(R.string.set_auto_download_shelves),
            shelfNames(autoShelves).ifEmpty { stringResource(R.string.set_auto_download_shelves_all) },
            onClick = { pickAuto = true },
            icon = settingIcon(R.string.set_auto_download_shelves),
        )
        PreferenceItem(
            stringResource(R.string.set_retention_preview),
            stringResource(R.string.set_retention_preview_sum),
            onClick = vm::loadRetentionPreview,
            icon = settingIcon(R.string.set_retention_preview),
        )
        PreferenceItem(
            stringResource(R.string.set_repair_downloads),
            stringResource(R.string.set_repair_downloads_sum),
            onClick = vm::repairDownloads,
            icon = settingIcon(R.string.set_repair_downloads),
        )
    }
    if (pickProtected) {
        ShelfChoiceDialog(
            title = stringResource(R.string.set_download_protected),
            hint = stringResource(R.string.set_download_protected_hint),
            emptyText = stringResource(R.string.set_shelf_pick_empty),
            shelves = shelves,
            selected = protectedShelves,
            onSave = { vm.set(s.downloadProtectedShelves, it); pickProtected = false },
            onDismiss = { pickProtected = false },
        )
    }
    if (pickAuto) {
        ShelfChoiceDialog(
            title = stringResource(R.string.set_auto_download_shelves),
            hint = stringResource(R.string.set_auto_download_shelves_hint),
            emptyText = stringResource(R.string.set_shelf_pick_empty),
            shelves = shelves,
            selected = autoShelves,
            onSave = { vm.set(s.autoDownloadShelves, it); pickAuto = false },
            onDismiss = { pickAuto = false },
        )
    }
    val preview by vm.retentionPreview.collectAsStateWithLifecycle()
    preview?.let { p ->
        YomuDialog(
            onDismissRequest = vm::dismissRetentionPreview,
            title = { Text(stringResource(R.string.set_retention_title)) },
            text = {
                Column {
                    if (p.isEmpty) {
                        Text(stringResource(R.string.set_retention_empty))
                    } else {
                        Text(stringResource(R.string.set_retention_summary, p.delete.size, Files.humanSize(p.plan.bytesFreed)))
                        p.delete.take(8).forEach { item ->
                            Text(
                                "${item.title} — ${item.chapter}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (p.delete.size > 8) {
                            Text(
                                stringResource(R.string.set_retention_more, p.delete.size - 8),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (p.keptReasons.isNotEmpty()) {
                        val labels = p.keptReasons.entries.mapNotNull { (reason, count) ->
                            val res = when (reason) {
                                app.yomu.domain.download.RetentionKeep.BOOKMARKED -> R.string.set_retention_kept_bookmarked
                                app.yomu.domain.download.RetentionKeep.PROTECTED_SHELF -> R.string.set_retention_kept_shelf
                                app.yomu.domain.download.RetentionKeep.RECENT -> R.string.set_retention_kept_recent
                                app.yomu.domain.download.RetentionKeep.UNREAD -> R.string.set_retention_kept_unread
                                app.yomu.domain.download.RetentionKeep.NOT_OWNED -> R.string.set_retention_kept_not_owned
                            }
                            stringResource(res, count)
                        }
                        Text(
                            stringResource(R.string.set_retention_kept, labels.joinToString(", ")),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Dimens.s),
                        )
                    }
                }
            },
            confirmButton = {
                GlassButton(destructive = true, onClick = vm::applyRetention, enabled = !p.isEmpty) {
                    Text(stringResource(R.string.set_retention_delete, p.delete.size))
                }
            },
            dismissButton = {
                YomuSecondaryButton(onClick = vm::dismissRetentionPreview) { Text(stringResource(app.yomu.core.ui.R.string.close)) }
            },
        )
    }
    SwitchPref(vm, s.packCbz, R.string.set_pack_cbz, R.string.set_pack_cbz_sum)
    PreferenceItem(stringResource(R.string.set_open_downloads), onClick = links.onOpenDownloads, icon = settingIcon(R.string.set_open_downloads))
    PreferenceItem(stringResource(R.string.set_storage), stringResource(R.string.set_storage_sum), onClick = onOpenStorage, icon = settingIcon(R.string.set_storage))
}

@Composable
private fun ShelfChoiceDialog(
    title: String,
    hint: String,
    emptyText: String,
    shelves: List<app.yomu.domain.model.BookCollection>,
    selected: Set<String>,
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var chosen by remember { mutableStateOf(selected) }
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = Dimens.s))
                if (shelves.isEmpty()) {
                    Text(emptyText)
                }
                shelves.forEach { shelf ->
                    val id = shelf.id.toString()
                    Row(
                        Modifier.fillMaxWidth().clickable { chosen = if (id in chosen) chosen - id else chosen + id }.padding(vertical = Dimens.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YomuCheckbox(checked = id in chosen, onCheckedChange = null)
                        Text(shelf.name, Modifier.padding(start = Dimens.s))
                    }
                }
            }
        },
        confirmButton = {
            GlassButton(accent = true, onClick = { onSave(chosen) }) { Text(stringResource(app.yomu.core.ui.R.string.save)) }
        },
        dismissButton = {
            YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(app.yomu.core.ui.R.string.cancel)) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.NetworkSection(vm: SettingsViewModel) {
    val s = vm.settings
    val ds by DataSaver.state.collectAsStateWithLifecycle()
    val modeRaw by s.dataSaverMode.state()
    val legacySaver by s.dataSaver.state()
    val presetRaw by s.dataSaverPreset.state()
    val coversRaw by s.dataSaverCovers.state()
    val legacyCovers by s.coversOnMobile.state()
    val preloadRaw by s.dataSaverPreload.state()
    val lowQuality by s.dataSaverLowQuality.state()
    val pauseBg by s.dataSaverPauseBackground.state()

    val mode = DataSaverMode.of(modeRaw, legacyEnabled = legacySaver)
    val preset = DataSaverPreset.of(presetRaw)
    val coverPolicy = DataSaverCoverPolicy.of(coversRaw, legacyCoversOnMobile = legacyCovers)
    val preloadPolicy = DataSaverPreloadPolicy.of(preloadRaw)

    PreferenceHeader(stringResource(R.string.set_ds_header))
    SettingsCard {
        Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                SettingsIcon(Icons.Outlined.DataUsage, active = ds.active)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.set_ds_mode), style = MaterialTheme.typography.titleSmall)
                    val statusText = when {
                        ds.active && mode == DataSaverMode.OFF && ds.systemActive -> stringResource(R.string.set_ds_status_system)
                        ds.active -> stringResource(R.string.set_ds_status_active)
                        mode == DataSaverMode.MOBILE_ONLY -> stringResource(R.string.set_ds_status_standby)
                        else -> stringResource(R.string.set_ds_status_off)
                    }
                    Text(
                        statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ds.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                YomuFilterChip(
                    selected = mode == DataSaverMode.OFF,
                    onClick = { vm.setDataSaverMode(DataSaverMode.OFF.name) },
                    label = { Text(stringResource(R.string.set_ds_mode_off)) },
                )
                YomuFilterChip(
                    selected = mode == DataSaverMode.MOBILE_ONLY,
                    onClick = { vm.setDataSaverMode(DataSaverMode.MOBILE_ONLY.name) },
                    label = { Text(stringResource(R.string.set_ds_mode_mobile)) },
                )
                YomuFilterChip(
                    selected = mode == DataSaverMode.ALWAYS,
                    onClick = { vm.setDataSaverMode(DataSaverMode.ALWAYS.name) },
                    label = { Text(stringResource(R.string.set_ds_mode_always)) },
                )
            }
            if (mode == DataSaverMode.ALWAYS) {
                Text(
                    stringResource(R.string.set_ds_mode_always_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (mode != DataSaverMode.OFF || ds.systemActive) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Text(stringResource(R.string.set_ds_preset), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    YomuFilterChip(
                        selected = preset == DataSaverPreset.BALANCED,
                        onClick = { vm.applyDataSaverPreset(DataSaverPreset.BALANCED.name) },
                        label = { Text(stringResource(R.string.set_ds_preset_balanced)) },
                    )
                    YomuFilterChip(
                        selected = preset == DataSaverPreset.STRICT,
                        onClick = { vm.applyDataSaverPreset(DataSaverPreset.STRICT.name) },
                        label = { Text(stringResource(R.string.set_ds_preset_strict)) },
                    )
                    if (preset == DataSaverPreset.CUSTOM) {
                        YomuFilterChip(
                            selected = true,
                            onClick = {},
                            label = { Text(stringResource(R.string.set_ds_preset_custom)) },
                        )
                    }
                }
                Text(
                    stringResource(
                        when (preset) {
                            DataSaverPreset.BALANCED -> R.string.set_ds_preset_balanced_sum
                            DataSaverPreset.STRICT -> R.string.set_ds_preset_strict_sum
                            DataSaverPreset.CUSTOM -> R.string.set_ds_preset_custom_sum
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (mode != DataSaverMode.OFF || ds.systemActive) {
            SettingsDivider()
            PreferenceChoice(
                title = stringResource(R.string.set_ds_covers),
                options = listOf(
                    DataSaverCoverPolicy.ALWAYS to stringResource(R.string.set_ds_covers_always),
                    DataSaverCoverPolicy.WIFI_ONLY to stringResource(R.string.set_ds_covers_wifi),
                    DataSaverCoverPolicy.CACHE_ONLY to stringResource(R.string.set_ds_covers_cache),
                ),
                selected = coverPolicy,
                onSelect = { vm.setDataSaverCovers(it.name) },
                icon = settingIcon(R.string.set_covers_mobile),
            )
            SettingsDivider()
            PreferenceChoice(
                title = stringResource(R.string.set_ds_preload),
                options = listOf(
                    DataSaverPreloadPolicy.STANDARD to stringResource(R.string.set_ds_preload_standard),
                    DataSaverPreloadPolicy.ONE_PAGE to stringResource(R.string.set_ds_preload_one),
                    DataSaverPreloadPolicy.OFF to stringResource(R.string.set_ds_preload_off),
                ),
                selected = preloadPolicy,
                onSelect = { vm.setDataSaverPreload(it.name) },
                icon = Icons.Outlined.Layers,
            )
            SettingsDivider()
            PreferenceSwitch(
                title = stringResource(R.string.set_ds_low_quality),
                summary = stringResource(R.string.set_ds_low_quality_sum),
                checked = lowQuality,
                onCheckedChange = { vm.setDataSaverLowQuality(it) },
                icon = settingIcon(R.string.set_data_saver),
            )
            SettingsDivider()
            PreferenceSwitch(
                title = stringResource(R.string.set_ds_pause_bg),
                summary = stringResource(R.string.set_ds_pause_bg_sum),
                checked = pauseBg,
                onCheckedChange = { vm.setDataSaverPauseBackground(it) },
                icon = Icons.Outlined.SignalCellularAlt,
            )
        }
        SettingsDivider()
        SwitchPref(vm, s.warnMobileReading, R.string.set_warn_mobile, R.string.set_warn_mobile_sum)
    }

    PreferenceHeader(stringResource(R.string.set_wifi_only_header))
    SettingsCard {
        SwitchPref(vm, s.downloadWifiOnly, R.string.set_download_wifi, after = { vm.rescheduleDownloads() })
        SettingsDivider()
        SwitchPref(vm, s.updateWifiOnly, R.string.set_net_update_wifi, after = { vm.rescheduleUpdates() })
        SettingsDivider()
        SwitchPref(vm, s.modelsWifiOnly, R.string.set_models_wifi, icon = Icons.Outlined.Translate)
    }
    PreferenceHeader(stringResource(R.string.set_dns_provider))
    SettingsCard {
        DohChoicePref(vm, s.dnsProvider)
    }
    Hint(stringResource(R.string.set_dns_note))
    PreferenceHeader(stringResource(R.string.set_site_data))
    ClearSiteDataItem(vm)
    TrafficCounter()
}

@Composable
private fun DohChoicePref(vm: SettingsViewModel, pref: Pref<String, String>) {
    val raw by pref.state()
    val selected = app.yomu.core.network.DohProvider.of(raw)
    PreferenceChoice(
        title = stringResource(R.string.set_dns_provider),
        options = app.yomu.core.network.DohProvider.entries.map { provider ->
            provider to stringResource(
                when (provider) {
                    app.yomu.core.network.DohProvider.OFF -> R.string.set_dns_system
                    app.yomu.core.network.DohProvider.CLOUDFLARE -> R.string.set_dns_cloudflare
                    app.yomu.core.network.DohProvider.GOOGLE -> R.string.set_dns_google
                    app.yomu.core.network.DohProvider.ADGUARD -> R.string.set_dns_adguard
                },
            )
        },
        selected = selected,
        onSelect = { vm.set(pref, it.name) },
        icon = settingIcon(R.string.set_dns_provider),
    )
}

/** "Clear site data" with an explicit scope: one host, or every site and every stored session. */
@Composable
private fun ClearSiteDataItem(vm: SettingsViewModel) {
    var scope by remember { mutableStateOf<app.yomu.core.network.ClearScope?>(null) }
    var host by remember { mutableStateOf("") }
    PreferenceItem(
        stringResource(R.string.set_clear_site),
        stringResource(R.string.set_clear_site_sum),
        icon = ActionIcons.Delete,
        onClick = { scope = app.yomu.core.network.ClearScope.HOST },
    )
    scope?.let { chosen ->
        YomuDialog(
            onDismissRequest = { scope = null },
            title = { Text(stringResource(R.string.set_clear_site)) },
            text = {
                Column {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Dimens.touch).selectable(selected = chosen == app.yomu.core.network.ClearScope.HOST, role = Role.RadioButton, onClick = { scope = app.yomu.core.network.ClearScope.HOST }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YomuRadioButton(selected = chosen == app.yomu.core.network.ClearScope.HOST, onClick = null)
                        Text(stringResource(R.string.set_clear_site_one), Modifier.padding(start = Dimens.s))
                    }
                    if (chosen == app.yomu.core.network.ClearScope.HOST) {
                        GlassTextField(
                            value = host,
                            onValueChange = { host = it.trim() },
                            label = { Text(stringResource(R.string.set_clear_site_host)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.s),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Dimens.touch).selectable(selected = chosen == app.yomu.core.network.ClearScope.ALL, role = Role.RadioButton, onClick = { scope = app.yomu.core.network.ClearScope.ALL }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YomuRadioButton(selected = chosen == app.yomu.core.network.ClearScope.ALL, onClick = null)
                        Text(stringResource(R.string.set_clear_site_all), Modifier.padding(start = Dimens.s))
                    }
                    // What will actually be removed, before anything is.
                    Text(
                        when (chosen) {
                            app.yomu.core.network.ClearScope.HOST -> stringResource(R.string.set_clear_site_scope_one, host.ifBlank { "…" })
                            app.yomu.core.network.ClearScope.ALL -> stringResource(R.string.set_clear_site_scope_all)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Dimens.s),
                    )
                }
            },
            confirmButton = {
                GlassButton(
                    destructive = true,
                    enabled = chosen == app.yomu.core.network.ClearScope.ALL || host.isNotBlank(),
                    onClick = { vm.clearSiteData(chosen, host); scope = null },
                ) { Text(stringResource(R.string.set_clear_site)) }
            },
            dismissButton = { YomuSecondaryButton(onClick = { scope = null }) { Text(stringResource(app.yomu.core.ui.R.string.cancel)) } },
        )
    }
}

/** Traffic used by the app since the last reset: total, a mobile/Wi-Fi bar and a reset action. */
@Composable
private fun TrafficCounter() {
    val stats by TrafficMeter.stats.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    // Publishes the bytes counted since the last update (the counter publishes at most once a second).
    LaunchedEffect(Unit) { TrafficMeter.refresh() }
    val metered = remember(stats) { runCatching { TrafficMeter.isMetered() }.getOrDefault(false) }
    val since = remember(stats.since) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(stats.since)) }
    val mobileColor = MaterialTheme.colorScheme.tertiary
    val wifiColor = MaterialTheme.colorScheme.primary
    PreferenceHeader(stringResource(R.string.set_traffic))
    SettingsCard {
        Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                SettingsIcon(Icons.Outlined.DataUsage, active = true)
                Column(Modifier.weight(1f)) {
                    Text(Files.humanSize(stats.total), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        stringResource(R.string.set_traffic_since, since),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val share by animateMotionFloat(if (stats.total > 0) stats.mobile.toFloat() / stats.total else 0f, label = "traffic-share")
            Box(
                Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                    .background(if (stats.total > 0) wifiColor else MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (share > 0f) Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(mobileColor))
            }
            Row(Modifier.fillMaxWidth()) {
                TrafficLegend(Icons.Outlined.SignalCellularAlt, stringResource(R.string.set_traffic_mobile), stats.mobile, mobileColor, Modifier.weight(1f))
                TrafficLegend(Icons.Outlined.Wifi, stringResource(R.string.set_traffic_wifi), stats.wifi, wifiColor, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    stringResource(R.string.set_traffic_session, Files.humanSize(stats.sessionTotal)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (stats.cacheHits > 0) {
                    Text(
                        stringResource(R.string.set_traffic_cache_hits, stats.cacheHits),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                stringResource(if (metered) R.string.set_traffic_now_mobile else R.string.set_traffic_now_wifi),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val categoryEntries = remember(stats.byCategory) {
                stats.byCategory.entries.filter { it.value > 0L }.sortedByDescending { it.value }
            }
            if (categoryEntries.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Text(stringResource(R.string.set_traffic_categories), style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    categoryEntries.forEach { (cat, bytes) ->
                        val catLabel = stringResource(
                            when (cat) {
                                TrafficCategory.PAGES -> R.string.set_traffic_cat_pages
                                TrafficCategory.COVERS -> R.string.set_traffic_cat_covers
                                TrafficCategory.CATALOG -> R.string.set_traffic_cat_catalog
                                TrafficCategory.AUDIO -> R.string.set_traffic_cat_audio
                                TrafficCategory.DOWNLOADS -> R.string.set_traffic_cat_downloads
                                TrafficCategory.SYNC -> R.string.set_traffic_cat_sync
                                TrafficCategory.OTHER -> R.string.set_traffic_cat_other
                            },
                        )
                        val frac = if (stats.total > 0L) (bytes.toFloat() / stats.total).coerceIn(0f, 1f) else 0f
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(catLabel, style = MaterialTheme.typography.bodySmall)
                                Text(Files.humanSize(bytes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Box(
                                Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                            ) {
                                if (frac > 0f) Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)))
                            }
                        }
                    }
                }
            }
            val topHosts = remember(stats.byHost) {
                stats.byHost.entries.filter { it.value > 0L }.sortedByDescending { it.value }.take(5)
            }
            if (topHosts.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Text(stringResource(R.string.set_traffic_hosts), style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    topHosts.forEach { (host, bytes) ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                host,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = Dimens.s),
                            )
                            Text(Files.humanSize(bytes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    Text(
        stringResource(R.string.set_traffic_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
    )
    PreferenceItem(stringResource(R.string.set_traffic_reset), icon = settingIcon(R.string.set_traffic_reset), enabled = stats.total > 0, onClick = { confirm = true })
    if (confirm) {
        ConfirmDialog(
            stringResource(R.string.set_traffic_reset),
            stringResource(R.string.set_traffic_reset_text),
            stringResource(R.string.set_reset),
            onConfirm = { TrafficMeter.reset() },
            onDismiss = { confirm = false },
            destructive = true,
        )
    }
}

@Composable
private fun TrafficLegend(icon: ImageVector, label: String, bytes: Long, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = color)
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Files.humanSize(bytes), style = MaterialTheme.typography.titleSmall)
        }
    }
}

private enum class CacheCategory(
    val titleRes: Int,
    val textRes: Int,
) {
    IMAGES(R.string.set_storage_cache_images, R.string.set_clear_cache_images_text),
    AUDIO(R.string.set_storage_cache_audio, R.string.set_clear_cache_audio_text),
    NETWORK(R.string.set_storage_cache_network, R.string.set_clear_cache_network_text),
    TEMP(R.string.set_storage_cache_temp, R.string.set_clear_cache_temp_text),
}

@Composable
internal fun ColumnScope.StorageSection(vm: SettingsViewModel) {
    val usage by vm.usage.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    var confirmCategory by remember { mutableStateOf<CacheCategory?>(null) }
    var confirmConverted by remember { mutableStateOf(false) }
    var confirmChapters by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refreshUsage() }
    val u = usage
    if (u == null) {
        PreferenceItem(stringResource(R.string.set_calculating), icon = settingIcon(R.string.set_calculating))
    } else {
        SettingsCard {
            PreferenceItem(stringResource(R.string.set_storage_total), Files.humanSize(u.total), icon = settingIcon(R.string.set_storage_total))
            PreferenceItem(stringResource(R.string.set_storage_books), Files.humanSize(u.books), icon = settingIcon(R.string.set_storage_books))
            PreferenceItem(stringResource(R.string.set_storage_chapters), Files.humanSize(u.chapters), icon = settingIcon(R.string.set_storage_chapters))
            PreferenceItem(stringResource(R.string.set_storage_converted), Files.humanSize(u.converted), icon = settingIcon(R.string.set_storage_converted))
            PreferenceItem(stringResource(R.string.set_storage_covers), Files.humanSize(u.covers), icon = settingIcon(R.string.set_storage_covers))
        }
        SettingsCard {
            PreferenceItem(
                stringResource(R.string.set_storage_cache_images),
                Files.humanSize(u.imageCache),
                enabled = u.imageCache > 0L,
                onClick = { confirmCategory = CacheCategory.IMAGES },
                icon = settingIcon(R.string.set_storage_covers),
            )
            PreferenceItem(
                stringResource(R.string.set_storage_cache_audio),
                Files.humanSize(u.audioCache),
                enabled = u.audioCache > 0L,
                onClick = { confirmCategory = CacheCategory.AUDIO },
                icon = settingIcon(R.string.set_clear_cache),
            )
            PreferenceItem(
                stringResource(R.string.set_storage_cache_network),
                Files.humanSize(u.networkCache),
                enabled = u.networkCache > 0L,
                onClick = { confirmCategory = CacheCategory.NETWORK },
                icon = settingIcon(R.string.set_clear_cache),
            )
            PreferenceItem(
                stringResource(R.string.set_storage_cache_temp),
                Files.humanSize(u.tempCache),
                enabled = u.tempCache > 0L,
                onClick = { confirmCategory = CacheCategory.TEMP },
                icon = settingIcon(R.string.set_clear_cache),
            )
        }
        SettingsCard {
            PreferenceItem(stringResource(R.string.set_clear_cache), Files.humanSize(u.cache), onClick = { confirm = true }, icon = settingIcon(R.string.set_clear_cache))
            if (u.converted > 0) {
                PreferenceItem(stringResource(R.string.set_clear_converted), Files.humanSize(u.converted), onClick = { confirmConverted = true }, icon = settingIcon(R.string.set_clear_converted))
            }
            if (u.chapters > 0) {
                PreferenceItem(stringResource(R.string.set_clear_chapters), Files.humanSize(u.chapters), onClick = { confirmChapters = true }, icon = settingIcon(R.string.set_clear_chapters))
            }
        }
    }
    if (confirm) {
        ConfirmDialog(stringResource(R.string.set_clear_cache), stringResource(R.string.set_clear_cache_text), stringResource(CoreR.string.clear), onConfirm = vm::clearCache, onDismiss = { confirm = false }, destructive = true)
    }
    confirmCategory?.let { category ->
        ConfirmDialog(
            stringResource(category.titleRes),
            stringResource(category.textRes),
            stringResource(CoreR.string.clear),
            onConfirm = {
                when (category) {
                    CacheCategory.IMAGES -> vm.clearImageCache()
                    CacheCategory.AUDIO -> vm.clearAudioCache()
                    CacheCategory.NETWORK -> vm.clearNetworkCache()
                    CacheCategory.TEMP -> vm.clearTempCache()
                }
            },
            onDismiss = { confirmCategory = null },
            destructive = true,
        )
    }
    if (confirmConverted) {
        ConfirmDialog(
            stringResource(R.string.set_clear_converted),
            stringResource(R.string.set_clear_converted_text),
            stringResource(CoreR.string.clear),
            onConfirm = vm::clearConverted,
            onDismiss = { confirmConverted = false },
            destructive = true,
        )
    }
    if (confirmChapters) {
        ConfirmDialog(
            stringResource(R.string.set_clear_chapters),
            stringResource(R.string.set_clear_chapters_text),
            stringResource(CoreR.string.clear),
            onConfirm = vm::clearDownloadedChapters,
            onDismiss = { confirmChapters = false },
            destructive = true,
        )
    }
}

@Composable
internal fun ColumnScope.BackupSection(vm: SettingsViewModel, onOpenSync: () -> Unit) {
    val s = vm.settings
    val context = LocalContext.current
    var includeFiles by rememberSaveable { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val create =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let { vm.createBackup(it, includeFiles) } }
    // Reading the archive's manifest first: the restore prompt lists what it actually contains.
    val open =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::previewBackup) }
    val preview by vm.backupPreview.collectAsStateWithLifecycle()
    var pendingAutoBackupHours by remember { mutableStateOf<Int?>(null) }
    val backupFolderPick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            val pending = pendingAutoBackupHours
            pendingAutoBackupHours = null
            if (uri != null) {
                if (pending != null) {
                    vm.set(s.autoBackupHours, pending) { vm.setBackupFolder(uri) }
                } else {
                    vm.setBackupFolder(uri)
                }
            }
        }
    val lastBackup by s.lastBackupAt.state()
    val backupFolder by s.backupFolder.state()
    val syncEnabled by s.syncEnabled.state()
    val timeFormat by s.timeFormat.state()

    val activeAction by vm.activeAction.collectAsStateWithLifecycle()
    val completedAction by vm.completedAction.collectAsStateWithLifecycle()
    SettingsCard {
        val createBackupState = actionRowState(SettingsAction.CREATE_BACKUP, activeAction, completedAction)
        PreferenceItem(
            stringResource(R.string.set_backup_create),
            stringResource(R.string.set_backup_create_sum),
            enabled = createBackupState != ActionRowState.RUNNING,
            onClick = { create.launch(vm.suggestedBackupName()) },
            icon = settingIcon(R.string.set_backup_create),
            trailing = { ActionRowTrailing(createBackupState) },
        )
        PreferenceSwitch(stringResource(R.string.set_backup_files), includeFiles, { includeFiles = it }, stringResource(R.string.set_backup_files_sum), icon = settingIcon(R.string.set_backup_files))
        Hint(stringResource(R.string.set_backup_scope_hint))
        PreferenceItem(stringResource(R.string.set_backup_restore), stringResource(R.string.set_backup_restore_sum), onClick = { open.launch(arrayOf("*/*")) }, icon = settingIcon(R.string.set_backup_restore))
    }
    SettingsCard {
        MihonImportItem(vm)
        MihonExportItem()
        KotatsuImportItem(vm)
        KotatsuExportItem(vm)
    }

    PreferenceHeader(stringResource(R.string.set_auto_backup))
    val autoBackupHours by s.autoBackupHours.state()
    val lastAutoBackup by s.lastAutoBackupAt.state()
    val lastAutoBackupError by s.lastAutoBackupError.state()
    SettingsCard {
        // A2: choosing a non-zero schedule without a destination folder prompts for a folder first;
        // cancelling leaves the schedule off instead of showing a fake active schedule.
        val effectiveScheduleHours = if (backupFolder.isBlank()) 0 else autoBackupHours
        PreferenceChoice(
            stringResource(R.string.set_auto_backup),
            listOf(0, 12, 24, 72, 168).map { it to hoursLabel(context, it) },
            effectiveScheduleHours,
            onSelect = { chosen ->
                if (chosen > 0 && backupFolder.isBlank()) {
                    pendingAutoBackupHours = chosen
                    backupFolderPick.launch(null)
                } else {
                    vm.set(s.autoBackupHours, chosen) { vm.rescheduleBackup() }
                }
            },
            icon = settingIcon(R.string.set_auto_backup),
        )
        PreferenceItem(stringResource(R.string.set_backup_folder), backupFolder.takeIf { it.isNotBlank() }?.let { android.net.Uri.decode(it.substringAfterLast("/tree/")) } ?: stringResource(R.string.set_not_set), onClick = { backupFolderPick.launch(null) }, icon = settingIcon(R.string.set_backup_folder))
        IntSliderPref(vm, s.backupKeep, R.string.set_backup_keep, 1..20)
        // A3: show auto-backup's own timestamp/error rather than manual export's lastBackupAt.
        val lastManualBackup by s.lastBackupAt.state()
        val latestBackupAt = maxOf(lastAutoBackup, lastManualBackup)
        val staleBackup = latestBackupAt > 0L && (System.currentTimeMillis() - latestBackupAt) > 14L * 24 * 60 * 60 * 1000L
        val autoBackupSummary = when {
            lastAutoBackupError.isNotBlank() -> lastAutoBackupError
            staleBackup -> stringResource(CoreR.string.backup_stale_warning)
            lastAutoBackup > 0L -> formatTime(context, timeFormat, lastAutoBackup)?.let { stringResource(R.string.set_last_time, it) }
            else -> null
        }
        PreferenceItem(stringResource(R.string.set_backup_now), autoBackupSummary, enabled = backupFolder.isNotBlank(), onClick = vm::backupNowToFolder, icon = settingIcon(R.string.set_backup_now))
    }

    val trashItems by vm.trashItems.collectAsStateWithLifecycle()
    val integrityReport by vm.integrityReport.collectAsStateWithLifecycle()
    var showTrashDialog by remember { mutableStateOf(false) }

    PreferenceHeader(stringResource(CoreR.string.data_protection_header))
    SettingsCard {
        PreferenceItem(
            stringResource(CoreR.string.trash_title),
            if (trashItems.isEmpty()) stringResource(CoreR.string.trash_empty)
            else stringResource(CoreR.string.trash_count_sum, trashItems.size),
            icon = Icons.Outlined.DeleteOutline,
            onClick = { showTrashDialog = true },
        )
        PreferenceItem(
            stringResource(CoreR.string.integrity_check_title),
            stringResource(CoreR.string.integrity_check_sum),
            icon = Icons.Outlined.VerifiedUser,
            onClick = vm::checkLibraryIntegrity,
        )
    }

    if (showTrashDialog) {
        YomuDialog(
            onDismissRequest = { showTrashDialog = false },
            title = { Text(stringResource(CoreR.string.trash_title)) },
            text = {
                if (trashItems.isEmpty()) {
                    Text(stringResource(CoreR.string.trash_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(
                        Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        trashItems.forEach { item ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f).padding(end = Dimens.s)) {
                                    Text(item.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                    val kindLabel = when (item.kind) {
                                        app.yomu.data.backup.TrashKind.BOOK -> stringResource(CoreR.string.trash_kind_book)
                                        app.yomu.data.backup.TrashKind.HIGHLIGHT -> stringResource(CoreR.string.trash_kind_highlight)
                                        app.yomu.data.backup.TrashKind.NOTE -> stringResource(CoreR.string.trash_kind_note)
                                        app.yomu.data.backup.TrashKind.BOOKMARK -> stringResource(CoreR.string.trash_kind_bookmark)
                                    }
                                    Text(kindLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                YomuTextButton(onClick = { vm.restoreTrashItem(item.id) }) {
                                    Text(stringResource(CoreR.string.trash_restore))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (trashItems.isNotEmpty()) {
                    YomuTextButton(onClick = { vm.clearTrash(); showTrashDialog = false }) {
                        Text(stringResource(CoreR.string.trash_clear))
                    }
                }
            },
            dismissButton = {
                YomuSecondaryButton(onClick = { showTrashDialog = false }) { Text(stringResource(CoreR.string.close)) }
            },
        )
    }

    integrityReport?.let { report ->
        YomuDialog(
            onDismissRequest = vm::dismissIntegrityReport,
            title = { Text(stringResource(CoreR.string.integrity_check_title)) },
            text = {
                Column(
                    Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Text(stringResource(CoreR.string.integrity_report_summary, report.checkedBooks, report.healthyBooks, report.issues.size))
                    if (report.issues.isEmpty()) {
                        Text(stringResource(CoreR.string.integrity_report_all_ok), color = MaterialTheme.colorScheme.primary)
                    } else {
                        report.issues.take(20).forEach { issue ->
                            Text("• ${issue.title}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                YomuSecondaryButton(onClick = vm::dismissIntegrityReport) { Text(stringResource(CoreR.string.close)) }
            },
        )
    }

    PreferenceHeader(stringResource(R.string.set_sync))
    PreferenceItem(
        stringResource(R.string.set_sync_section),
        stringResource(if (syncEnabled) R.string.set_sync_on else R.string.set_sync_section_sum),
        onClick = onOpenSync,
        icon = settingIcon(R.string.set_sync),
    )

    PreferenceHeader(stringResource(R.string.set_reset))
    PreferenceItem(stringResource(R.string.set_reset_all), stringResource(R.string.set_reset_all_sum), onClick = { confirmReset = true }, icon = settingIcon(R.string.set_reset_all))

    preview?.let { selected ->
        val p = selected.manifest
        var replace by remember(selected) { mutableStateOf(false) }
        var chosen by remember(selected) { mutableStateOf(BackupCategory.entries.toSet()) }
        val scrollState = rememberScrollState()
        val displayName = selected.displayName?.takeIf { it.isNotBlank() }
        val formattedDate = p.createdAt.takeIf { it > 0 }?.let {
            stringResource(R.string.set_restore_preview_date, TimeFormat.formatDateTime(context, timeFormat, it))
        }
        YomuSheet(
            onDismiss = vm::dismissBackupPreview,
            maxHeightFraction = 0.82f,
        ) {
            SheetTitle(
                text = stringResource(R.string.set_restore_preview_title),
                subtitle = displayName ?: formattedDate,
            )
            FilterActionOverlay(
                modifier = Modifier.weight(1f, fill = false),
                action = { backdrop ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        GlassButton(
                            onClick = vm::dismissBackupPreview,
                            backdrop = backdrop,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(CoreR.string.cancel))
                        }
                        GlassButton(
                            onClick = { vm.confirmRestore(BackupOptions(merge = !replace, categories = chosen)) },
                            accent = !replace,
                            destructive = replace,
                            enabled = chosen.isNotEmpty(),
                            backdrop = backdrop,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.set_restore))
                        }
                    }
                },
            ) { bottomInset, backdrop ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .hazeSource(backdrop)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            if (scrollState.canScrollBackward) {
                                val h = size.height.coerceAtLeast(1f)
                                val fadePx = 16.dp.toPx().coerceAtMost(h * 0.25f)
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        (fadePx / h) to Color.Black,
                                        1f to Color.Black,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                        }
                        .verticalScroll(scrollState)
                        .padding(top = Dimens.xs, bottom = bottomInset),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    SheetListCard {
                        Column(Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.m),
                                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                            ) {
                                if (displayName != null && formattedDate != null) {
                                    Text(
                                        formattedDate,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    stringResource(R.string.set_restore_preview_counts, p.books, p.highlights, p.notes, p.bookmarks, p.words),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            SheetRowDivider()
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.m),
                                verticalArrangement = Arrangement.spacedBy(Dimens.xxs),
                            ) {
                                Text(
                                    if (p.bookFiles > 0) stringResource(R.string.set_restore_preview_files, p.bookFiles, Files.humanSize(p.bytes))
                                    else stringResource(R.string.set_restore_preview_no_files),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                val selectedBytes = if (BackupCategory.FILES in chosen) p.bytes else 0L
                                Text(
                                    stringResource(R.string.set_restore_preview_selected_size, Files.humanSize(selectedBytes)),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                val availableSpace = selected.availableBytes
                                Text(
                                    if (availableSpace == null) stringResource(R.string.set_restore_preview_available_unknown)
                                    else stringResource(R.string.set_restore_preview_available_size, Files.humanSize(availableSpace)),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    SheetListCard {
                        Column(Modifier.fillMaxWidth()) {
                            BackupCategory.entries.forEachIndexed { index, category ->
                                if (index > 0) SheetRowDivider()
                                val count = p.categories[category] ?: 0
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = Dimens.touch)
                                        .toggleable(value = category in chosen, role = Role.Checkbox) {
                                            chosen = if (it) chosen + category else chosen - category
                                        }
                                        .padding(horizontal = Dimens.l, vertical = Dimens.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    YomuCheckbox(
                                        checked = category in chosen,
                                        onCheckedChange = null,
                                    )
                                    Text(
                                        backupCategoryLabel(category),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f).padding(horizontal = Dimens.s),
                                    )
                                    Text(
                                        "$count",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (count > 0) 0.9f else 0.55f),
                                    )
                                }
                            }
                        }
                    }

                    SheetListCard {
                        Column(Modifier.fillMaxWidth()) {
                            if (!replace) {
                                Text(
                                    stringResource(R.string.set_restore_preview_merge),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.m),
                                )
                                SheetRowDivider()
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = Dimens.touch)
                                    .toggleable(value = replace, role = Role.Checkbox) { replace = it }
                                    .padding(horizontal = Dimens.l, vertical = Dimens.m),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                YomuCheckbox(checked = replace, onCheckedChange = null)
                                Column(
                                    Modifier.weight(1f).padding(start = Dimens.s),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        stringResource(R.string.set_restore_replace),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (replace) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        stringResource(R.string.set_restore_replace_sum),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmReset) {
        ConfirmDialog(stringResource(R.string.set_reset_all), stringResource(R.string.set_reset_all_confirm), stringResource(R.string.set_reset), onConfirm = vm::resetAll, onDismiss = { confirmReset = false }, destructive = true)
    }
}

@Composable
private fun backupCategoryLabel(category: BackupCategory): String = when (category) {
    BackupCategory.BOOKS -> stringResource(R.string.set_restore_category_books)
    BackupCategory.ANNOTATIONS -> stringResource(R.string.set_restore_category_annotations)
    BackupCategory.WORDS -> stringResource(R.string.set_restore_category_words)
    BackupCategory.CATALOG -> stringResource(R.string.set_restore_category_catalog)
    BackupCategory.SESSIONS -> stringResource(R.string.set_restore_category_sessions)
    BackupCategory.SETTINGS -> stringResource(R.string.set_restore_category_settings)
    BackupCategory.FILES -> stringResource(R.string.set_restore_category_files)
    BackupCategory.GLOSSARY -> stringResource(R.string.set_restore_category_glossary)
}

@Composable
internal fun ColumnScope.AdvancedSection(vm: SettingsViewModel, onOpenLogs: () -> Unit) {
    val s = vm.settings
    SettingsCard {
        SwitchPref(vm, s.verboseLogging, R.string.set_verbose_logging, R.string.set_verbose_logging_sum)
        PreferenceItem(stringResource(R.string.set_error_log), stringResource(R.string.set_error_log_sum), onClick = onOpenLogs, icon = settingIcon(R.string.set_error_log))
        PreferenceItem(stringResource(R.string.set_reset_onboarding), stringResource(R.string.set_reset_onboarding_sum), onClick = { vm.set(s.onboardingDone, false) }, icon = settingIcon(R.string.set_reset_onboarding))
        PreferenceItem(stringResource(R.string.set_reset_hints), onClick = {
            vm.set(s.shownHints, emptySet())
        }, icon = settingIcon(R.string.set_reset_hints))
    }
}
