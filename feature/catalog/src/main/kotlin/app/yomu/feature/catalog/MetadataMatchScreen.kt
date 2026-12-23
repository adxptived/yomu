package app.yomu.feature.catalog

import androidx.compose.foundation.border
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.FilledIconButton
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalDensity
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
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.YomuCompactCard
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.YomuSectionHeader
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
    val title = entry?.title
    LaunchedEffect(viewModel, title) {
        if (title != null) viewModel.openMetadataSearch(title)
    }
    LaunchedEffect(viewModel) { viewModel.metadataApplied.collect { onBack() } }
    if (title != null) {
        MetadataMatchScreen(
            state = state,
            initialQuery = title,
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
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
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
        actions = {
            if (preview == null) MetadataResetButton(onUseSource, saving = saving)
        },
    ) { modifier, padding ->
        if (preview != null) {
            MetadataPreview(preview, write, { onPick(preview) }, ::deselect, modifier, padding)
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
                        ProviderPicker(providers, provider, enabled = !saving && providers.isNotEmpty()) { next ->
                            deselect()
                            focus.clearFocus()
                            onProvider(next, query.trim())
                        }
                        WriteError(write)
                    }
                }
                if (unavailable != null) item(key = "unavailable") { MetadataUnavailable(unavailable) }
                else metadataResults(state, provider, onRetry = { submit(query) }) { match ->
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
    actions: @Composable () -> Unit = {},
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
                    actions = { actions() },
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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
        SearchField(
            modifier = Modifier.weight(1f),
            query = query,
            onQueryChange = onEdit,
            placeholder = stringResource(R.string.metadata_match_query),
            onSearch = onSearch,
        )
        FilledIconButton(onClick = { onSearch(query) }, enabled = canSearch) {
            Icon(ActionIcons.Search, stringResource(R.string.metadata_match_search))
        }
    }
}

@Composable
private fun ProviderPicker(
    providers: List<MetadataProviderState>,
    provider: MetadataProvider?,
    enabled: Boolean,
    onSelect: (MetadataProvider) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cellWidth = 136.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = when {
            maxWidth >= cellWidth * 4 -> 4
            maxWidth >= cellWidth * 2 -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            providers.chunked(columns).forEach { entries ->
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    entries.forEach { entry ->
                        val active = entry.provider == provider
                        Surface(
                            modifier = Modifier.weight(1f).heightIn(min = Dimens.touch).semantics { selected = active },
                            onClick = { if (!active) onSelect(entry.provider) },
                            enabled = enabled,
                            shape = MaterialTheme.shapes.medium,
                            color = if (active) colors.primaryContainer else colors.surfaceContainerLow,
                            contentColor = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        ) {
                            Row(
                                Modifier.padding(Dimens.s),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.xs, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (active) Icon(ActionIcons.Check, null, Modifier.size(18.dp))
                                if (!entry.usable) Icon(Icons.Outlined.Lock, stringResource(R.string.metadata_provider_unavailable), Modifier.size(16.dp))
                                Text(entry.provider.displayName, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    repeat(columns - entries.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun MetadataUnavailable(availability: MetadataAvailability) {
    val message = when (availability) {
        MetadataAvailability.NEEDS_CLIENT_ID -> R.string.metadata_needs_client_id
        MetadataAvailability.NEEDS_SIGN_IN -> R.string.metadata_needs_sign_in
        else -> R.string.metadata_provider_unavailable
    }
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
    onRetry: () -> Unit,
    onPreview: (ExternalMetadata) -> Unit,
) {
    if (state is TitleViewModel.MetadataSearchState.Ready && state.provider == provider && state.results.isNotEmpty()) {
        item(key = "results") {
            YomuSectionHeader(
                title = stringResource(R.string.browse_results),
                count = state.results.size,
                contentPadding = PaddingValues(0.dp),
                trailing = {
                    if (state.refreshing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                },
            )
        }
    }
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
                TextButton(onClick = onRetry) {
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
                }
            } else items(state.results, key = { "${it.provider}:${it.id}" }) { item ->
                MetadataResultRow(item, enabled = !state.refreshing) { onPreview(item) }
            }
        }
    }
}

@Composable
private fun MetadataPreview(
    item: ExternalMetadata,
    write: TitleViewModel.MetadataWrite,
    onApply: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier,
    padding: PaddingValues,
) {
    LazyColumn(modifier, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
        item {
            YomuCompactCard(
                Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.large),
                shape = MaterialTheme.shapes.large,
            ) {
                Row(
                    Modifier.padding(Dimens.l),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.l),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(item.coverUrl, item.title, Modifier.width(84.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                        Text(item.title, style = MaterialTheme.typography.titleLarge)
                        MetadataSecondaryText(item)
                    }
                }
            }
        }
        if (item.tags.isNotEmpty()) {
            item { Text(item.tags.distinct().joinToString(" · "), style = MaterialTheme.typography.labelLarge) }
        }
        item.description?.takeIf { it.isNotBlank() }?.let { description ->
            item { ExpandableDescription(description, Modifier) }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Text(stringResource(R.string.metadata_replaces), style = MaterialTheme.typography.titleMedium)
                val fields = buildList {
                    add(stringResource(R.string.metadata_find))
                    if (!item.coverUrl.isNullOrBlank()) add(stringResource(R.string.metadata_field_cover))
                    if (!item.description.isNullOrBlank()) add(stringResource(R.string.metadata_field_description))
                }
                fields.forEach { field ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s), verticalAlignment = Alignment.CenterVertically) {
                        Icon(ActionIcons.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(field, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(
                    stringResource(R.string.metadata_field_external),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            val saving = write == TitleViewModel.MetadataWrite.Saving
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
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
}

@Composable
private fun WriteError(write: TitleViewModel.MetadataWrite) {
    if (write is TitleViewModel.MetadataWrite.Failed) {
        Text(stringResource(R.string.metadata_save_failed), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun MetadataResultRow(item: ExternalMetadata, enabled: Boolean, onClick: () -> Unit) {
    YomuCompactCard(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
    ) {
        Row(Modifier.padding(Dimens.m), horizontalArrangement = Arrangement.spacedBy(Dimens.m), verticalAlignment = Alignment.CenterVertically) {
            CoverImage(item.coverUrl, item.title, Modifier.width(64.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                MetadataSecondaryText(item, maxLines = 2)
                item.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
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
    Text(item.subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun MetadataResetButton(
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    saving: Boolean = false,
) {
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val requestReset = {
        focus.clearFocus()
        confirmReset = true
    }
    GlassIconButton(onClick = requestReset, enabled = !saving, modifier = modifier) {
        if (saving) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Outlined.Restore, stringResource(R.string.metadata_source_option))
        }
    }
    if (confirmReset) {
        ConfirmDialog(
            title = stringResource(R.string.metadata_source_option),
            text = stringResource(R.string.metadata_reset_hint),
            confirmLabel = stringResource(R.string.metadata_reset_confirm),
            onConfirm = {
                confirmReset = false
                onReset()
            },
            onDismiss = { confirmReset = false },
        )
    }
}
