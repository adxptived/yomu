package app.yomu.feature.settings

import app.yomu.core.ui.components.actionIconPress
import app.yomu.core.ui.components.ResultIcon
import androidx.compose.material.icons.outlined.Visibility
import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CallToAction
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.YomuProgressBar
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.datastore.Pref
import app.yomu.core.datastore.SecretPref
import app.yomu.core.datastore.SecretState
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.CollapsibleSearchHeaderRows
import app.yomu.core.ui.components.CollapsibleSearchMs
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.VisibilitySlashIcon
import app.yomu.core.ui.components.actionChevronPress
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.UpdateTopBarBadge
import app.yomu.core.ui.components.HierarchicalDeck
import app.yomu.core.ui.components.LocalSheetDismiss
import app.yomu.core.ui.components.NavTab
import app.yomu.core.ui.components.OnTabReselect
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassCardPress
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.rememberCollapsibleSearchHeader
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.backup.RestorePhase
import app.yomu.data.backup.RestoreResult
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Sections of the settings screen. [items] are the titles used by the settings search. */
enum class SettingsSection(val title: Int, val summary: Int, val icon: ImageVector, val items: List<Int>, val visible: Boolean = true) {
    APPEARANCE(
        R.string.set_appearance,
        R.string.set_appearance_sum,
        Icons.Outlined.Palette,
        listOf(
            R.string.set_theme, R.string.set_dynamic_color, R.string.set_cover_accent, R.string.set_dim_top_bars, R.string.set_amoled,
            R.string.set_accent, R.string.set_accent_custom, R.string.set_vivid_glass, R.string.set_app_icon, R.string.set_language,
            R.string.set_time_format, R.string.set_haptics, R.string.set_reduce_motion, R.string.set_paper_press,
            R.string.set_widgets, R.string.set_widget_style, R.string.set_audio_widget_layout,
            R.string.set_audio_widget_background, R.string.set_widget_show_covers,
            R.string.set_widget_show_percent, R.string.set_widget_show_badges,
            R.string.set_discover_preferences, R.string.set_discover_banner_style,
            R.string.set_discover_auto_rotate, R.string.set_discover_hide_carousels,
        ),
    ),
    NAVIGATION(R.string.set_navigation, R.string.set_navigation_sum, Icons.Outlined.CallToAction, listOf(R.string.set_nav_labels, R.string.set_nav_tabs, R.string.set_nav_reset)),
    LIBRARY(R.string.set_library, R.string.set_library_sum, Icons.Outlined.LocalLibrary, listOf(R.string.set_lib_layout, R.string.set_lib_header_style, R.string.set_grid, R.string.set_columns, R.string.set_cover_badge, R.string.set_lib_show_author, R.string.set_lib_show_progress, R.string.set_lib_show_unread, R.string.set_show_continue, R.string.set_lib_recent, R.string.set_lib_compact, R.string.set_lib_move, R.string.set_lib_unified, R.string.set_hide_covers, R.string.set_import_mode, R.string.set_folders, R.string.set_auto_scan, R.string.set_scan_now, R.string.set_ask_delete, R.string.set_widget_shelf)),
    PROFILE(R.string.set_profile, R.string.set_profile_sum, Icons.Outlined.BarChart, listOf(R.string.set_profile_blocks, R.string.set_profile_stats, R.string.set_profile_milestones, R.string.set_profile_top, R.string.set_profile_recent, R.string.set_profile_share)),
    READER(R.string.set_reader, R.string.set_reader_sum, Icons.AutoMirrored.Outlined.MenuBook, listOf(R.string.set_fullscreen, CoreR.string.reader_transparent_bars, R.string.set_cutout, R.string.set_tap_turn, R.string.set_volume_keys, R.string.set_screen_timeout, R.string.set_orientation, R.string.set_font_size, R.string.set_line_height, R.string.set_margins, R.string.set_paged, R.string.set_chapter_buttons, R.string.set_overscroll_pull, R.string.set_docx_pages, R.string.set_hyphenation, R.string.set_bionic_reading, R.string.set_header_redundancy, R.string.set_publisher_styles, R.string.set_reader_theme, R.string.set_word_tap, R.string.set_web_search, R.string.set_tts_speed, R.string.set_tts_rules, R.string.set_tts_voices, R.string.set_tts_install, R.string.set_reading_stats)),
    MANGA(R.string.set_manga, R.string.set_manga_sum, Icons.Outlined.Collections, listOf(R.string.set_direction, R.string.set_scale, R.string.set_dual_page, R.string.set_crop_borders, R.string.set_tap_zones, R.string.set_preload, R.string.set_page_number, R.string.set_grayscale, R.string.set_skip_fractional_chapters, R.string.set_pdf_mode, R.string.set_pdf_night, R.string.set_pdf_write_annotations, R.string.set_ocr_language)),
    SELECTION(R.string.set_selection, R.string.set_selection_sum, Icons.Outlined.TextFields, listOf(R.string.set_selection_actions, R.string.set_custom_actions)),
    QUICK_ACTIONS(R.string.set_quick, R.string.set_quick_sum, Icons.Outlined.TouchApp, listOf(R.string.set_radial_drag, R.string.set_radial_labels, R.string.set_page_menu_style, R.string.set_selection_menu_style, R.string.set_page_actions, R.string.set_reader_bar)),
    TRANSLATION(R.string.set_translation, R.string.set_translation_sum, Icons.Outlined.Translate, listOf(R.string.set_translation_mode, R.string.set_engine, R.string.set_target_lang, R.string.set_source_lang, R.string.set_deepl_key, R.string.set_libre_url, R.string.set_llm_url, R.string.set_llm_model, R.string.set_llm_prompt, R.string.set_language_packs, R.string.set_online_dictionary, R.string.set_dictionaries, R.string.set_daily_goal, R.string.set_reminder, R.string.set_review_modes)),
    CATALOG(R.string.set_catalog, R.string.set_catalog_sum, Icons.Outlined.Public, listOf(R.string.set_metadata_provider, R.string.set_metadata_provider_manga, R.string.set_metadata_provider_novel, R.string.set_update_interval, R.string.set_update_restrictions, R.string.set_update_restriction_started, R.string.set_update_restriction_unread, R.string.set_update_restriction_unstarted, R.string.set_update_restriction_completed, R.string.set_update_restriction_publication_ended, R.string.set_update_excluded_shelves, R.string.set_update_wifi, R.string.set_show_nsfw, R.string.set_catalog_hide_nsfw_feed, R.string.set_always_open_browser, R.string.set_incognito, R.string.set_extensions, R.string.set_hidden_sources, R.string.set_revoke_trust)),
    RECOMMENDATIONS(R.string.set_recommendations, R.string.set_recommendations_sum, Icons.Outlined.AutoAwesome, listOf(R.string.set_rec_enabled, R.string.set_rec_genres, R.string.set_rec_influences, R.string.set_rec_use_history, R.string.set_rec_hidden_works, R.string.set_rec_description_model, R.string.set_rec_reset)),
    YOUTUBE(R.string.set_youtube, R.string.set_youtube_sum, Icons.Outlined.SmartDisplay, listOf(R.string.set_youtube_account, R.string.set_youtube_sign_in, R.string.set_youtube_sign_out)),
    TRACKING(R.string.set_tracking, R.string.set_tracking_sum, Icons.Outlined.TrackChanges, listOf(R.string.set_track_auto, R.string.set_track_align, R.string.set_track_push, R.string.set_track_keys)),
    DOWNLOADS(R.string.set_downloads, R.string.set_downloads_sum, ActionIcons.Download, listOf(R.string.set_download_wifi, R.string.set_parallel, R.string.set_page_threads, R.string.set_auto_download_new, R.string.set_download_ahead, R.string.set_download_retries, R.string.set_auto_delete, R.string.set_pack_cbz, R.string.set_repair_downloads, R.string.set_storage, R.string.set_clear_cache)),
    NETWORK(R.string.set_network, R.string.set_network_sum, Icons.Outlined.DataUsage, listOf(R.string.set_download_wifi, R.string.set_net_update_wifi, R.string.set_models_wifi, R.string.set_data_saver, R.string.set_covers_mobile, R.string.set_warn_mobile, R.string.set_traffic, R.string.set_traffic_reset)),
    BACKUP(R.string.set_backup, R.string.set_backup_sum, Icons.Outlined.Backup, listOf(R.string.set_backup_create, R.string.set_backup_restore, R.string.set_mihon_import, R.string.set_kotatsu_import, R.string.set_kotatsu_export, R.string.set_auto_backup, R.string.set_backup_folder, R.string.set_backup_keep, R.string.set_reset_all)),
    SYNC(R.string.set_sync_section, R.string.set_sync_section_sum, Icons.Outlined.CloudSync, listOf(R.string.set_sync, R.string.set_sync_now, R.string.set_sync_method, R.string.set_sync_folder, R.string.set_webdav_url, R.string.set_github_token, R.string.set_github_repo, R.string.set_github_create, R.string.set_sync_check, R.string.set_sync_on_start, R.string.set_sync_on_exit, R.string.set_sync_interval, R.string.set_sync_wifi_only, R.string.set_sync_progress, R.string.set_sync_annotations, R.string.set_sync_bookmarks, R.string.set_sync_words, R.string.set_sync_track_links, R.string.set_sync_catalog, R.string.set_sync_book_files, R.string.set_sync_deletions, R.string.set_sync_problems)),
    NOTIFICATIONS(R.string.set_notifications, R.string.set_notifications_sum, Icons.Outlined.Notifications, listOf(R.string.set_notify_permission, R.string.set_notify_system, R.string.set_notify_new_chapters, R.string.set_notify_podcast_episodes, R.string.set_notify_downloads, R.string.set_notify_sync, R.string.set_notify_backup, R.string.set_notify_tasks, R.string.set_notify_reminders, R.string.set_notify_app_update, R.string.set_notify_quiet_on, R.string.set_notify_recent, R.string.set_notify_test)),
    SYNC_PROBLEMS(R.string.set_sync_problems, R.string.set_sync_problems_sum, Icons.Outlined.ErrorOutline, emptyList(), visible = false),
    SECURITY(R.string.set_security, R.string.set_security_sum, Icons.Outlined.Lock, listOf(R.string.set_app_lock, R.string.set_change_pin, R.string.set_biometric, R.string.set_lock_timeout, R.string.set_secure_screen)),
    FONTS(R.string.set_fonts, R.string.set_fonts_sum, Icons.Outlined.FontDownload, listOf(R.string.set_font_import)),
    ADVANCED(R.string.set_advanced, R.string.set_advanced_sum, ActionIcons.Adjust, listOf(R.string.set_verbose_logging, R.string.set_error_log, R.string.set_reset_onboarding, R.string.set_reset_hints)),
    LOGS(R.string.set_error_log, R.string.set_error_log_sum, Icons.Outlined.BugReport, emptyList(), visible = false),
    STORAGE(R.string.set_storage, R.string.set_storage_sum, Icons.Outlined.Storage, emptyList(), visible = false),
    ABOUT(R.string.set_about, R.string.set_about_sum, Icons.Outlined.Info, listOf(R.string.set_version, R.string.set_check_updates, R.string.set_update_auto, R.string.set_update_skip_clear, R.string.set_about_author, R.string.set_about_source, R.string.set_about_releases, R.string.set_about_issues, R.string.set_license, R.string.set_privacy, R.string.set_libraries)),
}

