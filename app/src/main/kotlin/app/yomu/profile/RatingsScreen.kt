package app.yomu.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.R
import app.yomu.core.common.Files
import app.yomu.core.common.Share
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.AnimatedCounter
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.CoverTypeBadge
import app.yomu.core.ui.components.workTypeIcon
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ExpressiveSlider
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.LocalHideCovers
import app.yomu.core.ui.components.ExpandChevronIcon
import app.yomu.core.ui.components.MotionContent
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.yomuAnimateContentSize
import app.yomu.core.ui.components.RatingStars
import app.yomu.core.ui.components.SheetSectionHeader
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.TabCrossfade
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.rememberTabSwipeState
import app.yomu.core.ui.components.tabSwipeContainer
import app.yomu.core.ui.components.tabSwipeOffset
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuStar
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.model.RatedWork
import app.yomu.domain.model.RatingScale
import app.yomu.domain.model.RatingTier
import app.yomu.domain.model.TIER_COLOR_PALETTE
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@Composable
internal fun RatingsActions(
    viewModel: RatingsViewModel,
    snackbar: SnackbarHostState,
    onAddTier: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val hideCovers = LocalHideCovers.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    val brand = stringResource(R.string.app_name)
    val shareTitle = stringResource(R.string.ratings_share_title)
    val rankedCount = remember(state.tiers) { state.tiers.sumOf { it.items.size } }
    val shareSubtitle = stringResource(R.string.ratings_share_subtitle, rankedCount, state.tiers.size)

    fun shareTierList() {
        if (sharing) return
        sharing = true
        val palette = TierListCard.Palette(
            start = colors.surfaceContainerHighest.toArgb(),
            end = colors.background.toArgb(),
            card = colors.surfaceContainer.toArgb(),
            content = colors.onSurface.toArgb(),
            muted = colors.onSurfaceVariant.toArgb(),
        )
        scope.launch {
            try {
                val dir = Share.shareDir(context)
                val file = viewModel.exportTierListImage(
                    dir = dir,
                    brand = brand,
                    title = shareTitle,
                    subtitle = shareSubtitle,
                    footer = brand,
                    hideCovers = hideCovers,
                    palette = palette,
                )
                Share.shareFile(context, file, "image/png")
            } catch (e: Exception) {
                snackbar.showSnackbar(e.localizedMessage ?: "Export failed")
            } finally {
                sharing = false
            }
        }
    }

    GlassIconButton(onClick = ::shareTierList, enabled = !sharing && state.tiers.isNotEmpty()) {
        Icon(Icons.Outlined.Share, stringResource(R.string.ratings_share_tierlist))
    }
    Box {
        GlassIconButton(onClick = { menuOpen = true }) {
            MoreActionIcon(expanded = menuOpen, contentDescription = stringResource(CoreR.string.more))
        }
        YomuDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            YomuMenuItem(
                text = stringResource(R.string.ratings_add_tier),
                icon = Icons.Filled.Add,
                onClick = { menuOpen = false; onAddTier() },
            )
            YomuMenuItem(
                text = stringResource(R.string.ratings_share_tierlist),
                icon = Icons.Outlined.Share,
                enabled = !sharing && state.tiers.isNotEmpty(),
                onClick = { menuOpen = false; shareTierList() },
            )
            YomuMenuItem(
                text = stringResource(R.string.ratings_tier_reset),
                icon = Icons.Outlined.RestartAlt,
                onClick = { menuOpen = false; viewModel.resetDefaultTiers() },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun RatingsPane(
    viewModel: RatingsViewModel,
    onBookDetails: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    topInset: Dp,
    addTierTrigger: Int,
    tierNavRequest: app.yomu.navigation.TierListNavRequest = app.yomu.navigation.TierListNavRequest(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptic = rememberHaptic()

    var selectedScaleName by rememberSaveable { mutableStateOf<String?>(null) }
    val activeScale = remember(selectedScaleName, state.primaryScale) {
        selectedScaleName?.let { name -> RatingScale.entries.firstOrNull { it.name == name } } ?: state.primaryScale
    }
    var showOnlyRated by rememberSaveable { mutableStateOf(false) }
    var unrankedExpanded by rememberSaveable { mutableStateOf(true) }

    var editingWork by remember { mutableStateOf<RatedWork?>(null) }
    var editingTier by remember { mutableStateOf<RatingTier?>(null) }
    var addingTier by remember { mutableStateOf(false) }
    var pickWorkForTier by remember { mutableStateOf<RatingTier?>(null) }

    var lastTrigger by remember { mutableIntStateOf(addTierTrigger) }
    if (addTierTrigger != lastTrigger) {
        lastTrigger = addTierTrigger
        addingTier = true
    }

    var handledTierNavNonce by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(tierNavRequest.nonce, state.loaded) {
        if (tierNavRequest.nonce > handledTierNavNonce) {
            selectedScaleName = RatingScale.TIER.name
            if (state.loaded) {
                handledTierNavNonce = tierNavRequest.nonce
                val key = tierNavRequest.focusWorkKey
                if (key != null) {
                    val work = viewModel.resolveWork(key)
                    if (work != null && work.tierId == null) {
                        editingWork = work
                    }
                }
            }
        }
    }

    val tierMap = remember(state.tiers) { state.tiers.associate { it.tier.id to it.tier } }
    val orderedScales = remember {
        listOf(RatingScale.TIER, RatingScale.SCORE_10, RatingScale.SCORE_100, RatingScale.STARS_5)
    }
    val tabs = listOf(
        YomuSegmentedTab(RatingScale.TIER.name, stringResource(R.string.ratings_scale_tier)),
        YomuSegmentedTab(RatingScale.SCORE_10.name, stringResource(R.string.ratings_scale_10)),
        YomuSegmentedTab(RatingScale.SCORE_100.name, stringResource(R.string.ratings_scale_100)),
        YomuSegmentedTab(RatingScale.STARS_5.name, stringResource(R.string.ratings_scale_stars)),
    )

    val ratingsTabSwipe = rememberTabSwipeState(
        tabIndex = orderedScales.indexOf(activeScale).coerceAtLeast(0),
        tabCount = orderedScales.size,
        enabled = true,
        onSelectTab = { idx ->
            selectedScaleName = orderedScales[idx.coerceIn(0, orderedScales.lastIndex)].name
        },
    )

    Box(
        Modifier
            .fillMaxSize()
            .tabSwipeContainer(ratingsTabSwipe),
    ) {
        val paneScale = activeScale
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .tabSwipeOffset(ratingsTabSwipe),
            contentPadding = PaddingValues(
                start = Dimens.l,
                end = Dimens.l,
                top = topInset + Dimens.s,
                bottom = navBarBottomPadding(Dimens.xl),
            ),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            item(key = "scale-switcher", contentType = "switcher") {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    YomuSegmentedTabs(
                        tabs = tabs,
                        selectedKey = activeScale.name,
                        onSelect = { key ->
                            haptic.tick()
                            val idx = RatingScale.entries.indexOfFirst { it.name == key }
                            if (idx >= 0) ratingsTabSwipe.switchTo(idx) else selectedScaleName = key
                        },
                        glass = true,
                        contentPadding = PaddingValues(0.dp),
                    )
                    PrimaryScaleBar(
                        activeScale = activeScale,
                        primaryScale = state.primaryScale,
                        onMakePrimary = {
                            haptic.perform()
                            viewModel.setPrimaryScale(activeScale)
                        },
                    )
                }
            }

            if (paneScale == RatingScale.TIER) {
                item(key = "tier-stats", contentType = "stats") {
                    val rankedTotal = state.tiers.sumOf { it.items.size }
                    RatingsSummaryRow(
                        leftLabel = stringResource(R.string.ratings_stat_ranked),
                        leftValue = rankedTotal,
                        rightLabel = stringResource(R.string.ratings_stat_rated),
                        rightText = "${state.ratedWorks.size} / ${state.allWorks.size}",
                    )
                }

                items(state.tiers, key = { "tier-${it.tier.id}" }, contentType = { "tier-row" }) { group ->
                    TierRowCard(
                        group = group,
                        modifier = motionItem(),
                        onEditTier = { editingTier = group.tier },
                        onAddWork = { pickWorkForTier = group.tier },
                        onTapWork = { editingWork = it },
                    )
                }

                item(key = "add-tier-btn", contentType = "action") {
                    GlassButton(
                        onClick = { addingTier = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(Dimens.s))
                        Text(stringResource(R.string.ratings_add_tier))
                    }
                }

                if (state.unrankedForTier.isNotEmpty()) {
                    item(key = "unranked-header", contentType = "section") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(role = Role.Button) { unrankedExpanded = !unrankedExpanded }
                                .padding(vertical = Dimens.s, horizontal = Dimens.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${stringResource(R.string.ratings_unranked)} (${state.unrankedForTier.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            ExpandChevronIcon(
                                expanded = unrankedExpanded,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (unrankedExpanded) {
                        items(state.unrankedForTier, key = { "unranked-${it.workKey}" }, contentType = { "work-row" }) { work ->
                            RatedWorkRow(
                                work = work,
                                activeScale = paneScale,
                                tier = null,
                                modifier = motionItem(),
                                onClick = { editingWork = work },
                            )
                        }
                    }
                } else if (state.loaded && state.allWorks.isEmpty()) {
                    item(key = "empty-tier") {
                        EmptyState(
                            title = stringResource(R.string.ratings_no_works),
                            icon = Icons.Outlined.ViewList,
                        )
                    }
                }
            } else {
                item(key = "score-stats", contentType = "stats") {
                    RatingsSummaryRow(
                        leftLabel = stringResource(R.string.ratings_stat_rated),
                        leftValue = state.ratedWorks.size,
                        rightLabel = stringResource(R.string.ratings_stat_average),
                        rightText = RatingScale.formatAverage(paneScale, state.averageScore100),
                    )
                }
                item(key = "score-filters", contentType = "filters") {
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                        YomuFilterChip(
                            selected = !showOnlyRated,
                            onClick = { showOnlyRated = false },
                            label = { Text("${stringResource(R.string.ratings_filter_all)} (${state.allWorks.size})") },
                        )
                        YomuFilterChip(
                            selected = showOnlyRated,
                            onClick = { showOnlyRated = true },
                            label = { Text("${stringResource(R.string.ratings_filter_rated)} (${state.ratedWorks.size})") },
                        )
                    }
                }
                val list = if (showOnlyRated) state.ratedWorks else state.allWorks
                if (list.isEmpty() && state.loaded) {
                    item(key = "empty-scores") {
                        EmptyState(
                            title = stringResource(if (showOnlyRated) R.string.ratings_no_rated else R.string.ratings_no_works),
                            icon = Icons.Outlined.StarOutline,
                        )
                    }
                } else {
                    items(list, key = { "work-${it.workKey}" }, contentType = { "work-row" }) { work ->
                        RatedWorkRow(
                            work = work,
                            activeScale = paneScale,
                            tier = work.tierId?.let { tierMap[it] },
                            modifier = motionItem(),
                            onClick = { editingWork = work },
                        )
                    }
                }
            }
        }
    }

    // Add new tier sheet
    if (addingTier) {
        TierEditorSheet(
            title = stringResource(R.string.ratings_add_tier),
            initialName = "",
            initialColor = viewModel.nextSuggestedColor(state.tiers.size),
            canMoveUp = false,
            canMoveDown = false,
            canDelete = false,
            onSave = { name, color ->
                viewModel.addTier(name, color)
                addingTier = false
            },
            onMoveUp = {},
            onMoveDown = {},
            onDelete = {},
            onDismiss = { addingTier = false },
        )
    }

    // Edit existing tier sheet
    editingTier?.let { tier ->
        val idx = state.tiers.indexOfFirst { it.tier.id == tier.id }
        TierEditorSheet(
            title = stringResource(R.string.ratings_edit_tier),
            initialName = tier.name,
            initialColor = tier.colorArgb,
            canMoveUp = idx > 0,
            canMoveDown = idx in 0 until state.tiers.lastIndex,
            canDelete = state.tiers.size > 1,
            onSave = { name, color ->
                viewModel.updateTier(tier.id, name, color)
                editingTier = null
            },
            onMoveUp = {
                viewModel.moveTier(tier.id, -1)
                editingTier = null
            },
            onMoveDown = {
                viewModel.moveTier(tier.id, +1)
                editingTier = null
            },
            onDelete = {
                viewModel.deleteTier(tier.id)
                editingTier = null
            },
            onDismiss = { editingTier = null },
        )
    }

    // Pick a work to add to a specific tier
    pickWorkForTier?.let { tier ->
        val candidates = remember(state.allWorks, tier.id) {
            state.allWorks.filter { it.tierId != tier.id }
        }
        YomuSheet(onDismiss = { pickWorkForTier = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.l)
                    .padding(bottom = Dimens.xl),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                SheetTitle(stringResource(R.string.ratings_pick_work_for_tier, tier.name))
                if (candidates.isEmpty()) {
                    Text(
                        stringResource(R.string.ratings_no_works),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        items(candidates, key = { it.workKey }) { work ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable {
                                        haptic.perform()
                                        viewModel.assignTier(work, tier.id)
                                        pickWorkForTier = null
                                    }
                                    .padding(vertical = Dimens.xs, horizontal = Dimens.s),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                            ) {
                                CoverImage(work.cover?.let(::coverModel), work.title, Modifier.width(38.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(work.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    work.subtitle?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                work.tierId?.let { tid -> tierMap[tid] }?.let { existingTier ->
                                    TierBadgePill(existingTier)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Score & Tier editor sheet for a work
    editingWork?.let { currentWork ->
        val liveWork = state.allWorks.firstOrNull { it.workKey == currentWork.workKey } ?: currentWork
        WorkRatingSheet(
            work = liveWork,
            activeScale = activeScale,
            tiers = state.tiers.map { it.tier },
            onSetScore = { score100 -> viewModel.setScore(liveWork, score100) },
            onAssignTier = { tid -> viewModel.assignTier(liveWork, tid) },
            onOpenDetails = {
                editingWork = null
                val bId = liveWork.bookId
                val cId = liveWork.catalogItemId
                if (bId != null) onBookDetails(bId)
                else if (cId != null) onOpenTitle(cId)
            },
            onDismiss = { editingWork = null },
        )
    }
}

@Composable
private fun PrimaryScaleBar(
    activeScale: RatingScale,
    primaryScale: RatingScale,
    onMakePrimary: () -> Unit,
) {
    val isPrimary = activeScale == primaryScale
    YomuCard(Modifier.fillMaxWidth().yomuAnimateContentSize(YomuMotion.SELECTION_MOVE_MS)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.m, vertical = Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            MotionContent(isPrimary, label = "primary-rating") { primary ->
                Icon(
                    if (primary) Icons.Filled.Check else Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (isPrimary) {
                        stringResource(R.string.ratings_primary_badge)
                    } else {
                        "${stringResource(R.string.ratings_primary_badge)}: ${scaleLabel(primaryScale)}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.ratings_primary_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!isPrimary) {
                YomuSecondaryButton(onClick = onMakePrimary) {
                    Text(stringResource(R.string.ratings_set_primary), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun RatingsSummaryRow(
    leftLabel: String,
    leftValue: Int,
    rightLabel: String,
    rightText: String,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
        YomuCard(Modifier.weight(1f)) {
            Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(leftLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AnimatedCounter(
                    count = leftValue,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
        YomuCard(Modifier.weight(1f)) {
            Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(rightLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MotionContent(rightText, label = "rating-summary") { value ->
                    Text(
                        value,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TierRowCard(
    group: TierGroupUi,
    modifier: Modifier = Modifier,
    onEditTier: () -> Unit,
    onAddWork: () -> Unit,
    onTapWork: (RatedWork) -> Unit,
) {
    val tierColor = Color(group.tier.colorArgb)
    val badgeInk = if (tierColor.luminance() > 0.56f) Color(0xFF14141A) else Color.White
    YomuCard(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = 58.dp, max = 92.dp)
                    .heightIn(min = 96.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(tierColor)
                    .clickable(role = Role.Button, onClick = onEditTier)
                    .padding(horizontal = Dimens.s, vertical = Dimens.xs),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = group.tier.name,
                    style = if (group.tier.name.length <= 2) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeInk,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (group.items.isEmpty()) {
                    Text(
                        stringResource(R.string.ratings_tier_empty_row),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Dimens.xs),
                    )
                } else {
                    group.items.forEach { work ->
                        Column(
                            modifier = Modifier
                                .width(58.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) { onTapWork(work) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.width(56.dp)) {
                                CoverImage(work.cover?.let(::coverModel), work.title, Modifier.fillMaxWidth())
                                CoverTypeBadge(
                                    icon = workTypeIcon(isManga = !work.isBook),
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp),
                                    compact = true,
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                work.title,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            GlassIconButton(onClick = onAddWork) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.ratings_pick_work_for_tier, group.tier.name))
            }
        }
    }
}

@Composable
private fun RatedWorkRow(
    work: RatedWork,
    activeScale: RatingScale,
    tier: RatingTier?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    YomuCard(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(Dimens.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Box(Modifier.width(44.dp)) {
                CoverImage(work.cover?.let(::coverModel), work.title, Modifier.fillMaxWidth())
                CoverTypeBadge(
                    icon = workTypeIcon(isManga = !work.isBook),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp),
                    compact = true,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    work.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                work.subtitle?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                tier?.let { TierBadgePill(it) }
                val formatted = RatingScale.formatScore(
                    scale = if (activeScale == RatingScale.TIER) RatingScale.SCORE_10 else activeScale,
                    score100 = work.score100,
                    tierName = tier?.name,
                )
                MotionContent(formatted, label = "work-rating") { score ->
                    Text(
                        text = score ?: stringResource(R.string.ratings_not_rated),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (score != null) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (score != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TierBadgePill(tier: RatingTier) {
    val bg = Color(tier.colorArgb)
    val ink = if (bg.luminance() > 0.56f) Color(0xFF14141A) else Color.White
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            tier.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = ink,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WorkRatingSheet(
    work: RatedWork,
    activeScale: RatingScale,
    tiers: List<RatingTier>,
    onSetScore: (Int) -> Unit,
    onAssignTier: (Long?) -> Unit,
    onOpenDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptic = rememberHaptic()
    var slider100 by remember(work.workKey, work.score100) { mutableIntStateOf(work.score100) }
    val displayScale = if (activeScale == RatingScale.TIER) RatingScale.SCORE_10 else activeScale

    YomuSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.l)
                .padding(bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                Box(Modifier.width(48.dp)) {
                    CoverImage(work.cover?.let(::coverModel), work.title, Modifier.fillMaxWidth())
                    CoverTypeBadge(
                        icon = workTypeIcon(isManga = !work.isBook),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp),
                        compact = true,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(work.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    work.subtitle?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                GlassIconButton(onClick = onOpenDetails) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.ratings_open_details))
                }
            }

            // Tier assignment row
            if (tiers.isNotEmpty()) {
                SheetSectionHeader(stringResource(R.string.ratings_tier_section))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    tiers.forEach { tier ->
                        val selected = work.tierId == tier.id
                        YomuFilterChip(
                            selected = selected,
                            onClick = {
                                haptic.perform()
                                onAssignTier(if (selected) null else tier.id)
                            },
                            label = { Text(tier.name, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(tier.colorArgb)))
                            },
                        )
                    }
                }
            }

            // Score picker matching active scale
            SheetSectionHeader(stringResource(R.string.ratings_score_section))
            when (displayScale) {
                RatingScale.STARS_5 -> {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        RatingStars(
                            current = RatingScale.toStars5(work.score100),
                            onRate = { stars -> onSetScore(RatingScale.fromStars5(stars)) },
                        )
                    }
                }
                RatingScale.SCORE_10 -> {
                    val current10 = RatingScale.toScore10(work.score100)
                    app.yomu.core.ui.components.Score10Grid(
                        selected = current10,
                        onSelect = { next10 -> onSetScore(RatingScale.fromScore10(next10)) },
                    )
                }
                RatingScale.SCORE_100, RatingScale.TIER -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (slider100 > 0) {
                                AnimatedCounter(
                                    count = slider100,
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                            } else {
                                Text(
                                    text = "—",
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "/ 100",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                        }
                        ExpressiveSlider(
                            value = slider100.toFloat(),
                            onValueChange = { v ->
                                val next = v.roundToInt().coerceIn(0, 100)
                                if (next != slider100) slider100 = next
                            },
                            valueRange = 0f..100f,
                            valueLabel = { "${it.roundToInt()}/100" },
                            onValueChangeFinished = {
                                haptic.perform()
                                onSetScore(slider100)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        ) {
                            listOf(-5, -1, +1, +5).forEach { delta ->
                                YomuSecondaryButton(
                                    onClick = {
                                        val next = (slider100 + delta).coerceIn(0, 100)
                                        slider100 = next
                                        haptic.tick()
                                        onSetScore(next)
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(if (delta > 0) "+$delta" else "$delta")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TierEditorSheet(
    title: String,
    initialName: String,
    initialColor: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canDelete: Boolean,
    onSave: (String, Int) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var colorArgb by remember(initialColor) { mutableIntStateOf(initialColor) }

    YomuSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.l)
                .padding(bottom = Dimens.xl),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            SheetTitle(title)
            GlassTextField(
                value = name,
                onValueChange = { name = it.take(24) },
                label = { Text(stringResource(R.string.ratings_tier_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            SheetSectionHeader(stringResource(R.string.ratings_tier_color))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                TIER_COLOR_PALETTE.forEach { argb ->
                    val selected = colorArgb == argb
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .then(
                                if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier,
                            )
                            .clickable(role = Role.RadioButton) { colorArgb = argb },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            val checkTint = if (Color(argb).luminance() > 0.56f) Color(0xFF14141A) else Color.White
                            Icon(Icons.Filled.Check, null, tint = checkTint, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            if (canMoveUp || canMoveDown) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    if (canMoveUp) {
                        YomuSecondaryButton(onClick = onMoveUp, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.ArrowUpward, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(Dimens.xs))
                            Text(stringResource(R.string.ratings_tier_move_up))
                        }
                    }
                    if (canMoveDown) {
                        YomuSecondaryButton(onClick = onMoveDown, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.ArrowDownward, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(Dimens.xs))
                            Text(stringResource(R.string.ratings_tier_move_down))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                if (canDelete) {
                    GlassButton(onClick = onDelete, destructive = true, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(Dimens.xs))
                        Text(stringResource(R.string.ratings_tier_delete))
                    }
                }
                GlassButton(
                    onClick = { onSave(name, colorArgb) },
                    accent = true,
                    enabled = name.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(CoreR.string.save))
                }
            }
        }
    }
}

@Composable
internal fun scaleLabel(scale: RatingScale): String = when (scale) {
    RatingScale.TIER -> stringResource(R.string.ratings_scale_tier)
    RatingScale.STARS_5 -> stringResource(R.string.ratings_scale_stars)
    RatingScale.SCORE_10 -> stringResource(R.string.ratings_scale_10)
    RatingScale.SCORE_100 -> stringResource(R.string.ratings_scale_100)
}

private fun coverModel(path: String): Any =
    if (path.startsWith("http://") || path.startsWith("https://")) path else File(path)
