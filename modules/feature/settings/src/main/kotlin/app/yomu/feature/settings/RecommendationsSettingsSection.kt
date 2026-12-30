package app.yomu.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.PreferenceHeader
import app.yomu.core.ui.components.RecommendationsGuideDialog
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.catalog.GenreMatcher
import app.yomu.domain.recommendations.DescriptionEmbedder
import app.yomu.domain.recommendations.ExcludedWorkRecord
import app.yomu.domain.recommendations.HiddenWorkRecord
import app.yomu.domain.recommendations.NoOpDescriptionEmbedder
import app.yomu.domain.recommendations.ProfileInputTier
import app.yomu.domain.recommendations.RecommendationProfileSummary
import app.yomu.domain.recommendations.RecommendationResetMode
import app.yomu.domain.recommendations.RecommendationTagOption
import app.yomu.domain.recommendations.RecommendationsRepository
import app.yomu.domain.recommendations.SemanticModelInfo
import app.yomu.domain.recommendations.SemanticModelStatus
import app.yomu.domain.recommendations.TagPreference
import app.yomu.domain.recommendations.TagPreferenceState
import app.yomu.domain.recommendations.TasteProfile
import app.yomu.domain.recommendations.TasteProfileBuilder
import app.yomu.domain.recommendations.TierInfluence
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

data class RecommendationsSettingsUiState(
    val enabled: Boolean = true,
    val useHistory: Boolean = true,
    val summary: RecommendationProfileSummary = RecommendationProfileSummary(),
    val tagPreferences: List<TagPreference> = emptyList(),
    val hiddenWorks: List<HiddenWorkRecord> = emptyList(),
    val excludedWorks: List<ExcludedWorkRecord> = emptyList(),
    val tierOverrides: Map<Long, TierInfluence> = emptyMap(),
    val tiers: List<ProfileInputTier> = emptyList(),
    val tasteProfile: TasteProfile? = null,
    val sourceTags: List<RecommendationTagOption> = emptyList(),
    val modelInfo: SemanticModelInfo = SemanticModelInfo(),
    val hasDownloadableModel: Boolean = false,
)

