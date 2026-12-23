package app.yomu.feature.catalog

import androidx.compose.foundation.border
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.SheetTitle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.GlassActionRow
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.YomuAlertDialog
import app.yomu.core.ui.components.YomuCompactCard
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.MetadataAvailability
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.model.MetadataProviderState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import app.yomu.core.ui.R as CoreR

@Composable
fun MetadataMatchScreen(viewModel: TitleViewModel, onBack: () -> Unit) {
    val entry by viewModel.entry.collectAsStateWithLifecycle()
    val state by viewModel.metadataSearch.collectAsStateWithLifecycle()
    val providers by viewModel.metadataProviders.collectAsStateWithLifecycle()
    val provider by viewModel.metadataProvider.collectAsStateWithLifecycle()
    val write by viewModel.metadataWrite.collectAsStateWithLifecycle()
    val linked by viewModel.externalMetadata.collectAsStateWithLifecycle()
    val title = entry?.title
    LaunchedEffect(viewModel, title) {
        if (title != null) viewModel.openMetadataSearch(title)
    }
    LaunchedEffect(viewModel) { viewModel.metadataApplied.collect { onBack() } }
    if (title != null) {
        MetadataMatchScreen(
            state = state,
            initialQuery = title,
            linked = linked,
            sourceCover = entry?.coverUrl,
            providers = providers,
            provider = provider,
            onQueryEdited = viewModel::editMetadataQuery,
            onProvider = viewModel::switchMetadataProvider,
            onSearch = { viewModel.searchMetadata(it) },
            onPick = viewModel::applyMetadataMatch,
            onUseSource = { viewModel.applyMetadataMatch(null) },
            onBack = { viewModel.closeMetadataSearch(); onBack() },
            write = write,
        )
    } else {
        MetadataScaffold(preview = false, onBack = onBack) { modifier, _ ->
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
        }
    }
}

