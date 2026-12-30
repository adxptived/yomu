package app.yomu.feature.catalog

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.automirrored.outlined.LabelOff
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.AnimatedCheckIcon
import app.yomu.core.ui.components.AnimatedCountLabel
import app.yomu.core.ui.components.BookmarkAnimatedIcon
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.CoverTypeBadge
import app.yomu.core.ui.components.workTypeIcon
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.FilterAdjustIcon
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.LayersSpreadIcon
import app.yomu.core.ui.components.LocalGlassPillInteraction
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.RecommendationsGuideDialog
import app.yomu.core.ui.components.RefreshSpinIcon
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetAction
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuPullToRefresh
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSectionHeader
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.actionChevronPress
import app.yomu.core.ui.components.actionIconPress
import app.yomu.core.ui.components.glassCardPress
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.pressPulse
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.catalog.GenreMatcher
import app.yomu.domain.recommendations.EditionAvailability
import app.yomu.domain.recommendations.ExpandSearchPlan
import app.yomu.domain.recommendations.RecommendationItem
import app.yomu.domain.recommendations.RecommendationReason
import app.yomu.domain.recommendations.RecommendationReasonKind
import app.yomu.domain.recommendations.RecommendationShelf
import app.yomu.domain.recommendations.RecommendationShelfKind
import app.yomu.domain.recommendations.TagPreferenceState
import app.yomu.source.SourceContent
import java.util.Locale

/**
 * Compact header controls rendered inside [CatalogHeaderRows] when the 3rd tab ("Recommendations") is active.
 * Collapses cleanly to icon buttons on scroll without crowding the tabs row.
 */