class RecommendationsSettingsViewModel(
    private val settings: AppSettings,
    private val repo: RecommendationsRepository,
    private val db: YomuDatabase,
    private val embedder: DescriptionEmbedder,
) : ViewModel() {

    private val _state = MutableStateFlow(RecommendationsSettingsUiState())
    val state: StateFlow<RecommendationsSettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                settings.recommendationsEnabled.flow,
                settings.recommendationsUseHistory.flow,
                repo.observeProfileSummary(),
                repo.observeTagPreferences(),
                repo.observeHiddenWorks(),
            ) { enabled, useHistory, summary, tags, hidden ->
                _state.update {
                    it.copy(
                        enabled = enabled,
                        useHistory = useHistory,
                        summary = summary,
                        tagPreferences = tags,
                        hiddenWorks = hidden,
                    )
                }
            }.collect {}
        }
        viewModelScope.launch {
            combine(
                repo.observeExcludedWorks(),
                repo.observeTierOverrides(),
                embedder.observeModelInfo(),
            ) { excluded, overrides, model ->
                _state.update {
                    it.copy(
                        excludedWorks = excluded,
                        tierOverrides = overrides,
                        modelInfo = model,
                        hasDownloadableModel = embedder !== NoOpDescriptionEmbedder,
                    )
                }
            }.collect {}
        }
    }

    fun loadSourceTags(russian: Boolean) {
        viewModelScope.launch {
            val tags = runCatching { repo.getAvailableSourceTags(russian) }.getOrDefault(emptyList())
            _state.update { it.copy(sourceTags = tags) }
        }
    }

    fun loadDetails() {
        viewModelScope.launch {
            val profile = runCatching { repo.loadTasteProfile() }.getOrNull()
            val tiers = runCatching {
                db.recommendations().getAllRatingTiers().map { ProfileInputTier(it.id, it.name, it.position) }
            }.getOrDefault(emptyList())
            _state.update { it.copy(tasteProfile = profile, tiers = tiers) }
        }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settings.recommendationsEnabled.set(enabled)
            repo.onRecommendationsEnabledChanged(enabled)
        }
    }

    fun setUseHistory(useHistory: Boolean) {
        viewModelScope.launch {
            settings.recommendationsUseHistory.set(useHistory)
            repo.onUseHistoryChanged(useHistory)
        }
    }

    fun saveTagPreferences(prefs: List<TagPreference>) {
        viewModelScope.launch { repo.saveTagPreferences(prefs) }
    }

    fun unhideWork(workIdentity: String) {
        viewModelScope.launch { repo.unhideWork(workIdentity, restoreAnchor = false) }
    }

    fun excludeWorkFromAnalysis(workIdentity: String, title: String) {
        viewModelScope.launch {
            repo.excludeWorkFromAnalysis(workIdentity, title)
            loadDetails()
        }
    }

    fun restoreWorkToAnalysis(workIdentity: String) {
        viewModelScope.launch {
            repo.restoreWorkToAnalysis(workIdentity)
            loadDetails()
        }
    }

    fun removeAnchor(workIdentity: String) {
        viewModelScope.launch {
            repo.setAnchor(workIdentity, anchored = false)
            loadDetails()
        }
    }

    fun setTierInfluence(tierId: Long, influence: TierInfluence) {
        viewModelScope.launch {
            repo.setTierInfluence(tierId, influence)
            loadDetails()
        }
    }

    fun reset(mode: RecommendationResetMode) {
        viewModelScope.launch {
            repo.reset(mode)
            loadDetails()
        }
    }

    fun restorePreResetData() {
        viewModelScope.launch {
            repo.restorePreResetData()
            loadDetails()
        }
    }

    fun downloadModel() {
        viewModelScope.launch { embedder.downloadModel() }
    }

    fun cancelModelDownload() {
        viewModelScope.launch { embedder.cancelDownload() }
    }

    fun deleteModel() {
        viewModelScope.launch { embedder.deleteModel() }
    }
}