/** Full-work-area metadata search. Rows preview a match; only the explicit action persists it. */
@Composable
fun MetadataMatchScreen(
    state: TitleViewModel.MetadataSearchState,
    initialQuery: String,
    providers: List<MetadataProviderState>,
    provider: MetadataProvider?,
    onProvider: (MetadataProvider, String) -> Unit,
    onSearch: (String) -> Unit,
    onPick: (ExternalMetadata) -> Unit,
    onUseSource: () -> Unit,
    onBack: () -> Unit,
    onQueryEdited: () -> Unit = {},
    linked: ExternalMetadata? = null,
    sourceCover: String? = null,
    write: TitleViewModel.MetadataWrite = TitleViewModel.MetadataWrite.Idle,
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var selectedProvider by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()
    val focus = LocalFocusManager.current
    val saving = write == TitleViewModel.MetadataWrite.Saving
    val ready = (state as? TitleViewModel.MetadataSearchState.Ready)?.takeIf { it.provider == provider }
    val preview = ready?.results?.firstOrNull { it.provider == selectedProvider && it.id == selectedId }
    val unavailable = providers.firstOrNull { it.provider == provider && !it.usable }?.availability
    val searching = state == TitleViewModel.MetadataSearchState.Loading || ready?.refreshing == true
    fun deselect() {
        selectedProvider = null
        selectedId = null
    }
    fun back() {
        if (saving) return
        if (preview != null) deselect() else onBack()
    }
    fun switchService(next: MetadataProvider) {
        if (saving) return
        deselect()
        focus.clearFocus()
        onProvider(next, query.trim())
    }
    fun submit(text: String) {
        if (text.isBlank() || saving || unavailable != null || searching) return
        deselect()
        focus.clearFocus()
        onSearch(text.trim())
    }

    // Let the system dismiss the IME first; toolbar Back has the same navigation semantics as system Back.
    BackHandler(onBack = ::back)
    MetadataScaffold(
        preview = preview != null,
        onBack = ::back,
        backEnabled = !saving,
    ) { modifier, padding ->
        if (preview != null) {
            MetadataPreview(preview, initialQuery, linked, sourceCover, write, { onPick(preview) }, ::deselect, modifier, padding)
        } else {
            LazyColumn(
                modifier = modifier,
                state = listState,
                contentPadding = padding,
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                item(key = "query") {
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                        MetadataQuery(
                            query = query,
                            onEdit = { text ->
                                if (!saving && text != query) {
                                    query = text
                                    deselect()
                                    onQueryEdited()
                                }
                            },
                            canSearch = query.isNotBlank() && unavailable == null && !saving && !searching,
                            onSearch = ::submit,
                        )
                        if (linked != null) {
                            MatchOrigin(initialQuery, linked, sourceCover) {
                                MetadataResetButton(onUseSource, saving = saving, title = initialQuery, provider = linked.provider)
                            }
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                        ) {
                            ProviderPicker(providers, provider, linked, enabled = !saving, onSelect = ::switchService)
                            if (ready != null && ready.results.isNotEmpty() && unavailable == null) {
                                Row(
                                    Modifier.heightIn(min = Dimens.touch),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(stringResource(R.string.browse_results), style = MaterialTheme.typography.titleMedium)
                                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                        Text(ready.results.size.toString(), Modifier.padding(horizontal = Dimens.s, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (ready.refreshing) ExpressiveLoadingIndicator(Modifier.size(18.dp))
                                }
                            }
                        }
                        WriteError(write)
                    }
                }
                if (unavailable != null) item(key = "unavailable") { MetadataUnavailable(unavailable) }
                else metadataResults(
                    state = state,
                    provider = provider,
                    linked = linked,
                    alternative = providers.firstOrNull { it.usable && it.provider != provider }?.provider,
                    onSwitch = ::switchService,
                    onRetry = { submit(query) },
                ) { match ->
                    if (!saving) {
                        focus.clearFocus()
                        selectedProvider = match.provider
                        selectedId = match.id
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetadataScaffold(
    preview: Boolean,
    onBack: () -> Unit,
    backEnabled: Boolean = true,
    content: @Composable (Modifier, PaddingValues) -> Unit,
) {
    val haze = rememberHazeState()
    Scaffold(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).imePadding(),
        topBar = {
            GlassTopBarBackground(haze) {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = { TopBarTitle(stringResource(if (preview) R.string.metadata_preview else R.string.metadata_match_title)) },
                    navigationIcon = {
                        GlassIconButton(onClick = onBack, enabled = backEnabled) {
                            Icon(ActionIcons.Back, stringResource(CoreR.string.back))
                        }
                    },
                )
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Box(Modifier.fillMaxSize().consumeWindowInsets(padding), contentAlignment = Alignment.TopCenter) {
            content(
                Modifier.widthIn(max = 680.dp).fillMaxSize().hazeSource(haze),
                PaddingValues(
                    start = Dimens.l, end = Dimens.l,
                    top = padding.calculateTopPadding() + Dimens.m,
                    bottom = padding.calculateBottomPadding() + Dimens.l,
                ),
            )
        }
    }
}

@Composable
private fun MetadataQuery(
    query: String,
    onEdit: (String) -> Unit,
    canSearch: Boolean,
    onSearch: (String) -> Unit,
) {
    SearchField(
        query = query,
        onQueryChange = onEdit,
        placeholder = stringResource(R.string.metadata_match_query),
        onSearch = onSearch,
        trailing = {
            if (canSearch) {
                GlassIconButton(onClick = { onSearch(query) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.metadata_match_search),
                        tint = MaterialTheme.colorScheme.primary)
                }
            }
        },
    )
}

@Composable
private fun ProviderPicker(
    providers: List<MetadataProviderState>,
    provider: MetadataProvider?,
    linked: ExternalMetadata?,
    enabled: Boolean,
    onSelect: (MetadataProvider) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    GlassButton(
        onClick = { focus.clearFocus(); open = true },
        enabled = enabled,
        accent = true,
        modifier = Modifier.heightIn(min = Dimens.touch),
    ) {
        Text(provider?.displayName ?: stringResource(R.string.metadata_provider), style = MaterialTheme.typography.labelLarge)
        Icon(Icons.Filled.ArrowDropDown, stringResource(R.string.metadata_provider_choose))
    }
    if (open) YomuSheet(onDismiss = { open = false }) {
        SheetTitle(stringResource(R.string.metadata_provider))
        LazyColumn(contentPadding = PaddingValues(bottom = Dimens.l)) {
            items(providers, key = { it.provider.name }) { entry ->
                val active = entry.provider == provider
                val colors = MaterialTheme.colorScheme
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Dimens.touch)
                        .semantics { selected = active }
                        .clickable {
                            open = false
                            if (!active) onSelect(entry.provider)
                        }.padding(horizontal = Dimens.l, vertical = Dimens.m),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.provider.displayName, style = MaterialTheme.typography.titleMedium,
                            color = if (active) colors.primary else colors.onSurface)
                        if (entry.provider == linked?.providerKind) {
                            Text(stringResource(R.string.metadata_current), style = MaterialTheme.typography.bodySmall, color = colors.primary)
                        }
                        if (!entry.usable) {
                            Text(stringResource(availabilityMessage(entry.availability)),
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                    if (!entry.usable) Icon(Icons.Outlined.Lock, null, tint = colors.onSurfaceVariant)
                    if (active) Icon(ActionIcons.Check, null, tint = colors.primary)
                }
            }
        }
    }
}

private fun availabilityMessage(availability: MetadataAvailability) = when (availability) {
    MetadataAvailability.NEEDS_CLIENT_ID -> R.string.metadata_needs_client_id
    MetadataAvailability.NEEDS_SIGN_IN -> R.string.metadata_needs_sign_in
    else -> R.string.metadata_provider_unavailable
}

@Composable
private fun MetadataUnavailable(availability: MetadataAvailability) {
    val message = availabilityMessage(availability)
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
        Text(stringResource(message), color = MaterialTheme.colorScheme.error)
        if (availability == MetadataAvailability.NEEDS_CLIENT_ID) {
            Text(stringResource(R.string.metadata_needs_client_id_where), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun LazyListScope.metadataResults(
    state: TitleViewModel.MetadataSearchState,
    provider: MetadataProvider?,
    linked: ExternalMetadata?,
    alternative: MetadataProvider?,
    onSwitch: (MetadataProvider) -> Unit,
    onRetry: () -> Unit,
    onPreview: (ExternalMetadata) -> Unit,
) {
    when (state) {
        TitleViewModel.MetadataSearchState.Idle -> item(key = "idle") {
            Text(stringResource(R.string.metadata_search_idle), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TitleViewModel.MetadataSearchState.Loading -> item(key = "loading") {
            SkeletonList(count = 3)
        }
        is TitleViewModel.MetadataSearchState.Failed -> if (state.provider == provider) item(key = "error") {
            val error = state.error
            if (error != null) ErrorState(error, onRetry = onRetry) else MetadataUnavailable(state.availability)
        }
        is TitleViewModel.MetadataSearchState.Ready -> if (state.provider == provider) {
            if (state.refreshError != null) item(key = "refresh-error") {
                YomuTextButton(onClick = onRetry) {
                    Text(stringResource(R.string.metadata_refresh_failed))
                }
            }
            if (state.results.isEmpty()) item(key = "empty") {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
                        Icon(Icons.Outlined.SearchOff, null, Modifier.padding(Dimens.l).size(32.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        stringResource(R.string.metadata_match_empty, state.provider.displayName),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        stringResource(R.string.metadata_search_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (alternative != null) {
                        GlassButton(accent = true, onClick = { onSwitch(alternative) }) {
                            Text(stringResource(R.string.metadata_try_service, alternative.displayName))
                        }
                    }
                }
            } else items(state.results, key = { "${it.provider}:${it.id}" }) { item ->
                MetadataResultRow(item, linked?.providerKind == state.provider && linked?.id == item.id, enabled = !state.refreshing) { onPreview(item) }
            }
        }
    }
}

@Composable
private fun MetadataPreview(
    item: ExternalMetadata,
    title: String,
    linked: ExternalMetadata?,
    sourceCover: String?,
    write: TitleViewModel.MetadataWrite,
    onApply: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier,
    padding: PaddingValues,
) {
    Column(modifier.padding(bottom = padding.calculateBottomPadding())) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = Dimens.l, end = Dimens.l, top = padding.calculateTopPadding(), bottom = Dimens.m),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            item {
                MatchOrigin(title, linked, sourceCover)
            }
            item {
                Text(stringResource(R.string.metadata_external_title, item.provider),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.l), verticalAlignment = Alignment.CenterVertically) {
                    CoverImage(item.coverUrl, item.title, Modifier.width(92.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                        Text(item.title, style = MaterialTheme.typography.titleLarge)
                        MetadataSecondaryText(item)
                    }
                }
            }
            item {
                val fields = buildList {
                    add(stringResource(R.string.metadata_find))
                    if (!item.coverUrl.isNullOrBlank()) add(stringResource(R.string.metadata_field_cover))
                    if (!item.description.isNullOrBlank()) add(stringResource(R.string.metadata_field_description))
                    if (item.tags.isNotEmpty()) add(stringResource(R.string.title_tags))
                }
                YomuCompactCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                        Text(stringResource(R.string.metadata_replaces), style = MaterialTheme.typography.titleMedium)
                        Text(fields.joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.metadata_field_external), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (item.tags.isNotEmpty()) {
                item { TitleTags(item.tags, modifier = Modifier) }
            }
            item.description?.takeIf { it.isNotBlank() }?.let { description ->
                item { ExpandableDescription(description, Modifier) }
            }
        }
        val saving = write == TitleViewModel.MetadataWrite.Saving
        Column(Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            WriteError(write)
            GlassActionRow(
                secondary = {
                    GlassButton(onClick = onCancel, enabled = !saving) { Text(stringResource(CoreR.string.cancel)) }
                },
                primary = {
                    GlassButton(accent = true, onClick = onApply, enabled = !saving) {
                        Text(stringResource(if (saving) R.string.metadata_saving else R.string.metadata_apply))
                    }
                },
            )
        }
    }
}

@Composable
private fun WriteError(write: TitleViewModel.MetadataWrite) {
    if (write is TitleViewModel.MetadataWrite.Failed) {
        Text(stringResource(R.string.metadata_save_failed), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun MatchOrigin(
    title: String,
    linked: ExternalMetadata?,
    sourceCover: String?,
    action: @Composable () -> Unit = {},
) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(vertical = Dimens.s),
            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(linked?.coverUrl ?: sourceCover, linked?.title ?: title, Modifier.width(40.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                Text(stringResource(R.string.metadata_origin, linked?.provider ?: stringResource(R.string.metadata_original)),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(linked?.title ?: title, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            action()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }
}

@Composable
private fun MetadataResultRow(item: ExternalMetadata, current: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = Dimens.s),
        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(item.coverUrl, item.title, Modifier.width(60.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            MetadataSecondaryText(item, maxLines = 1)
            if (current) Text(stringResource(R.string.metadata_current), style = MaterialTheme.typography.labelMedium, color = colors.primary)
        }
        if (current) Icon(ActionIcons.Check, null, tint = colors.primary)
        else Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.metadata_preview), tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun MetadataSecondaryText(item: ExternalMetadata, maxLines: Int = Int.MAX_VALUE) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    item.altTitle?.takeIf { it.isNotBlank() && it != item.title }?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
    val facts = listOfNotNull(
        item.year?.toString(),
        item.format?.lowercase()?.replace('_', ' ')?.replaceFirstChar { it.titlecase() },
        item.country,
    ).filter(String::isNotBlank).joinToString(" · ")
    if (facts.isNotEmpty()) Text(facts, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun MetadataResetButton(
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    saving: Boolean = false,
    title: String,
    provider: String,
    labeled: Boolean = false,
) {
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val requestReset = {
        focus.clearFocus()
        confirmReset = true
    }
    if (labeled) {
        GlassButton(onClick = requestReset, enabled = !saving, modifier = modifier) {
            Text(stringResource(R.string.metadata_unlink))
        }
    } else GlassIconButton(onClick = requestReset, enabled = !saving, modifier = modifier) {
        if (saving) {
            ExpressiveLoadingIndicator(Modifier.size(20.dp))
        } else {
            Icon(Icons.Outlined.Restore, stringResource(R.string.metadata_source_option))
        }
    }
    if (confirmReset) {
        YomuAlertDialog(
            title = stringResource(R.string.metadata_source_option),
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.metadata_reset_hint, provider),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(ActionIcons.Check, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.metadata_reset_keeps), style = MaterialTheme.typography.labelLarge)
                    }
                }
            },
            confirmButton = { close ->
                GlassButton(accent = true, onClick = { close(onReset) }) {
                    Text(stringResource(R.string.metadata_reset_confirm))
                }
            },
            dismissButton = { close ->
                GlassButton(onClick = close) { Text(stringResource(CoreR.string.cancel)) }
            },
            onDismiss = { confirmReset = false },
        )
    }
}