@Composable
internal fun RecommendationsTopControls(
    collapsed: Boolean,
    selectedSourcesCount: Int,
    activeGenresCount: Int,
    streamAvailable: Boolean,
    onOpenSourcePicker: () -> Unit,
    onOpenGenresEditor: () -> Unit,
    onOpenStream: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var sourcesTrigger by remember { mutableIntStateOf(0) }
    var settingsTrigger by remember { mutableIntStateOf(0) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = Dimens.m, top = 2.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        if (!collapsed) {
            GlassPill(
                onClick = { sourcesTrigger += 1; onOpenSourcePicker() },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Dimens.m, vertical = Dimens.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    LayersSpreadIcon(
                        trigger = sourcesTrigger,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (selectedSourcesCount > 0) {
                            stringResource(R.string.rec_sources_button_count, selectedSourcesCount)
                        } else {
                            stringResource(R.string.rec_sources_button)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            GlassPill(
                onClick = onOpenGenresEditor,
            ) {
                val pillInteraction = LocalGlassPillInteraction.current
                val iconMotion = if (pillInteraction != null) Modifier.actionIconPress(pillInteraction) else Modifier
                Row(
                    modifier = Modifier.padding(horizontal = Dimens.m, vertical = Dimens.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Icon(
                        Icons.Filled.LocalOffer,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp).then(iconMotion),
                    )
                    Text(
                        text = if (activeGenresCount > 0) {
                            "${stringResource(R.string.rec_genres_short)} · $activeGenresCount"
                        } else {
                            stringResource(R.string.rec_genres_short)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
                GlassIconButton(onClick = { settingsTrigger += 1; onOpenSettings() }) {
                    FilterAdjustIcon(
                        active = activeGenresCount > 0,
                        trigger = settingsTrigger,
                        contentDescription = stringResource(R.string.rec_settings_cd),
                    )
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
                if (streamAvailable) {
                    GlassIconButton(onClick = onOpenStream) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.rec_stream_title),
                        )
                    }
                }
                GlassIconButton(onClick = { settingsTrigger += 1; onOpenSettings() }) {
                    FilterAdjustIcon(
                        active = activeGenresCount > 0,
                        trigger = settingsTrigger,
                        contentDescription = stringResource(R.string.rec_settings_cd),
                    )
                }
            }
        }
    }
}

/**
 * Main content of the 3rd Catalog tab ("Рекомендации" / "For you").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecommendationsTabContent(
    viewModel: RecommendationsViewModel,
    listState: LazyListState,
    topInset: Dp,
    snackbar: SnackbarHostState,
    showSourcePicker: Boolean,
    onDismissSourcePicker: () -> Unit,
    showGenresEditor: Boolean,
    onOpenGenresEditor: () -> Unit,
    onDismissGenresEditor: () -> Unit,
    showStream: Boolean,
    onOpenStream: () -> Unit,
    onDismissStream: () -> Unit,
    onOpenDiscoverTab: () -> Unit,
    onOpenSourcesTab: () -> Unit,
    onOpenTitle: (Long) -> Unit,
    onOpenBook: (Long) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val russian = isRussianLocale()

    var whyItem by remember { mutableStateOf<RecommendationItem?>(null) }
    var editionsItem by remember { mutableStateOf<RecommendationItem?>(null) }
    var actionsItem by remember { mutableStateOf<RecommendationItem?>(null) }
    var hideTagItem by remember { mutableStateOf<RecommendationItem?>(null) }
    var showGuideDialog by rememberSaveable { mutableStateOf(false) }
    var lastStreamWorkIdentity by rememberSaveable { mutableStateOf<String?>(null) }

    // Load real combined source/pool/library tags whenever the Genres & Tags editor is opened.
    LaunchedEffect(showGenresEditor, russian) {
        if (showGenresEditor) viewModel.loadSourceTags(russian)
    }

    // Close all recommendation modals immediately on incognito or disable (validation spec).
    LaunchedEffect(state.incognito, state.enabled) {
        if (state.incognito || !state.enabled) {
            if (showGenresEditor) onDismissGenresEditor()
            whyItem = null
            editionsItem = null
            actionsItem = null
            hideTagItem = null
            showGuideDialog = false
            if (showSourcePicker) onDismissSourcePicker()
            if (showStream) onDismissStream()
        }
    }

    val resources = androidx.compose.ui.platform.LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is RecommendationSnackbarEvent.WorkHidden -> {
                    val result = snackbar.showSnackbar(
                        message = resources.getString(R.string.rec_hidden_toast, event.title),
                        actionLabel = resources.getString(R.string.rec_undo),
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoHideWork(event.workIdentity, event.wasAnchored)
                    }
                }
                is RecommendationSnackbarEvent.Bookmarked -> {
                    snackbar.showSnackbar(
                        message = resources.getString(R.string.rec_bookmarked_toast, event.title),
                        duration = SnackbarDuration.Short,
                    )
                }
                is RecommendationSnackbarEvent.AnchorUpdated -> {
                    val msg = if (event.anchored) {
                        resources.getString(R.string.rec_anchor_added_toast, event.title)
                    } else {
                        resources.getString(R.string.rec_anchor_removed_toast, event.title)
                    }
                    snackbar.showSnackbar(message = msg, duration = SnackbarDuration.Short)
                }
                is RecommendationSnackbarEvent.TagHidden -> {
                    snackbar.showSnackbar(
                        message = resources.getString(
                            R.string.rec_tag_hidden_toast,
                            GenreMatcher.displayName(event.tagKey, russian),
                        ),
                        duration = SnackbarDuration.Short,
                    )
                }
                is RecommendationSnackbarEvent.Message -> {
                    snackbar.showSnackbar(message = event.text, duration = SnackbarDuration.Short)
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Priority order per validation spec:
        // 1. Incognito -> 2. Disabled -> 3. Loading -> 4. First-run onboarding -> 5. Feed / Empty
        when {
            state.incognito -> {
                RecommendationsStatePane(
                    topInset = topInset,
                    icon = Icons.Outlined.VisibilityOff,
                    title = stringResource(R.string.rec_incognito_title),
                    body = stringResource(R.string.rec_incognito_body),
                    primaryText = stringResource(R.string.rec_back_to_discover),
                    onPrimary = onOpenDiscoverTab,
                    secondaryText = stringResource(R.string.rec_exit_incognito),
                    onSecondary = viewModel::exitIncognito,
                )
            }
            !state.enabled -> {
                RecommendationsStatePane(
                    topInset = topInset,
                    icon = Icons.Outlined.AutoAwesome,
                    title = stringResource(R.string.rec_disabled_title),
                    body = stringResource(R.string.rec_disabled_body),
                    primaryText = stringResource(R.string.rec_enable_action),
                    onPrimary = viewModel::enableRecommendations,
                    secondaryText = stringResource(R.string.rec_back_to_discover),
                    onSecondary = onOpenDiscoverTab,
                )
            }
            state.loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topInset),
                    contentAlignment = Alignment.Center,
                ) {
                    ExpressiveLoadingIndicator()
                }
            }
            state.showFirstRunOnboarding -> {
                RecommendationsStatePane(
                    topInset = topInset,
                    icon = Icons.Outlined.AutoAwesome,
                    title = stringResource(R.string.rec_onboarding_title),
                    body = stringResource(R.string.rec_onboarding_body),
                    primaryText = stringResource(R.string.rec_genres_tags),
                    onPrimary = { onOpenGenresEditor() },
                    secondaryText = stringResource(R.string.rec_onboarding_skip),
                    onSecondary = viewModel::skipOnboarding,
                )
            }
            else -> {
                val snapshot = state.snapshot
                val likedPrefs = remember(state.tagPreferences) {
                    state.tagPreferences.filter { it.state == TagPreferenceState.LIKED }
                }
                val excludedCount = remember(state.tagPreferences) {
                    state.tagPreferences.count { it.state == TagPreferenceState.EXCLUDED }
                }

                YomuPullToRefresh(
                    isRefreshing = state.refreshing,
                    onRefresh = { viewModel.reloadSnapshot(softRotate = true) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = topInset + Dimens.xs,
                            bottom = navBarBottomPadding(Dimens.xl),
                        ),
                        verticalArrangement = Arrangement.spacedBy(Dimens.m),
                    ) {
                        // Offline banner
                        if (state.offline) {
                            item(key = "rec_offline_banner") {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Dimens.l),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = Dimens.m, vertical = Dimens.s),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.rec_offline_banner),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        YomuTextButton(onClick = viewModel::toggleOnlyOnDevice) {
                                            Text(
                                                stringResource(
                                                    if (state.onlyOnDevice) R.string.rec_show_cached else R.string.rec_only_on_device,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // One-time profile hint banner
                        if (state.showProfileHintBanner && snapshot != null) {
                            item(key = "rec_profile_banner") {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Dimens.l),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = Dimens.m, end = Dimens.xs, top = Dimens.xs, bottom = Dimens.xs),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (snapshot.hasHistoryOnly) R.string.rec_banner_history_only
                                                else R.string.rec_banner_ratings_and_history,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        YomuTextButton(onClick = onOpenSettings) {
                                            Text(stringResource(R.string.rec_configure))
                                        }
                                        GlassIconButton(onClick = viewModel::dismissProfileBanner) {
                                            Icon(
                                                ActionIcons.Close,
                                                contentDescription = stringResource(R.string.rec_close),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Quick format filter (ShelfFormats pattern; hidden when < 2 formats available)
                        if (state.availableFormats.size >= 2) {
                            item(key = "rec_format_filter") {
                                val formats = listOf(null) + state.availableFormats
                                YomuSegmentedTabs(
                                    tabs = formats.map { type ->
                                        YomuSegmentedTab(
                                            key = type?.name ?: "ALL",
                                            label = stringResource(type?.hubLabelRes() ?: R.string.catalog_all),
                                        )
                                    },
                                    selectedKey = state.selectedFormat?.name ?: "ALL",
                                    onSelect = { key ->
                                        viewModel.selectFormat(formats.firstOrNull { (it?.name ?: "ALL") == key })
                                    },
                                    modifier = Modifier.padding(horizontal = Dimens.l),
                                    contentPadding = PaddingValues(0.dp),
                                    glass = true,
                                )
                            }
                        }

                        // Quick genre filter chips row — shown for both manual likes and inferred taste genres
                        if (state.quickGenreKeys.isNotEmpty()) {
                            item(key = "rec_genre_chips") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = Dimens.l),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                ) {
                                    item(key = "genre_all") {
                                        YomuFilterChip(
                                            selected = state.selectedGenreKey == null,
                                            onClick = { viewModel.selectGenre(null) },
                                            label = { Text(stringResource(R.string.catalog_all)) },
                                        )
                                    }
                                    items(state.quickGenreKeys, key = { "quick:$it" }) { tagKey ->
                                        YomuFilterChip(
                                            selected = state.selectedGenreKey == tagKey,
                                            onClick = {
                                                viewModel.selectGenre(
                                                    if (state.selectedGenreKey == tagKey) null else tagKey,
                                                )
                                            },
                                            label = { Text(GenreMatcher.displayName(tagKey, russian)) },
                                        )
                                    }
                                }
                            }
                        }

                        // Prominent "For you feed" entry card (like a Continue Reading card)
                        if (state.streamQueue.isNotEmpty()) {
                            item(key = "rec_feed_banner") {
                                ForYouFeedEntryCard(
                                    queue = state.streamQueue,
                                    hideCovers = state.hideCovers,
                                    onOpenFeed = onOpenStream,
                                )
                            }
                        }

                        val hero = state.activeHero
                        if (hero == null && snapshot?.primaryItems.isNullOrEmpty() && snapshot?.shelves.isNullOrEmpty()) {
                            // Empty state with actionable recovery
                            item(key = "rec_empty_state") {
                                RecommendationsEmptyFeedCard(
                                    hasSources = state.sourcePickerEntries.any { !it.isLocalLibrary },
                                    noSourcesSelected = state.profileSummary.manualSourceSelectionActive &&
                                        state.profileSummary.selectedSourceIds.isEmpty() &&
                                        !state.profileSummary.includeLocalLibrary,
                                    hasLikedOrExcluded = likedPrefs.isNotEmpty() || excludedCount > 0,
                                    offline = state.offline,
                                    onOpenSourcesTab = onOpenSourcesTab,
                                    onOpenGenres = { onOpenGenresEditor() },
                                    onExpandSearch = { viewModel.prepareExpandSearch() },
                                    onRefresh = { viewModel.reloadSnapshot(softRotate = true) },
                                )
                            }
                        } else {
                            // Hero Card (Header + "Другие" ABOVE card per spec!) with smooth shuffle transition
                            if (hero != null) {
                                item(key = "rec_hero") {
                                    val reduceMotion = LocalReduceMotion.current
                                    LaunchedEffect(hero.workIdentity) {
                                        kotlinx.coroutines.delay(1_000L)
                                        viewModel.recordImpression(hero.workIdentity)
                                    }
                                    AnimatedContent(
                                        targetState = hero,
                                        contentKey = { it.workIdentity },
                                        transitionSpec = {
                                            if (reduceMotion) {
                                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                            } else {
                                                (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { it / 12 }) togetherWith
                                                    (fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { -it / 12 })
                                            }
                                        },
                                        label = "rec-hero-shuffle",
                                        modifier = Modifier.animateItem(),
                                    ) { currentHero ->
                                        RecommendationHeroSection(
                                            item = currentHero,
                                            hideCovers = state.hideCovers,
                                            showShuffle = state.hasHeroAlternatives,
                                            russian = russian,
                                            onShuffle = viewModel::shuffleHero,
                                            onOpen = { viewModel.openVariant(currentHero.primaryVariant, onOpenTitle, onOpenBook) },
                                            onBookmark = { viewModel.bookmarkItem(currentHero) },
                                            onOpenEditions = { editionsItem = currentHero },
                                            onOpenWhy = { whyItem = currentHero },
                                        )
                                    }
                                }
                            }

                            // Primary "For your interests" shelf
                            val primary = snapshot?.primaryItems.orEmpty()
                            if (primary.isNotEmpty()) {
                                item(key = "rec_primary_shelf") {
                                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = Dimens.l),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    if (snapshot?.isColdStart == true) R.string.rec_section_fresh_neutral
                                                    else R.string.rec_section_for_your_interests,
                                                ),
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            if (!state.offline) {
                                                YomuTextButton(onClick = { viewModel.prepareExpandSearch() }) {
                                                    Text(stringResource(R.string.rec_find_more))
                                                }
                                            }
                                        }
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = Dimens.l),
                                            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                        ) {
                                            items(primary, key = { it.workIdentity }) { item ->
                                                RecommendationGridTile(
                                                    item = item,
                                                    hideCovers = state.hideCovers,
                                                    menuExpanded = actionsItem?.workIdentity == item.workIdentity,
                                                    onOpen = { viewModel.openVariant(item.primaryVariant, onOpenTitle, onOpenBook) },
                                                    onOpenMenu = { actionsItem = item },
                                                    modifier = Modifier.animateItem(),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Thematic shelves + "Already in library"
                            val shelves = snapshot?.shelves.orEmpty()
                            items(shelves, key = { it.id }) { shelf ->
                                RecommendationShelfSection(
                                    shelf = shelf,
                                    hideCovers = state.hideCovers,
                                    russian = russian,
                                    activeMenuWorkIdentity = actionsItem?.workIdentity,
                                    onOpen = { item -> viewModel.openVariant(item.primaryVariant, onOpenTitle, onOpenBook) },
                                    onOpenMenu = { item -> actionsItem = item },
                                )
                            }

                            // Strict-mode skipped untagged notice
                            val skippedCount = snapshot?.skippedUntaggedCount ?: 0
                            if (skippedCount > 0) {
                                item(key = "rec_skipped_untagged") {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = Dimens.l),
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = Dimens.m, vertical = Dimens.s),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.rec_skipped_untagged_notice, skippedCount),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f),
                                            )
                                            val briefIds = state.lastExpandOutcome?.briefCandidateIdentities.orEmpty()
                                            if (briefIds.isNotEmpty() && !state.offline) {
                                                YomuTextButton(onClick = { viewModel.enrichBriefCandidates(briefIds) }) {
                                                    Text(stringResource(R.string.rec_enrich_cards))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Exhaustion footer
                            item(key = "rec_footer") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Dimens.l, vertical = Dimens.m),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                                ) {
                                    Text(
                                        text = stringResource(R.string.rec_footer_thats_all),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (!state.offline) {
                                        YomuTextButton(onClick = { viewModel.prepareExpandSearch() }) {
                                            Text(stringResource(R.string.rec_find_more_by_genre))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Fullscreen Source Picker overlay
        if (showSourcePicker) {
            LaunchedEffect(Unit) { viewModel.refreshSourcePickerEntries() }
            RecommendationsSourcePickerOverlay(
                entries = state.sourcePickerEntries,
                initialSelectedIds = state.profileSummary.selectedSourceIds,
                initialManualMode = state.profileSummary.manualSourceSelectionActive,
                initialIncludeLocal = state.profileSummary.includeLocalLibrary,
                onApply = { ids, includeLocal, allSelected ->
                    viewModel.saveSourceSelection(ids, includeLocal, allSelected)
                    onDismissSourcePicker()
                },
                onDismiss = onDismissSourcePicker,
            )
        }

        // Fullscreen Genres & Tags Editor overlay
        if (showGenresEditor) {
            RecommendationsGenresEditorOverlay(
                initialPreferences = state.tagPreferences,
                sourceTags = state.availableSourceTags,
                loadingSourceTags = state.loadingSourceTags,
                onApply = { prefs ->
                    viewModel.saveTagPreferences(prefs)
                    onDismissGenresEditor()
                },
                onDismiss = onDismissGenresEditor,
            )
        }

        // Fullscreen TikTok-style Stream overlay ("Поток")
        if (showStream && !state.incognito && state.enabled) {
            RecommendationsStreamScreen(
                queue = state.streamQueue,
                offline = state.offline,
                hideCovers = state.hideCovers,
                initialWorkIdentity = lastStreamWorkIdentity,
                onCurrentWorkChanged = { lastStreamWorkIdentity = it },
                onOpenItem = { item ->
                    onDismissStream()
                    viewModel.openVariant(item.primaryVariant, onOpenTitle, onOpenBook)
                },
                onBookmark = viewModel::bookmarkItem,
                onToggleAnchor = { item, idx -> viewModel.toggleAnchor(item, streamCurrentIndex = idx) },
                onHide = viewModel::hideWork,
                onShowEditions = { editionsItem = it },
                onShowWhy = { whyItem = it },
                onShowMoreActions = { actionsItem = it },
                onExpandSearch = {
                    onDismissStream()
                    viewModel.prepareExpandSearch()
                },
                onRecordImpression = viewModel::recordImpression,
                onClose = onDismissStream,
                overlayModals = {
                    RecommendationModalSheets(
                        whyItem = whyItem,
                        onDismissWhy = { whyItem = null },
                        editionsItem = editionsItem,
                        onDismissEditions = { editionsItem = null },
                        actionsItem = actionsItem,
                        onDismissActions = { actionsItem = null },
                        hideTagItem = hideTagItem,
                        onDismissHideTag = { hideTagItem = null },
                        russian = russian,
                        viewModel = viewModel,
                        onOpenTitle = {
                            onDismissStream()
                            onOpenTitle(it)
                        },
                        onOpenBook = {
                            onDismissStream()
                            onOpenBook(it)
                        },
                        onOpenSettings = {
                            onDismissStream()
                            onOpenSettings()
                        },
                        onOpenGuide = { showGuideDialog = true },
                        onShowWhy = { whyItem = it },
                        onShowHideTag = { hideTagItem = it },
                    )
                },
            )
        }
    }

    if (!showStream) {
        RecommendationModalSheets(
            whyItem = whyItem,
            onDismissWhy = { whyItem = null },
            editionsItem = editionsItem,
            onDismissEditions = { editionsItem = null },
            actionsItem = actionsItem,
            onDismissActions = { actionsItem = null },
            hideTagItem = hideTagItem,
            onDismissHideTag = { hideTagItem = null },
            russian = russian,
            viewModel = viewModel,
            onOpenTitle = onOpenTitle,
            onOpenBook = onOpenBook,
            onOpenSettings = onOpenSettings,
            onOpenGuide = { showGuideDialog = true },
            onShowWhy = { whyItem = it },
            onShowHideTag = { hideTagItem = it },
        )
    }

    if (showGuideDialog) {
        RecommendationsGuideDialog(onDismiss = { showGuideDialog = false })
    }

    // "Find more by genre" confirmation sheet
    state.expandPlan?.let { plan ->
        ExpandSearchConfirmSheet(
            plan = plan,
            expanding = state.expanding,
            russian = russian,
            onConfirm = viewModel::confirmExpandSearch,
            onDismiss = viewModel::dismissExpandSearch,
        )
    }
}

@Composable
private fun RecommendationModalSheets(
    whyItem: RecommendationItem?,
    onDismissWhy: () -> Unit,
    editionsItem: RecommendationItem?,
    onDismissEditions: () -> Unit,
    actionsItem: RecommendationItem?,
    onDismissActions: () -> Unit,
    hideTagItem: RecommendationItem?,
    onDismissHideTag: () -> Unit,
    russian: Boolean,
    viewModel: RecommendationsViewModel,
    onOpenTitle: (Long) -> Unit,
    onOpenBook: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit,
    onShowWhy: (RecommendationItem) -> Unit,
    onShowHideTag: (RecommendationItem) -> Unit,
) {
    // "Why here?" explanation sheet
    whyItem?.let { item ->
        YomuSheet(onDismiss = onDismissWhy) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.l, vertical = Dimens.m),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Text(
                    text = stringResource(R.string.rec_why_here),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = item.primaryVariant.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                item.reasons.take(2).forEach { reason ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        Icon(
                            Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = formatRecommendationReason(reason, russian),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    YomuTextButton(
                        onClick = {
                            onDismissWhy()
                            onOpenGuide()
                        },
                    ) {
                        Text(stringResource(app.yomu.core.ui.R.string.rec_guide_how_it_works))
                    }
                    YomuTextButton(
                        onClick = {
                            onDismissWhy()
                            onOpenSettings()
                        },
                    ) {
                        Text(stringResource(R.string.rec_configure))
                    }
                }
            }
        }
    }

    // "Where to open" editions sheet
    editionsItem?.let { item ->
        YomuSheet(onDismiss = onDismissEditions) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.l, vertical = Dimens.m),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Text(
                    text = stringResource(R.string.rec_where_to_open),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = buildList {
                        add(item.primaryVariant.title)
                        item.primaryVariant.author?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                item.variants.forEach { variant ->
                    val isCurrent = variant.variantKey == item.primaryVariant.variantKey
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.selectManualEdition(item.workIdentity, variant.variantKey)
                                onDismissEditions()
                                viewModel.openVariant(variant, onOpenTitle, onOpenBook)
                            }
                            .padding(horizontal = Dimens.s, vertical = Dimens.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (variant.isLocal) stringResource(R.string.rec_source_library_name) else variant.sourceName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val sub = buildList {
                                variant.language?.takeIf { it.isNotBlank() }?.let { add(it.uppercase(Locale.ROOT)) }
                                val fmtRes = runCatching { SourceContent.valueOf(variant.content).hubLabelRes() }.getOrNull()
                                if (fmtRes != null) add(stringResource(fmtRes))
                                add(availabilityLabel(variant.availability))
                            }.joinToString(" · ")
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isCurrent) {
                            AnimatedCheckIcon(
                                visible = true,
                                contentDescription = stringResource(R.string.rec_state_selected),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.rec_editions_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    // Accessible card actions sheet (⋮ menu & long-press)
    actionsItem?.let { item ->
        YomuSheet(onDismiss = onDismissActions) {
            Text(
                text = item.primaryVariant.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
            )
            SettingsGroup {
                SheetAction(
                    icon = Icons.Outlined.Info,
                    label = stringResource(R.string.rec_why_here),
                    onClick = {
                        onDismissActions()
                        onShowWhy(item)
                    },
                )
                SheetRowDivider()
                SheetAction(
                    icon = if (item.isAnchored) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    label = stringResource(R.string.rec_action_more_like_this),
                    onClick = {
                        onDismissActions()
                        viewModel.toggleAnchor(item)
                    },
                )
                SheetRowDivider()
                SheetAction(
                    icon = Icons.Outlined.Block,
                    label = stringResource(R.string.rec_action_not_interested),
                    onClick = {
                        onDismissActions()
                        viewModel.hideWork(item)
                    },
                )
                if (item.primaryVariant.meaningfulGenres.isNotEmpty()) {
                    SheetRowDivider()
                    SheetAction(
                        icon = Icons.AutoMirrored.Outlined.LabelOff,
                        label = stringResource(R.string.rec_action_hide_tag),
                        onClick = {
                            onDismissActions()
                            onShowHideTag(item)
                        },
                    )
                }
                if (!item.primaryVariant.isLocal) {
                    SheetRowDivider()
                    SheetAction(
                        icon = if (item.isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        label = stringResource(R.string.rec_action_bookmark),
                        onClick = {
                            onDismissActions()
                            viewModel.bookmarkItem(item)
                        },
                    )
                }
            }
        }
    }

    // Hide specific tag picker sheet
    hideTagItem?.let { item ->
        YomuSheet(onDismiss = onDismissHideTag) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.l, vertical = Dimens.m),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Text(
                    text = stringResource(R.string.rec_hide_tag_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.rec_hide_tag_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                item.mergedGenres.forEach { tag ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                viewModel.hideTag(tag)
                                onDismissHideTag()
                            }
                            .padding(horizontal = Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = GenreMatcher.displayName(tag, russian),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendationHeroSection(
    item: RecommendationItem,
    hideCovers: Boolean,
    showShuffle: Boolean,
    russian: Boolean,
    onShuffle: () -> Unit,
    onOpen: () -> Unit,
    onBookmark: () -> Unit,
    onOpenEditions: () -> Unit,
    onOpenWhy: () -> Unit,
) {
    val variant = item.primaryVariant
    val primaryReason = item.reasons.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        // Header + "Другие" ABOVE the card (per spec & CatalogHeroCarousel parity)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = primaryReason?.let { formatRecommendationReason(it, russian) }
                        ?: stringResource(R.string.rec_hero_default_header),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showShuffle) {
                var shuffleTrigger by remember { mutableIntStateOf(0) }
                GlassPill(onClick = { shuffleTrigger += 1; onShuffle() }) {
                    Row(
                        modifier = Modifier.padding(horizontal = Dimens.s, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        RefreshSpinIcon(
                            spinning = false,
                            trigger = shuffleTrigger,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(R.string.rec_hero_shuffle),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }

        // Hero card
        YomuCard(
            onClick = onOpen,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Dimens.m),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .width(96.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(12.dp)),
                    ) {
                        CoverImage(
                            model = if (hideCovers) null else variant.coverUrl,
                            title = variant.title,
                            modifier = Modifier.fillMaxSize(),
                        )
                        CoverTypeBadge(
                            icon = workTypeIcon(contentType = variant.content),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xxs),
                    ) {
                        Text(
                            text = variant.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!variant.author.isNullOrBlank()) {
                            Text(
                                text = variant.author!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val tagsLine = buildList {
                            item.mergedGenres.take(3).forEach { add(GenreMatcher.displayName(it, russian)) }
                            val fmtRes = runCatching { SourceContent.valueOf(variant.content).hubLabelRes() }.getOrNull()
                            if (fmtRes != null) add(stringResource(fmtRes))
                        }.joinToString(" · ")
                        if (tagsLine.isNotEmpty()) {
                            Text(
                                text = tagsLine,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!variant.isLocal) {
                        GlassIconButton(onClick = onBookmark) {
                            BookmarkAnimatedIcon(
                                bookmarked = item.isBookmarked,
                                contentDescription = stringResource(R.string.rec_action_bookmark),
                                tint = if (item.isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                // Bottom row: [Source · LANG +N ›] and [Почему здесь?]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val extraCount = (item.variants.size - 1).coerceAtLeast(0)
                    val editionLabel = buildString {
                        append(if (variant.isLocal) stringResource(R.string.rec_source_library_name) else variant.sourceName)
                        if (!variant.language.isNullOrBlank()) {
                            append(" · ")
                            append(variant.language!!.uppercase(Locale.ROOT))
                        }
                        if (extraCount > 0) {
                            append(" +")
                            append(extraCount)
                        }
                    }
                    GlassPill(
                        onClick = if (item.variants.size > 1) onOpenEditions else onOpen,
                        modifier = Modifier.weight(1f, fill = false),
                    ) {
                        val pillInteraction = LocalGlassPillInteraction.current
                        val chevronMotion = if (pillInteraction != null) Modifier.actionChevronPress(pillInteraction) else Modifier
                        Row(
                            modifier = Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = editionLabel,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (item.variants.size > 1) {
                                Icon(
                                    ActionIcons.ChevronRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp).then(chevronMotion),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(Dimens.xs))
                    GlassPill(onClick = onOpenWhy) {
                        Text(
                            text = stringResource(R.string.rec_why_here),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecommendationGridTile(
    item: RecommendationItem,
    hideCovers: Boolean,
    menuExpanded: Boolean,
    onOpen: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val variant = item.primaryVariant
    val menuDesc = stringResource(R.string.rec_tile_menu_cd, variant.title)
    val tileInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val menuInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    Column(
        modifier = modifier
            .width(112.dp)
            .clip(RoundedCornerShape(12.dp))
            .pressPulse(tileInteraction, scaleOnPress = true, pulseShape = RoundedCornerShape(12.dp))
            .combinedClickable(
                interactionSource = tileInteraction,
                indication = null,
                onClick = onOpen,
                onLongClick = onOpenMenu,
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp)),
        ) {
            CoverImage(
                model = if (hideCovers) null else variant.coverUrl,
                title = variant.title,
                modifier = Modifier.fillMaxSize(),
            )
            CoverTypeBadge(
                icon = workTypeIcon(contentType = variant.content),
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                compact = true,
            )
            // Visible accessible ⋮ button (no long-press required)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(36.dp)
                    .padding(4.dp)
                    .glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.AlreadyBlurred)
                    .clickable(
                        interactionSource = menuInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onOpenMenu,
                    )
                    .semantics { contentDescription = menuDesc },
                contentAlignment = Alignment.Center,
            ) {
                MoreActionIcon(
                    expanded = menuExpanded,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp).actionIconPress(menuInteraction),
                )
            }
        }
        Text(
            text = variant.title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val russian = isRussianLocale()
        val topTag = item.mergedGenres.firstOrNull()?.let { GenreMatcher.displayName(it, russian) }
        val sourceSub = buildString {
            if (!topTag.isNullOrBlank()) {
                append(topTag)
                append(" · ")
            }
            append(if (variant.isLocal) stringResource(R.string.rec_source_library_name) else variant.sourceName)
            if (!variant.language.isNullOrBlank()) {
                append(" · ")
                append(variant.language!!.uppercase(Locale.ROOT))
            }
        }
        Text(
            text = sourceSub,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RecommendationShelfSection(
    shelf: RecommendationShelf,
    hideCovers: Boolean,
    russian: Boolean,
    activeMenuWorkIdentity: String?,
    onOpen: (RecommendationItem) -> Unit,
    onOpenMenu: (RecommendationItem) -> Unit,
) {
    val title = when (shelf.kind) {
        RecommendationShelfKind.SIMILAR_TO_WORK ->
            stringResource(R.string.rec_shelf_similar_to, shelf.titleArg.orEmpty())
        RecommendationShelfKind.GENRE_COMBO -> {
            val names = shelf.titleArg.orEmpty()
                .split('|')
                .filter { it.isNotBlank() }
                .joinToString(" · ") { GenreMatcher.displayName(it, russian) }
            names.ifEmpty { stringResource(R.string.rec_section_for_your_interests) }
        }
        RecommendationShelfKind.TRY_SOMETHING_NEW ->
            stringResource(R.string.rec_shelf_try_new)
        RecommendationShelfKind.ALREADY_IN_LIBRARY ->
            stringResource(R.string.rec_shelf_already_in_library)
        RecommendationShelfKind.FOR_YOUR_INTERESTS ->
            stringResource(R.string.rec_section_for_your_interests)
    }

    Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
        YomuSectionHeader(title = title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = Dimens.l),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            items(shelf.items, key = { "${shelf.id}:${it.workIdentity}" }) { item ->
                RecommendationGridTile(
                    item = item,
                    hideCovers = hideCovers,
                    menuExpanded = activeMenuWorkIdentity == item.workIdentity,
                    onOpen = { onOpen(item) },
                    onOpenMenu = { onOpenMenu(item) },
                )
            }
        }
    }
}

@Composable
private fun ForYouFeedEntryCard(
    queue: List<RecommendationItem>,
    hideCovers: Boolean,
    onOpenFeed: () -> Unit,
) {
    val previewItems = remember(queue) { queue.take(2) }
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Surface(
        onClick = onOpenFeed,
        interactionSource = interaction,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l)
            .glassCardPress(interaction),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
                            MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ),
                )
                .padding(horizontal = Dimens.m, vertical = Dimens.m),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                // Stacked mini covers preview (Continue Reading aesthetic)
                Box(
                    modifier = Modifier
                        .width(62.dp)
                        .height(68.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val back = previewItems.getOrNull(1)
                    if (back != null) {
                        CoverImage(
                            model = if (hideCovers) null else back.primaryVariant.coverUrl,
                            title = back.primaryVariant.title,
                            modifier = Modifier
                                .offset(x = 14.dp, y = 2.dp)
                                .rotate(7f)
                                .width(42.dp)
                                .height(60.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        )
                    }
                    val front = previewItems.firstOrNull()
                    if (front != null) {
                        CoverImage(
                            model = if (hideCovers) null else front.primaryVariant.coverUrl,
                            title = front.primaryVariant.title,
                            modifier = Modifier
                                .width(46.dp)
                                .height(66.dp)
                                .clip(RoundedCornerShape(9.dp)),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.xxs),
                    ) {
                        Icon(
                            Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.rec_feed_banner_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = stringResource(R.string.rec_feed_banner_subtitle, queue.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecommendationsStatePane(
    topInset: Dp,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    primaryText: String,
    onPrimary: () -> Unit,
    secondaryText: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topInset, bottom = navBarBottomPadding(Dimens.xl), start = Dimens.xl, end = Dimens.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            GlassButton(
                onClick = onPrimary,
                modifier = Modifier.fillMaxWidth(),
                accent = true,
            ) {
                Text(primaryText)
            }
            if (secondaryText != null && onSecondary != null) {
                YomuSecondaryButton(
                    onClick = onSecondary,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(secondaryText)
                }
            }
        }
    }
}

@Composable
private fun RecommendationsEmptyFeedCard(
    hasSources: Boolean,
    noSourcesSelected: Boolean,
    hasLikedOrExcluded: Boolean,
    offline: Boolean,
    onOpenSourcesTab: () -> Unit,
    onOpenGenres: () -> Unit,
    onExpandSearch: () -> Unit,
    onRefresh: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.xl, vertical = Dimens.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        Icon(
            Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp),
        )
        val (title, body) = when {
            !hasSources -> stringResource(R.string.rec_empty_no_sources_title) to stringResource(R.string.rec_empty_no_sources_body)
            noSourcesSelected -> stringResource(R.string.rec_empty_none_selected_title) to stringResource(R.string.rec_empty_none_selected_body)
            hasLikedOrExcluded -> stringResource(R.string.rec_empty_no_matches_title) to stringResource(R.string.rec_empty_no_matches_body)
            else -> stringResource(R.string.rec_empty_default_title) to stringResource(R.string.rec_empty_default_body)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        when {
            !hasSources -> GlassButton(onClick = onOpenSourcesTab, accent = true) {
                Text(stringResource(R.string.rec_open_sources_tab))
            }
            !offline && hasLikedOrExcluded -> {
                GlassButton(onClick = onExpandSearch, accent = true) {
                    Text(stringResource(R.string.rec_find_more_by_genre))
                }
                YomuTextButton(onClick = onOpenGenres) {
                    Text(stringResource(R.string.rec_genres_tags))
                }
            }
            !offline -> {
                GlassButton(onClick = onRefresh, accent = true) {
                    Text(stringResource(app.yomu.core.ui.R.string.retry))
                }
                YomuTextButton(onClick = onOpenGenres) {
                    Text(stringResource(R.string.rec_genres_tags))
                }
            }
            else -> YomuTextButton(onClick = onOpenGenres) {
                Text(stringResource(R.string.rec_genres_tags))
            }
        }
    }
}

@Composable
private fun ExpandSearchConfirmSheet(
    plan: ExpandSearchPlan,
    expanding: Boolean,
    russian: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    YomuSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.l, vertical = Dimens.m),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Text(
                text = stringResource(R.string.rec_find_more_by_genre),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val genreName = if (russian) plan.genreDisplayRu else plan.genreDisplayEn
            Text(
                text = stringResource(R.string.rec_expand_genre_summary, genreName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (plan.targets.isEmpty()) {
                Text(
                    text = stringResource(R.string.rec_expand_no_targets),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    plan.targets.forEach { t ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${t.sourceName} (${t.lang.uppercase(Locale.ROOT)})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = t.filterLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                GlassButton(
                    onClick = onConfirm,
                    modifier = Modifier.fillMaxWidth(),
                    accent = true,
                    loading = expanding,
                ) {
                    Text(stringResource(R.string.rec_expand_confirm, plan.targets.size))
                }
            }
        }
    }
}

@Composable
internal fun formatRecommendationReason(reason: RecommendationReason, russian: Boolean): String = when (reason.kind) {
    RecommendationReasonKind.MANUAL_GENRE ->
        stringResource(R.string.rec_reason_manual_genre, GenreMatcher.displayName(reason.detail ?: reason.labelKey, russian))
    RecommendationReasonKind.TIER_MATCH ->
        stringResource(R.string.rec_reason_tier, reason.detail.orEmpty())
    RecommendationReasonKind.RATING_MATCH ->
        stringResource(R.string.rec_reason_rating, reason.detail.orEmpty())
    RecommendationReasonKind.ANCHOR_SIMILAR ->
        stringResource(R.string.rec_reason_anchor, reason.detail.orEmpty())
    RecommendationReasonKind.SHARED_AUTHOR ->
        stringResource(R.string.rec_reason_shared_author, reason.detail.orEmpty())
    RecommendationReasonKind.HISTORY_MATCH ->
        stringResource(R.string.rec_reason_history)
    RecommendationReasonKind.SEMANTIC_DESCRIPTION ->
        stringResource(R.string.rec_reason_semantic)
    RecommendationReasonKind.GENRE_SECTION_WEAK ->
        stringResource(R.string.rec_reason_genre_section, GenreMatcher.displayName(reason.detail ?: reason.labelKey, russian))
    RecommendationReasonKind.DISCOVERY_BRIDGE ->
        stringResource(R.string.rec_reason_discovery)
    RecommendationReasonKind.LIBRARY_UNREAD ->
        stringResource(R.string.rec_reason_library_unread)
    RecommendationReasonKind.NEUTRAL_FRESH ->
        stringResource(R.string.rec_reason_neutral_fresh)
}

@Composable
private fun availabilityLabel(availability: EditionAvailability): String = when (availability) {
    EditionAvailability.ON_DEVICE -> stringResource(R.string.rec_avail_on_device)
    EditionAvailability.DIRECT_OR_CHAPTERS -> stringResource(R.string.rec_avail_ready)
    EditionAvailability.NEEDS_CHECK -> stringResource(R.string.rec_avail_needs_check)
    EditionAvailability.AUTH_REQUIRED -> stringResource(R.string.rec_avail_auth_required)
    EditionAvailability.DESCRIPTION_ONLY -> stringResource(R.string.rec_avail_description_only)
}