/** Links from settings to screens owned by other features. */
data class SettingsLinks(
    val onOpenDictionaries: () -> Unit = {},
    val onOpenLanguagePacks: () -> Unit = {},
    val onOpenExtensions: () -> Unit = {},
    val onOpenDownloads: () -> Unit = {},
    val onOpenStats: () -> Unit = {},
    /** Opens Google's sign-in page in the in-app browser; its cookies are the YouTube session. */
    val onOpenYouTubeLogin: () -> Unit = {},
)

@Composable
internal fun <T> Pref<*, T>.state(): State<T> = flow.collectAsStateWithLifecycle(initialValue = default)

/** Like [state], but tells "not set" from a value the Keystore cannot open right now. */
@Composable
internal fun SecretPref.storedSecret(): State<SecretState> =
    secretState.collectAsStateWithLifecycle(initialValue = SecretState.Empty)

/**
 * Settings root with search; sections open inside the same destination. With [onSelectSection] the root only lists
 * (a two-pane list): sections and search results go to the caller with the option's anchor, which another instance
 * opens via [initialSection] and [initialAnchor].
 */
@Suppress("SpreadOperator") // getString takes a vararg; the event stores its arguments as a list.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    links: SettingsLinks,
    onBack: (() -> Unit)? = null,
    initialSection: SettingsSection? = null,
    initialAnchor: String? = null,
    onSelectSection: ((SettingsSection, String?) -> Unit)? = null,
) {
    var section by rememberSaveable { mutableStateOf(initialSection) }
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { SettingsFocus() }
    LaunchedEffect(initialAnchor) { if (initialAnchor != null) focus.request(initialAnchor) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val resources = LocalResources.current
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val activeAction by viewModel.activeAction.collectAsStateWithLifecycle()
    val restoreControl by viewModel.restoreControl.collectAsStateWithLifecycle()
    var restoreResult by remember { mutableStateOf<RestoreResult?>(null) }
    val updateAvailable by viewModel.updates.available.collectAsStateWithLifecycle(null)
    val updateState by viewModel.updates.state.collectAsStateWithLifecycle()
    // An APK that is already downloaded is no longer "available": the card offers the install instead.
    val updateReady = updateState is UpdateState.ReadyToInstall && updateAvailable != null

    LaunchedEffect(viewModel) {
        viewModel.events.collect { e ->
            when (e) {
                is SettingsEvent.Message -> launch { snackbar.showSnackbar(resources.getString(e.res, *e.args.toTypedArray())) }
                is SettingsEvent.Failure -> launch { snackbar.showSnackbar(errorMessage(context, e.error)) }
                is SettingsEvent.Restored -> restoreResult = e.result
            }
        }
    }
    BackHandler(enabled = section == null && query.isNotEmpty()) { query = "" }

    val rootList = rememberLazyListState()
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val searchHeader = rememberCollapsibleSearchHeader("settings-root")
    val searchFocusRequester = remember { FocusRequester() }
    var focusSearchOnExpand by remember { mutableStateOf(false) }
    val compactAllowed = density.fontScale < 1.5f && configuration.screenWidthDp >= 340
    val headerCompact = section == null && compactAllowed && searchHeader.compact && query.isBlank()
    var expandedHeaderPx by remember(density) { mutableIntStateOf(0) }
    var lastHeaderPx by remember { mutableIntStateOf(0) }
    var wasHeaderCompact by remember { mutableStateOf(headerCompact) }
    var headerSettling by remember { mutableStateOf(false) }
    LaunchedEffect(headerCompact) {
        if (headerCompact != wasHeaderCompact) {
            wasHeaderCompact = headerCompact
            headerSettling = true
            delay(CollapsibleSearchMs + 60L)
            headerSettling = false
        }
    }
    LaunchedEffect(lastHeaderPx, headerCompact, headerSettling, section) {
        if (section == null && !headerCompact && lastHeaderPx > 0) {
            expandedHeaderPx = if (headerSettling) maxOf(expandedHeaderPx, lastHeaderPx) else lastHeaderPx
        }
    }
    LaunchedEffect(query, compactAllowed, section) {
        if (query.isNotBlank() || !compactAllowed || section != null) {
            searchHeader.expand()
        }
    }
    LaunchedEffect(rootList, section) {
        if (section == null) {
            snapshotFlow { rootList.firstVisibleItemIndex == 0 && rootList.firstVisibleItemScrollOffset == 0 }
                .distinctUntilChanged()
                .collect { atTop -> if (atTop) searchHeader.expand() }
        }
    }
    if (section == null && onBack == null) OnTabReselect { reduced ->
        searchHeader.expand()
        if (reduced) rootList.scrollToItem(0) else rootList.animateScrollToItem(0)
    }

    CompositionLocalProvider(LocalSettingsFocus provides focus) {
        Box(Modifier.fillMaxSize()) {
            val snackbarBackdrop = rememberHazeState()
            val hasSnackbar = snackbar.currentSnackbarData != null
            HierarchicalDeck(
                current = section,
                canGoBack = { s -> s != null && s != initialSection },
                parentOf = { s -> s?.parentSection() },
                depthOf = { it.depth() },
                onBackCommit = { section = it },
                modifier = Modifier.fillMaxSize().then(if (hasSnackbar) Modifier.hazeSource(snackbarBackdrop) else Modifier),
                label = "settings",
            ) { page ->
                val pageBackdrop = rememberHazeState()
                val isRootHeader = page == null && onBack == null
                val rootTopInset = with(density) { expandedHeaderPx.toDp() }

                Scaffold(
                    modifier = if (page == null) Modifier.nestedScroll(searchHeader) else Modifier,
                    contentWindowInsets = topLevelContentInsets(),
                    topBar = {
                        GlassTopBarBackground(pageBackdrop) {
                            Column(
                                Modifier.fillMaxWidth().onSizeChanged {
                                    if (page == null) lastHeaderPx = it.height
                                },
                            ) {
                                if (isRootHeader) {
                                    CollapsibleSearchHeaderRows(
                                        compact = headerCompact,
                                        collapsedButtonsWidth = 56.dp,
                                        rowOffset = 48.dp,
                                        title = {
                                            Row(
                                                Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 52.dp).padding(horizontal = Dimens.l),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    stringResource(CoreR.string.settings),
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                UpdateTopBarBadge()
                                            }
                                        },
                                    ) { collapsed, hintModifier ->
                                        LaunchedEffect(focusSearchOnExpand, collapsed) {
                                            if (focusSearchOnExpand && !collapsed) {
                                                searchFocusRequester.requestFocus()
                                                focusSearchOnExpand = false
                                            }
                                        }
                                        val searchLabel = stringResource(R.string.set_search)
                                        Box(
                                            Modifier.statusBarsPadding().padding(end = Dimens.l, top = 2.dp, bottom = Dimens.s),
                                        ) {
                                            SearchField(
                                                query = query,
                                                onQueryChange = { query = it },
                                                placeholder = searchLabel,
                                                focusRequester = searchFocusRequester,
                                                placeholderModifier = hintModifier,
                                                compact = collapsed,
                                            )
                                            if (collapsed) {
                                                Box(
                                                    Modifier.matchParentSize()
                                                        .clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = null,
                                                            role = Role.Button,
                                                        ) {
                                                            searchHeader.expand()
                                                            focusSearchOnExpand = true
                                                        }
                                                        .semantics { contentDescription = searchLabel },
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    TopAppBar(
                                        colors = glassTopBarColors(),
                                        title = { TopBarTitle(stringResource(page?.title ?: CoreR.string.settings)) },
                                        navigationIcon = {
                                            val back: (() -> Unit)? = when {
                                                page != null && page != initialSection -> ({ section = page.parentSection() })
                                                else -> onBack
                                            }
                                            if (back != null) {
                                                GlassIconButton(onClick = back) {
                                                    Icon(ActionIcons.Back, stringResource(CoreR.string.back))
                                                }
                                            }
                                        },
                                    )
                                    if (page == null) {
                                        SearchField(
                                            query = query,
                                            onQueryChange = { query = it },
                                            placeholder = stringResource(R.string.set_search),
                                            modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                                        )
                                    }
                                }
                                ExpandVisibility(visible = busy && activeAction == null) {
                                    YomuProgressBar(Modifier.fillMaxWidth().padding(horizontal = Dimens.l))
                                }
                            }
                        }
                    },
                ) { padding ->
                    TopLevelBody(padding, Modifier.hazeSource(pageBackdrop), drawBehindTopBar = true) {
                        if (page == null) {
                            SettingsRoot(
                                query = query,
                                listState = rootList,
                                settings = viewModel.settings,
                                topInset = if (isRootHeader && rootTopInset > 0.dp) rootTopInset else padding.calculateTopPadding(),
                                update = updateAvailable,
                                updateReady = updateReady,
                                onUpdate = {
                                    if (onSelectSection != null) onSelectSection(SettingsSection.ABOUT, null) else section = SettingsSection.ABOUT
                                    viewModel.updates.openDetails()
                                },
                                onOpen = { if (onSelectSection != null) onSelectSection(it, null) else section = it },
                                onOpenResult = { e ->
                                    if (onSelectSection != null) onSelectSection(e.section, e.anchor)
                                    else {
                                        focus.request(e.anchor)
                                        section = e.section
                                    }
                                },
                                incognito = viewModel.settings.incognito.state().value,
                                onIncognito = { on -> viewModel.set(viewModel.settings.incognito, on) },
                            )
                        } else {
                            CompositionLocalProvider(app.yomu.core.ui.components.LocalSettingsStyle provides true) {
                                SectionContent(page, viewModel, links, onOpen = { section = it }, topInset = padding.calculateTopPadding())
                            }
                        }
                    }
                }
            }
            YomuSnackbarHost(
                hostState = snackbar,
                backdrop = snackbarBackdrop,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = navBarBottomPadding(Dimens.s)),
            )
        }
    }

    restoreControl?.let { control ->
        val phase by control.phase.collectAsStateWithLifecycle()
        YomuDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.set_backup_restore)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(when (phase) {
                        RestorePhase.PREPARING -> R.string.set_restore_preparing
                        RestorePhase.CANCELLING -> R.string.set_restore_cancelling
                        RestorePhase.APPLYING -> R.string.set_restore_applying
                    }))
                    YomuProgressBar(Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                if (phase == RestorePhase.PREPARING) {
                    YomuSecondaryButton(onClick = { control.cancel() }) { Text(stringResource(CoreR.string.cancel)) }
                }
            },
        )
    } ?: restoreResult?.let { result ->
        YomuDialog(
            onDismissRequest = { restoreResult = null },
            title = { Text(stringResource(R.string.set_restore_restart_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.set_restore_done, result.rows, result.files))
                    result.settingsApplied?.let { applied ->
                        Text(stringResource(if (applied) R.string.set_restore_settings_done else R.string.set_restore_settings_failed))
                    }
                    Text(stringResource(if (result.syncReset) R.string.set_restore_sync_done else R.string.set_restore_sync_failed))
                    if (result.canRetry) {
                        YomuTextButton(onClick = { viewModel.retryRestoreFollowUp(result) }, enabled = !busy) {
                            Text(stringResource(CoreR.string.retry))
                        }
                    }
                    Text(stringResource(R.string.set_restore_restart_text))
                }
            },
            confirmButton = {
                GlassButton(accent = true, onClick = { restoreResult = null; restartApp(context) }, enabled = !busy) { Text(stringResource(R.string.set_restart)) }
            },
            dismissButton = {
                val hide = LocalSheetDismiss.current ?: { restoreResult = null }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(R.string.set_later)) }
            },
        )
    }
}

