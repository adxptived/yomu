package app.yomu.feature.catalog

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.GlassActionRow
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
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
            onProvider = { next, query -> viewModel.searchMetadata(query, next) },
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
    fun deselect() {
        selectedProvider = null
        selectedId = null
    }
    fun back() {
        if (saving) return
        if (preview != null) deselect() else onBack()
    }
    fun submit(text: String) {
        if (text.isBlank() || saving || unavailable != null || state == TitleViewModel.MetadataSearchState.Loading) return
        deselect()
        focus.clearFocus()
        onSearch(text.trim())
    }

    // Let the system dismiss the IME first; toolbar Back has the same navigation semantics as system Back.
    BackHandler(onBack = ::back)
    MetadataScaffold(preview = preview != null, onBack = ::back, backEnabled = !saving) { modifier, padding ->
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
                        SearchField(
                            query = query,
                            onQueryChange = { text ->
                                if (!saving) {
                                    query = text
                                    deselect()
                                    onQueryEdited()
                                }
                            },
                            placeholder = stringResource(R.string.metadata_match_query),
                            onSearch = ::submit,
                        )
                        ProviderPicker(providers, provider, enabled = !saving && providers.isNotEmpty()) { next ->
                            deselect()
                            focus.clearFocus()
                            onProvider(next, query.trim())
                        }
                        WriteError(write)
                        GlassActionRow(
                            secondary = {
                                GlassButton(onClick = onUseSource, enabled = !saving) {
                                    Text(stringResource(if (saving) R.string.metadata_saving else R.string.metadata_source_option))
                                }
                            },
                            primary = {
                                GlassButton(
                                    accent = true,
                                    onClick = { submit(query) },
                                    enabled = query.isNotBlank() && unavailable == null && !saving &&
                                        state != TitleViewModel.MetadataSearchState.Loading,
                                ) { Text(stringResource(R.string.metadata_match_search)) }
                            },
                        )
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
    content: @Composable (Modifier, PaddingValues) -> Unit,
) {
    val haze = rememberHazeState()
    Scaffold(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).imePadding(),
        topBar = {
            GlassTopBarBackground(haze) {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = { Text(stringResource(if (preview) R.string.metadata_preview else R.string.metadata_match_title)) },
                    navigationIcon = {
                        GlassIconButton(onClick = onBack, enabled = backEnabled) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreR.string.back))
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
private fun ProviderPicker(
    providers: List<MetadataProviderState>,
    provider: MetadataProvider?,
    enabled: Boolean,
    onSelect: (MetadataProvider) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Surface(
            onClick = { open = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Row(
                Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.metadata_provider),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(provider?.displayName ?: stringResource(R.string.metadata_provider_choose), style = MaterialTheme.typography.titleMedium)
                }
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
        }
        YomuDropdownMenu(open, onDismissRequest = { open = false }) {
            providers.forEach { entry ->
                YomuMenuItem(entry.provider.displayName, selected = entry.provider == provider, onClick = {
                    open = false
                    onSelect(entry.provider)
                })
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
    item(key = "results") { Text(stringResource(R.string.browse_results), style = MaterialTheme.typography.titleMedium) }
    when (state) {
        TitleViewModel.MetadataSearchState.Idle -> item(key = "idle") {
            Text(stringResource(R.string.metadata_search_idle), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TitleViewModel.MetadataSearchState.Loading -> item(key = "loading") {
            Box(Modifier.fillMaxWidth().padding(Dimens.xl), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        is TitleViewModel.MetadataSearchState.Failed -> if (state.provider == provider) item(key = "error") {
            val error = state.error
            if (error != null) ErrorState(error, onRetry = onRetry) else MetadataUnavailable(state.availability)
        }
        is TitleViewModel.MetadataSearchState.Ready -> if (state.provider == provider) {
            if (state.results.isEmpty()) item(key = "empty") {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(Modifier.fillMaxWidth().padding(Dimens.l), horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                        Icon(Icons.Outlined.SearchOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                            Text(stringResource(R.string.metadata_match_empty), style = MaterialTheme.typography.titleSmall)
                            Text(
                                stringResource(R.string.metadata_search_empty_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else items(state.results, key = { "${it.provider}:${it.id}" }) { item ->
                MetadataResultRow(item) { onPreview(item) }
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
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.m), verticalAlignment = Alignment.Top) {
                CoverImage(item.coverUrl, item.title, Modifier.width(72.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    Text(item.title, style = MaterialTheme.typography.headlineSmall)
                    MetadataSecondaryText(item)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                Text(stringResource(R.string.metadata_replaces), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.metadata_field_external))
                if (!item.coverUrl.isNullOrBlank()) Text(stringResource(R.string.metadata_field_cover))
                if (!item.description.isNullOrBlank()) Text(stringResource(R.string.metadata_field_description))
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
        item.description?.takeIf { it.isNotBlank() }?.let { description ->
            item { Text(description, style = MaterialTheme.typography.bodyMedium) }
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
private fun MetadataResultRow(item: ExternalMetadata, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
    ) {
        Row(Modifier.padding(Dimens.s), horizontalArrangement = Arrangement.spacedBy(Dimens.s), verticalAlignment = Alignment.CenterVertically) {
            CoverImage(item.coverUrl, item.title, Modifier.width(48.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                MetadataSecondaryText(item, maxLines = 2)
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
    Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = color)
}