@Composable
internal fun RecommendationsSection(
    vm: RecommendationsSettingsViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val russian = remember(configuration) {
        val lang = ConfigurationCompat.getLocales(configuration)[0]?.language
            ?: java.util.Locale.getDefault().language
        lang.equals("ru", ignoreCase = true)
    }

    var showGenresSheet by rememberSaveable { mutableStateOf(false) }
    var showInfluencesSheet by rememberSaveable { mutableStateOf(false) }
    var showHiddenSheet by rememberSaveable { mutableStateOf(false) }
    var showGuideDialog by rememberSaveable { mutableStateOf(false) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var pendingResetAllConfirm by rememberSaveable { mutableStateOf(false) }

    SettingsCard {
        // 1. Personal recommendations master toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Switch) { vm.setEnabled(!state.enabled) }
                .padding(horizontal = Dimens.l, vertical = Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.set_rec_enabled),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.set_rec_enabled_sum),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            YomuSwitch(checked = state.enabled, onCheckedChange = vm::setEnabled)
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        // 2. Genres and tags (+N · -M)
        SettingsNavRow(
            title = stringResource(R.string.set_rec_genres),
            summary = stringResource(
                R.string.set_rec_genres_summary,
                state.summary.likedCount,
                state.summary.excludedCount,
            ),
            onClick = {
                vm.loadSourceTags(russian)
                showGenresSheet = true
            },
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        // 3. What influences recommendations
        SettingsNavRow(
            title = stringResource(R.string.set_rec_influences),
            summary = stringResource(R.string.set_rec_influences_sum),
            onClick = {
                vm.loadDetails()
                showInfluencesSheet = true
            },
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        // 4. Use reading history toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Switch) { vm.setUseHistory(!state.useHistory) }
                .padding(horizontal = Dimens.l, vertical = Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.set_rec_use_history),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.set_rec_use_history_sum),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            YomuSwitch(checked = state.useHistory, onCheckedChange = vm::setUseHistory)
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        // 5. Hidden works
        SettingsNavRow(
            title = stringResource(R.string.set_rec_hidden_works),
            summary = stringResource(R.string.set_rec_hidden_works_count, state.hiddenWorks.size),
            onClick = { showHiddenSheet = true },
        )

        // 6. Semantic description matching model (shown only when an external downloadable pack is configured;
        // built-in lexical description matching runs automatically without any download).
        if (state.hasDownloadableModel) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            val modelStatusText = when (state.modelInfo.status) {
                SemanticModelStatus.NOT_DOWNLOADED -> stringResource(R.string.set_rec_model_not_downloaded)
                SemanticModelStatus.DOWNLOADING -> stringResource(
                    R.string.set_rec_model_downloading,
                    (state.modelInfo.downloadProgress * 100).toInt(),
                )
                SemanticModelStatus.READY -> stringResource(
                    R.string.set_rec_model_ready,
                    state.modelInfo.version ?: "",
                )
                SemanticModelStatus.ERROR -> state.modelInfo.errorMessage ?: stringResource(R.string.set_rec_model_error)
                SemanticModelStatus.INCOMPATIBLE -> stringResource(R.string.set_rec_model_incompatible)
            }
            SettingsNavRow(
                title = stringResource(R.string.set_rec_description_model),
                summary = modelStatusText,
                onClick = {
                    when (state.modelInfo.status) {
                        SemanticModelStatus.NOT_DOWNLOADED, SemanticModelStatus.ERROR -> vm.downloadModel()
                        SemanticModelStatus.DOWNLOADING -> vm.cancelModelDownload()
                        SemanticModelStatus.READY -> vm.deleteModel()
                        SemanticModelStatus.INCOMPATIBLE -> Unit
                    }
                },
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        // 7. Reset recommendations (3 distinct modes)
        SettingsNavRow(
            title = stringResource(R.string.set_rec_reset),
            summary = stringResource(R.string.set_rec_reset_sum),
            onClick = { showResetDialog = true },
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        // 8. In-app guide explaining how recommendations work
        SettingsNavRow(
            title = stringResource(app.yomu.core.ui.R.string.rec_guide_title),
            summary = stringResource(app.yomu.core.ui.R.string.rec_guide_subtitle),
            onClick = { showGuideDialog = true },
        )
    }

    if (showGuideDialog) {
        RecommendationsGuideDialog(onDismiss = { showGuideDialog = false })
    }

    // Restore pre-reset data button when a reset boundary is active
    if (state.summary.resetBoundaryMs > 0L) {
        SettingsCard {
            SettingsNavRow(
                title = stringResource(R.string.set_rec_restore_pre_reset),
                summary = stringResource(R.string.set_rec_restore_pre_reset_sum),
                onClick = vm::restorePreResetData,
            )
        }
    }

    // Genres & tags quick editor sheet
    if (showGenresSheet) {
        SettingsGenresSheet(
            initialPrefs = state.tagPreferences,
            sourceTags = state.sourceTags,
            russian = russian,
            onApply = { prefs ->
                vm.saveTagPreferences(prefs)
                showGenresSheet = false
            },
            onDismiss = { showGenresSheet = false },
        )
    }

    // "What influences recommendations" sheet
    if (showInfluencesSheet) {
        LaunchedEffect(Unit) { vm.loadDetails() }
        InfluencesSheet(
            state = state,
            russian = russian,
            onRemoveAnchor = vm::removeAnchor,
            onExcludeWork = vm::excludeWorkFromAnalysis,
            onRestoreWork = vm::restoreWorkToAnalysis,
            onSetTierInfluence = vm::setTierInfluence,
            onDismiss = { showInfluencesSheet = false },
        )
    }

    // Hidden works sheet
    if (showHiddenSheet) {
        YomuSheet(onDismiss = { showHiddenSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.l, vertical = Dimens.m),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Text(
                    text = stringResource(R.string.set_rec_hidden_works),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (state.hiddenWorks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.set_rec_hidden_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    state.hiddenWorks.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!item.sourceName.isNullOrBlank()) {
                                    Text(
                                        text = item.sourceName!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            YomuTextButton(onClick = { vm.unhideWork(item.workIdentity) }) {
                                Text(stringResource(R.string.set_rec_restore))
                            }
                        }
                    }
                }
            }
        }
    }

    // Reset dialog with 3 distinct actions
    if (showResetDialog) {
        YomuDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.set_rec_reset)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    ResetOptionCard(
                        title = stringResource(R.string.set_rec_reset_genres_title),
                        body = stringResource(R.string.set_rec_reset_genres_body),
                        onClick = {
                            vm.reset(RecommendationResetMode.CLEAR_GENRES)
                            showResetDialog = false
                        },
                    )
                    ResetOptionCard(
                        title = stringResource(R.string.set_rec_reset_retrain_title),
                        body = stringResource(R.string.set_rec_reset_retrain_body),
                        onClick = {
                            vm.reset(RecommendationResetMode.RETRAIN)
                            showResetDialog = false
                        },
                    )
                    ResetOptionCard(
                        title = stringResource(R.string.set_rec_reset_all_title),
                        body = stringResource(R.string.set_rec_reset_all_body),
                        destructive = true,
                        onClick = {
                            showResetDialog = false
                            pendingResetAllConfirm = true
                        },
                    )
                }
            },
            confirmButton = {
                YomuTextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    // Explicit confirmation for RESET_ALL listing all consequences
    if (pendingResetAllConfirm) {
        YomuDialog(
            onDismissRequest = { pendingResetAllConfirm = false },
            title = { Text(stringResource(R.string.set_rec_reset_all_confirm_title)) },
            text = { Text(stringResource(R.string.set_rec_reset_all_confirm_body)) },
            confirmButton = {
                GlassButton(
                    onClick = {
                        vm.reset(RecommendationResetMode.RESET_ALL)
                        pendingResetAllConfirm = false
                    },
                    destructive = true,
                ) {
                    Text(stringResource(R.string.set_rec_reset_all_title))
                }
            },
            dismissButton = {
                YomuTextButton(onClick = { pendingResetAllConfirm = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Dimens.l, vertical = Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ResetOptionCard(
    title: String,
    body: String,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.m),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsGenresSheet(
    initialPrefs: List<TagPreference>,
    sourceTags: List<RecommendationTagOption>,
    russian: Boolean,
    onApply: (List<TagPreference>) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initialPrefs) { mutableStateOf(initialPrefs.associate { it.tagKey to it.state }) }
    var query by rememberSaveable { mutableStateOf("") }
    val allOptions = remember(sourceTags, initialPrefs, russian) {
        val map = LinkedHashMap<String, RecommendationTagOption>()
        for (g in GenreMatcher.CANONICAL_GENRES) {
            map[g.key] = RecommendationTagOption(
                canonicalKey = g.key,
                displayLabel = if (russian) g.ru else g.en,
                sourceCount = 0,
                isCanonicalGenre = true,
            )
        }
        for (opt in sourceTags) {
            val prev = map[opt.canonicalKey]
            map[opt.canonicalKey] = if (prev != null) prev.copy(sourceCount = opt.sourceCount) else opt
        }
        for (pref in initialPrefs) {
            if (pref.tagKey !in map) {
                map[pref.tagKey] = RecommendationTagOption(
                    canonicalKey = pref.tagKey,
                    displayLabel = GenreMatcher.displayName(pref.tagKey, russian),
                    sourceCount = 0,
                    isCanonicalGenre = pref.isCanonicalGenre,
                )
            }
        }
        map.values.toList()
    }
    val visibleOptions = remember(allOptions, query) {
        val q = query.trim().lowercase(java.util.Locale.ROOT)
        if (q.isEmpty()) allOptions else allOptions.filter { opt ->
            opt.displayLabel.lowercase(java.util.Locale.ROOT).contains(q) ||
                opt.canonicalKey.contains(q) ||
                (opt.isCanonicalGenre && GenreMatcher.aliasesFor(opt.canonicalKey).any { it.contains(q) })
        }
    }
    YomuSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.l, vertical = Dimens.m),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Text(
                text = stringResource(R.string.set_rec_genres),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            SearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.set_rec_genres),
                modifier = Modifier.fillMaxWidth(),
            )
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Dimens.xxs),
            ) {
                visibleOptions.forEach { opt ->
                    val cur = draft[opt.canonicalKey] ?: TagPreferenceState.NEUTRAL
                    val liked = cur == TagPreferenceState.LIKED
                    val excluded = cur == TagPreferenceState.EXCLUDED
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                draft = draft + (opt.canonicalKey to if (liked) TagPreferenceState.NEUTRAL else TagPreferenceState.LIKED)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                        ) {
                            Text(
                                text = opt.displayLabel,
                                style = MaterialTheme.typography.bodyLarge,
                                color = when {
                                    liked -> MaterialTheme.colorScheme.primary
                                    excluded -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (opt.sourceCount > 0) {
                                Text(
                                    text = "· ${opt.sourceCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.height(34.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(42.dp)
                                        .height(34.dp)
                                        .background(
                                            if (liked) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        )
                                        .clickable {
                                            draft = draft + (opt.canonicalKey to if (liked) TagPreferenceState.NEUTRAL else TagPreferenceState.LIKED)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        if (liked) Icons.Filled.Check else Icons.Filled.Add,
                                        contentDescription = null,
                                        tint = if (liked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                VerticalDivider(
                                    modifier = Modifier.height(18.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                )
                                Box(
                                    modifier = Modifier
                                        .width(42.dp)
                                        .height(34.dp)
                                        .background(
                                            if (excluded) MaterialTheme.colorScheme.errorContainer
                                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        )
                                        .clickable {
                                            draft = draft + (opt.canonicalKey to if (excluded) TagPreferenceState.NEUTRAL else TagPreferenceState.EXCLUDED)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Filled.Remove,
                                        contentDescription = null,
                                        tint = if (excluded) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val likedCount = draft.values.count { it == TagPreferenceState.LIKED }
            val excludedCount = draft.values.count { it == TagPreferenceState.EXCLUDED }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            GlassButton(
                onClick = {
                    onApply(
                        draft.entries
                            .filter { it.value != TagPreferenceState.NEUTRAL }
                            .map { (k, st) ->
                                TagPreference(
                                    tagKey = k,
                                    state = st,
                                    isCanonicalGenre = GenreMatcher.findGenre(k) != null,
                                )
                            },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                accent = true,
            ) {
                Text(stringResource(R.string.set_rec_genres_apply, likedCount, excludedCount))
            }
        }
    }
}

@Composable
private fun InfluencesSheet(
    state: RecommendationsSettingsUiState,
    russian: Boolean,
    onRemoveAnchor: (String) -> Unit,
    onExcludeWork: (String, String) -> Unit,
    onRestoreWork: (String) -> Unit,
    onSetTierInfluence: (Long, TierInfluence) -> Unit,
    onDismiss: () -> Unit,
) {
    val profile = state.tasteProfile
    YomuSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.l, vertical = Dimens.m),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Text(
                text = stringResource(R.string.set_rec_influences),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            val hasAnySignals = state.tiers.isNotEmpty() ||
                !profile?.conflicts.isNullOrEmpty() ||
                !profile?.anchoredWorks.isNullOrEmpty() ||
                !profile?.positiveExamples.isNullOrEmpty() ||
                state.excludedWorks.isNotEmpty()
            if (!hasAnySignals) {
                Text(
                    text = stringResource(R.string.set_rec_influences_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Tier influence configuration
            if (state.tiers.isNotEmpty()) {
                val defaultWeights = remember(state.tiers) {
                    TasteProfileBuilder.computeTierWeights(state.tiers, emptyMap())
                }
                PreferenceHeader(stringResource(R.string.set_rec_tiers_header))
                state.tiers.forEach { tier ->
                    val defaultWeight = defaultWeights[tier.id] ?: 0.0
                    val defaultInfluence = when {
                        defaultWeight >= 0.9 -> TierInfluence.STRONGLY_LIKE
                        defaultWeight >= 0.5 -> TierInfluence.LIKE
                        defaultWeight >= 0.15 -> TierInfluence.SLIGHTLY_LIKE
                        defaultWeight <= -0.3 -> TierInfluence.DISLIKE
                        else -> TierInfluence.NEUTRAL
                    }
                    val current = state.tierOverrides[tier.id] ?: defaultInfluence
                    val nextInfluence = TierInfluence.entries[(current.ordinal + 1) % TierInfluence.entries.size]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onSetTierInfluence(tier.id, nextInfluence) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = tier.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = tierInfluenceLabel(current),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Conflicts between rating and tier
            if (profile != null && profile.conflicts.isNotEmpty()) {
                PreferenceHeader(stringResource(R.string.set_rec_conflicts_header))
                profile.conflicts.forEach { conflict ->
                    Text(
                        text = stringResource(
                            R.string.set_rec_conflict_row,
                            conflict.title,
                            conflict.ratingScore100,
                            conflict.tierName,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            // Anchors ("More like this")
            if (profile != null && profile.anchoredWorks.isNotEmpty()) {
                PreferenceHeader(stringResource(R.string.set_rec_anchors_header))
                profile.positiveExamples.filter { it.workIdentity in profile.anchoredWorks }.forEach { ex ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = ex.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        YomuTextButton(onClick = { onRemoveAnchor(ex.workIdentity) }) {
                            Text(stringResource(R.string.set_rec_remove))
                        }
                    }
                }
            }

            // Learned positive examples with "Don't count this book"
            if (profile != null && profile.positiveExamples.isNotEmpty()) {
                PreferenceHeader(stringResource(R.string.set_rec_learned_works_header))
                profile.positiveExamples.take(10).forEach { ex ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ex.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val genreStr = ex.genres.take(2).joinToString(" · ") { GenreMatcher.displayName(it, russian) }
                            if (genreStr.isNotEmpty()) {
                                Text(
                                    text = genreStr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        YomuTextButton(onClick = { onExcludeWork(ex.workIdentity, ex.title) }) {
                            Text(stringResource(R.string.set_rec_dont_count))
                        }
                    }
                }
            }

            // Excluded from analysis (restore)
            if (state.excludedWorks.isNotEmpty()) {
                PreferenceHeader(stringResource(R.string.set_rec_excluded_works_header))
                state.excludedWorks.forEach { ex ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = ex.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        YomuTextButton(onClick = { onRestoreWork(ex.workIdentity) }) {
                            Text(stringResource(R.string.set_rec_restore))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun tierInfluenceLabel(influence: TierInfluence): String = when (influence) {
    TierInfluence.STRONGLY_LIKE -> stringResource(R.string.set_rec_tier_strongly_like)
    TierInfluence.LIKE -> stringResource(R.string.set_rec_tier_like)
    TierInfluence.SLIGHTLY_LIKE -> stringResource(R.string.set_rec_tier_slightly_like)
    TierInfluence.NEUTRAL -> stringResource(R.string.set_rec_tier_neutral)
    TierInfluence.DISLIKE -> stringResource(R.string.set_rec_tier_dislike)
    TierInfluence.IGNORE -> stringResource(R.string.set_rec_tier_ignore)
}