@Composable
private fun SettingsRoot(
    settings: app.yomu.core.datastore.AppSettings,
    query: String,
    listState: LazyListState,
    update: String?,
    updateReady: Boolean,
    onUpdate: () -> Unit,
    onOpen: (SettingsSection) -> Unit,
    onOpenResult: (SettingsSearchEntry) -> Unit,
    incognito: Boolean,
    onIncognito: (Boolean) -> Unit,
    topInset: Dp = 0.dp,
) {
    val q = query.trim()
    // Building the localized index looks up every preference and its summary.
    val results = if (q.isEmpty()) emptyList() else {
        val index = rememberSettingsIndex()
        remember(q, index) { filterSettings(index, q) }
    }
    val root = stringResource(CoreR.string.settings)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl)),
    ) {
        if (q.isNotEmpty()) {
            if (results.isEmpty()) item(key = "none") { EmptyState(stringResource(R.string.set_search_none), Modifier.fillParentMaxHeight(0.6f), icon = Icons.Outlined.SearchOff) }
            if (results.isNotEmpty()) item(key = "results") {
                SettingsGroup {
                    results.forEach { e -> SettingsRow(e.section.icon, e.title, if (e.anchor == null) root else "$root › ${e.sectionTitle}") { onOpenResult(e) } }
                }
            }
        } else {
            // The app card stays on top of the root: icon, name, version and author, one tap to "About".
            item(key = "about") {
                val context = LocalContext.current
                val (version, code) = remember { appVersion(context) }
                AboutHeader(version, code, onClick = { onOpen(SettingsSection.ABOUT) })
            }
            if (update != null) item(key = "update") { UpdateCard(update, ready = updateReady, onClick = onUpdate) }
            item(key = "quick") {
                val ds by app.yomu.core.network.DataSaver.state.collectAsStateWithLifecycle()
                SettingsGroup(active = incognito || ds.active) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).toggleable(value = incognito, role = Role.Switch, onValueChange = onIncognito).padding(horizontal = Dimens.l, vertical = Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.l),
                    ) {
                        SettingsIcon(Icons.Outlined.VisibilityOff, active = incognito)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(CoreR.string.incognito_mode), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(CoreR.string.incognito_mode_sum), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        YomuSwitch(checked = incognito, onCheckedChange = null)
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 68.dp, end = Dimens.l),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                    )
                    val dsSummary = when {
                        ds.active -> stringResource(R.string.set_ds_status_active)
                        ds.mode == app.yomu.core.network.DataSaverMode.MOBILE_ONLY -> stringResource(R.string.set_ds_status_standby)
                        else -> stringResource(R.string.set_ds_status_off)
                    }
                    SettingsRow(
                        icon = Icons.Outlined.DataUsage,
                        title = stringResource(R.string.set_ds_header),
                        summary = dsSummary,
                        onClick = { onOpen(SettingsSection.NETWORK) },
                    )
                }
            }
            ROOT_GROUPS.forEach { (title, sections) ->
                item(key = title) {
                    Text(
                        stringResource(title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = Dimens.xl, top = Dimens.m, bottom = Dimens.xxs).semantics { heading() },
                    )
                    if (title == R.string.set_group_appearance && LocalDensity.current.fontScale <= 1.3f) {
                        PersonalizationCards(settings, sections, onOpen)
                    } else SettingsGroup {
                        sections.forEachIndexed { index, section ->
                            if (index > 0) HorizontalDivider(
                                modifier = Modifier.padding(start = 68.dp, end = Dimens.l),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                            )
                            SettingsRow(section.icon, stringResource(section.title), stringResource(section.summary)) { onOpen(section) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The compact root of the settings (B2): appearance, reading, library and catalog, trackers and sync, downloads and
 * storage, backups, and the app itself. Rare network and diagnostic screens live inside the group they belong to.
 */
private val ROOT_GROUPS = listOf(
    R.string.set_group_appearance to listOf(SettingsSection.APPEARANCE, SettingsSection.NAVIGATION),
    R.string.set_group_reading to listOf(
        SettingsSection.READER, SettingsSection.MANGA, SettingsSection.SELECTION, SettingsSection.QUICK_ACTIONS, SettingsSection.FONTS,
        SettingsSection.TRANSLATION,
    ),
    R.string.set_group_library to listOf(
        SettingsSection.LIBRARY, SettingsSection.CATALOG, SettingsSection.RECOMMENDATIONS, SettingsSection.PROFILE, SettingsSection.NOTIFICATIONS,
    ),
    R.string.set_group_trackers to listOf(SettingsSection.TRACKING, SettingsSection.SYNC),
    R.string.set_group_downloads to listOf(SettingsSection.DOWNLOADS, SettingsSection.NETWORK),
    R.string.set_group_online to listOf(SettingsSection.YOUTUBE),
    R.string.set_group_backup to listOf(SettingsSection.BACKUP),
    R.string.set_group_security to listOf(SettingsSection.SECURITY),
    R.string.set_group_about to listOf(SettingsSection.ABOUT, SettingsSection.ADVANCED),
)

@Composable
private fun PersonalizationCards(
    settings: app.yomu.core.datastore.AppSettings,
    sections: List<SettingsSection>,
    onOpen: (SettingsSection) -> Unit,
) {
    val order by settings.navTabOrder.state()
    val hidden by settings.navTabsHidden.state()
    val tabs = remember(order, hidden) { NavTab.visible(order, hidden) }
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        sections.forEach { section ->
            val appearance = section == SettingsSection.APPEARANCE
            val accent = if (appearance) colors.primary else colors.secondary
            val interaction = remember(section) { MutableInteractionSource() }
            Surface(
                onClick = { onOpen(section) },
                interactionSource = interaction,
                modifier = Modifier.weight(1f).fillMaxHeight().glassCardPress(interaction),
                shape = MaterialTheme.shapes.extraLarge,
                color = Color.Transparent,
            ) {
                Column(
                    Modifier.glassFinish(GlassFinishRole.Tool, MaterialTheme.shapes.extraLarge)
                        .padding(Dimens.m),
                    verticalArrangement = Arrangement.spacedBy(Dimens.m),
                ) {
                    Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.CenterStart) {
                        if (appearance) {
                            Row(horizontalArrangement = Arrangement.spacedBy((-7).dp)) {
                                listOf(colors.primary, colors.secondary, colors.tertiary, colors.surface).forEach { swatch ->
                                    Box(
                                        Modifier.size(34.dp).background(colors.onSurface.copy(alpha = 0.16f), CircleShape)
                                            .padding(1.dp).background(swatch, CircleShape),
                                    )
                                }
                            }
                        } else {
                            Row(
                                Modifier.fillMaxWidth().height(36.dp)
                                    .background(colors.surfaceContainerHighest.copy(alpha = 0.65f), CircleShape)
                                    .padding(horizontal = Dimens.xs),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                tabs.forEach { tab ->
                                    val selected = tab == NavTab.SETTINGS
                                    Box(
                                        Modifier.weight(1f).height(26.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.icon,
                                            null,
                                            Modifier.size(16.dp),
                                            tint = if (selected) colors.onSurface else colors.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(section.title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(ActionIcons.ChevronRight, null, Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun Modifier.settingsListSurface(): Modifier =
    padding(horizontal = Dimens.l, vertical = Dimens.xxs)
        .clip(MaterialTheme.shapes.medium)
        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f))

@Composable
internal fun SettingsIcon(icon: ImageVector, active: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val tint by animateColorAsState(
        targetValue = if (active) colors.primary else colors.onSurface,
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "settings-icon-tint",
    )
    Box(
        Modifier.size(36.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (icon == Icons.Outlined.VisibilityOff) {
            VisibilitySlashIcon(hidden = active, modifier = Modifier.size(20.dp), tint = tint)
        } else Icon(icon, null, Modifier.size(20.dp), tint = tint)
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, summary: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clickable(interaction, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = Dimens.l, vertical = Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.l),
    ) {
        Box(Modifier.actionIconPress(interaction)) { SettingsIcon(icon) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(ActionIcons.ChevronRight, null, Modifier.size(16.dp).actionChevronPress(interaction), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun SettingsSection.parentSection(): SettingsSection? = when (this) {
    SettingsSection.LOGS -> SettingsSection.ADVANCED
    SettingsSection.STORAGE -> SettingsSection.DOWNLOADS
    SettingsSection.SYNC_PROBLEMS -> SettingsSection.SYNC
    else -> null
}

private fun SettingsSection?.depth(): Int = when (this) {
    null -> 0
    SettingsSection.LOGS, SettingsSection.STORAGE, SettingsSection.SYNC_PROBLEMS -> 2
    else -> 1
}

@Composable
private fun SectionContent(s: SettingsSection, vm: SettingsViewModel, links: SettingsLinks, onOpen: (SettingsSection) -> Unit, topInset: Dp = 0.dp) {
    when (s) {
        SettingsSection.LOGS -> ErrorLogSection(vm, topInset = topInset)
        SettingsSection.FONTS -> FontsSection(vm, topInset = topInset)
        SettingsSection.SELECTION -> SelectionSection(vm, topInset = topInset)
        SettingsSection.NAVIGATION -> NavigationSection(vm, topInset = topInset)
        SettingsSection.QUICK_ACTIONS -> QuickActionsSection(vm, onOpenSelection = { onOpen(SettingsSection.SELECTION) }, topInset = topInset)
        SettingsSection.SYNC_PROBLEMS -> SyncProblemsSection(vm, topInset = topInset)
        else -> ScrollSection(topInset) {
            when (s) {
                SettingsSection.APPEARANCE -> AppearanceSection(vm)
                SettingsSection.LIBRARY -> LibrarySection(vm)
                SettingsSection.PROFILE -> ProfileSection(vm)
                SettingsSection.READER -> ReaderSection(vm, links)
                SettingsSection.MANGA -> MangaSection(vm)
                SettingsSection.TRANSLATION -> TranslationSection(vm, links)
                SettingsSection.CATALOG -> CatalogSection(vm, links)
                SettingsSection.RECOMMENDATIONS -> RecommendationsSection()
                SettingsSection.DOWNLOADS -> DownloadsSection(vm, links, onOpenStorage = { onOpen(SettingsSection.STORAGE) })
                SettingsSection.STORAGE -> StorageSection(vm)
                SettingsSection.NETWORK -> NetworkSection(vm)
                SettingsSection.BACKUP -> BackupSection(vm, onOpenSync = { onOpen(SettingsSection.SYNC) })
                SettingsSection.SYNC -> SyncSection(vm, onOpenProblems = { onOpen(SettingsSection.SYNC_PROBLEMS) })
                SettingsSection.NOTIFICATIONS -> NotificationsSection(vm)
                SettingsSection.YOUTUBE -> YouTubeSection(links)
                SettingsSection.TRACKING -> TrackingSection(vm)
                SettingsSection.SECURITY -> SecuritySection(vm)
                SettingsSection.ADVANCED -> AdvancedSection(vm, onOpenLogs = { onOpen(SettingsSection.LOGS) })
                SettingsSection.ABOUT -> AboutSection(vm)
            }
        }
    }
}

@Composable
internal fun ScrollSection(topInset: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = topInset, bottom = navBarBottomPadding(Dimens.xl)),
        content = content,
    )
}

/** Restarts the app process (used after restoring a backup). */
fun restartApp(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    if (intent != null) runCatching { context.startActivity(intent) }
    (context as? Activity)?.finishAffinity()
    Runtime.getRuntime().exit(0)
}
