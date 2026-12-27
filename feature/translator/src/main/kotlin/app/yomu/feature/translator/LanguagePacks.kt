package app.yomu.feature.translator

import android.content.Context
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.ScreenErrors
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.stateIn
import app.yomu.core.ui.R as UiR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.PreferenceHeader
import app.yomu.core.ui.components.PreferenceSwitch
import app.yomu.core.ui.components.ResultIcon
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuListItem
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.translation.MlKitEngine
import app.yomu.data.translation.ModelDownloadWifiRequired
import app.yomu.data.translation.TranslationService
import app.yomu.domain.translation.TranslationException
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LanguagePack(
    val code: String,
    val name: String,
    val downloaded: Boolean,
    val busy: Boolean = false,
    val sizeBytes: Long? = null,
)

internal fun modelDownloadErrorMessage(context: Context, error: Throwable): String = when (error) {
    is ModelDownloadWifiRequired -> context.getString(R.string.packs_wifi_required)
    is TranslationException -> if (error.kind == TranslationException.Kind.MODEL_CHECK_FAILED) {
        context.getString(R.string.tr_model_check_failed)
    } else {
        errorMessage(context, error)
    }
    else -> errorMessage(context, error)
}

/** Manages ML Kit offline translation models with exact on-disk sizes and multi-select actions. */
class LanguagePacksViewModel(private val service: TranslationService, private val settings: AppSettings) : ViewModel() {
    private val _packs = MutableStateFlow<List<LanguagePack>?>(null)
    val packs: StateFlow<List<LanguagePack>?> = _packs
    private val _refreshError = MutableStateFlow<Throwable?>(null)
    val refreshError: StateFlow<Throwable?> = _refreshError
    private val _selected = MutableStateFlow<Set<String>>(emptySet())
    val selected: StateFlow<Set<String>> = _selected
    val wifiOnly = settings.modelsWifiOnly.stateIn(viewModelScope)
    private var refreshJob: Job? = null
    private val errors = Channel<Throwable>(Channel.BUFFERED)
    val errorFlow = errors.receiveAsFlow()

    init {
        refresh()
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch(ScreenErrors) {
            _refreshError.value = null
            val downloaded = try {
                service.mlKit.downloadedModels(forceRefresh = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _refreshError.value = error
                return@launch
            }
            val all = service.mlKit.supportedLanguages()
            val sizes = withContext(Dispatchers.IO) {
                downloaded.associateWith { code -> service.mlKit.modelSizeBytes(code) }
            }
            val busy = _packs.value.orEmpty().filter { it.busy }.map { it.code }.toSet()
            _packs.value = all.map { code ->
                val isDown = code in downloaded || code == "en"
                LanguagePack(
                    code = code,
                    name = Languages.name(code),
                    downloaded = isDown,
                    busy = code in busy,
                    sizeBytes = if (isDown && code != "en") sizes[code] else null,
                )
            }.sortedWith(compareByDescending<LanguagePack> { it.downloaded }.thenBy { it.name })
        }
    }

    private fun setBusy(code: String, busy: Boolean) = _packs.update { l -> l?.map { if (it.code == code) it.copy(busy = busy) else it } }

    fun toggleSelect(code: String) {
        if (code == "en") return
        _selected.update { if (code in it) it - code else it + code }
    }

    fun clearSelection() {
        _selected.value = emptySet()
    }

    fun selectAllDownloaded() {
        val removable = _packs.value.orEmpty().filter { it.downloaded && it.code != "en" }.map { it.code }.toSet()
        _selected.value = if (_selected.value == removable && removable.isNotEmpty()) emptySet() else removable
    }

    fun download(code: String) = viewModelScope.launch(ScreenErrors) {
        if (_packs.value.orEmpty().none { it.code == code && !it.busy && !it.downloaded }) return@launch
        setBusy(code, true)
        try {
            service.mlKit.download(code, settings.modelsWifiOnly.get())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            errors.send(error)
        } finally {
            setBusy(code, false)
        }
        refresh()
    }

    fun downloadSelected() {
        val codes = _selected.value
        val targets = _packs.value.orEmpty().filter { it.code in codes && !it.downloaded && !it.busy }.map { it.code }
        clearSelection()
        targets.forEach { download(it) }
    }

    fun delete(code: String) = viewModelScope.launch(ScreenErrors) {
        setBusy(code, true)
        runCatching { service.mlKit.delete(code) }.onFailure { errors.send(it) }
        setBusy(code, false)
        refresh()
    }

    fun deleteSelected() {
        val codes = _selected.value
        val targets = _packs.value.orEmpty().filter { it.code in codes && it.downloaded && it.code != "en" && !it.busy }.map { it.code }
        clearSelection()
        if (targets.isEmpty()) return
        viewModelScope.launch(ScreenErrors) {
            targets.forEach { setBusy(it, true) }
            try {
                targets.forEach { code ->
                    runCatching { service.mlKit.delete(code) }.onFailure { errors.send(it) }
                }
            } finally {
                targets.forEach { setBusy(it, false) }
            }
            refresh()
        }
    }

    fun setWifiOnly(v: Boolean) = viewModelScope.launch(ScreenErrors) { settings.modelsWifiOnly.set(v) }
}

private val RECOMMENDED_CODES = linkedSetOf("ru", "ja", "zh", "ko", "de", "fr", "es", "uk")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LanguagePacksScreen(viewModel: LanguagePacksViewModel, onBack: () -> Unit) {
    val packs by viewModel.packs.collectAsStateWithLifecycle()
    val refreshError by viewModel.refreshError.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val wifiOnly by viewModel.wifiOnly.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<LanguagePack?>(null) }
    var confirmDeleteMulti by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { viewModel.clearSelection() }
    LaunchedEffect(viewModel) { viewModel.errorFlow.collect { snackbar.showSnackbar(modelDownloadErrorMessage(context, it)) } }
    val topBarBackdrop = rememberHazeState()

    val selectedPacks = remember(packs, selected) { packs.orEmpty().filter { it.code in selected } }
    val selectedDownloadable = remember(selectedPacks) { selectedPacks.count { !it.downloaded } }
    val selectedDeletable = remember(selectedPacks) { selectedPacks.filter { it.downloaded && it.code != "en" } }

    Scaffold(
        snackbarHost = { YomuSnackbarHost(snackbar, backdrop = topBarBackdrop) },
        topBar = {
            GlassTopBarBackground(topBarBackdrop) {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = {
                        TopBarTitle(
                            if (selecting) stringResource(R.string.packs_selected, selected.size)
                            else stringResource(R.string.packs_title),
                        )
                    },
                    navigationIcon = {
                        GlassIconButton(onClick = { if (selecting) viewModel.clearSelection() else onBack() }) {
                            Icon(
                                if (selecting) ActionIcons.Close else ActionIcons.Back,
                                stringResource(if (selecting) UiR.string.cancel else UiR.string.back),
                            )
                        }
                    },
                    actions = {
                        if (selecting) {
                            GlassIconButton(onClick = viewModel::selectAllDownloaded) {
                                Icon(Icons.Default.SelectAll, stringResource(UiR.string.select_all))
                            }
                            if (selectedDownloadable > 0) {
                                GlassIconButton(onClick = viewModel::downloadSelected) {
                                    Icon(ActionIcons.Download, stringResource(R.string.packs_download_selected))
                                }
                            }
                            if (selectedDeletable.isNotEmpty()) {
                                GlassIconButton(onClick = { confirmDeleteMulti = true }) {
                                    Icon(ActionIcons.Delete, stringResource(R.string.packs_delete_selected))
                                }
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        val error = refreshError
        if (error != null) {
            ErrorState(error, Modifier.padding(padding).hazeSource(topBarBackdrop), onRetry = { viewModel.refresh() })
            return@Scaffold
        }
        val list = packs
        if (list == null) {
            SkeletonList(Modifier.padding(padding).hazeSource(topBarBackdrop))
            return@Scaffold
        }
        val q = query.trim().lowercase()
        val filtered = remember(list, q) {
            if (q.isEmpty()) list else list.filter { it.name.lowercase().contains(q) || it.code.lowercase().contains(q) }
        }
        val (down, avail) = remember(filtered) { filtered.partition { it.downloaded } }
        val systemLang = remember { Locale.getDefault().language.lowercase() }
        val recommended = remember(avail, q, systemLang) {
            if (q.isNotEmpty()) emptyList()
            else avail.filter { it.code == systemLang || it.code in RECOMMENDED_CODES }
                .sortedBy { if (it.code == systemLang) 0 else 1 }
        }
        val otherAvail = remember(avail, recommended) {
            val recCodes = recommended.map { it.code }.toSet()
            avail.filterNot { it.code in recCodes }
        }
        val exactTotalBytes = remember(down) {
            val extras = down.filter { it.code != "en" }
            if (extras.isEmpty()) 0L
            else if (extras.all { it.sizeBytes != null }) extras.sumOf { it.sizeBytes ?: 0L }
            else -1L
        }
        val approxTotalMb = (down.count { it.code != "en" }).coerceAtLeast(0) * MlKitEngine.MODEL_SIZE_MB

        LazyColumn(
            Modifier.fillMaxSize().hazeSource(topBarBackdrop),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = navBarBottomPadding(24.dp) + padding.calculateBottomPadding()),
        ) {
            item(key = "header") {
                Column {
                    SearchField(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(R.string.packs_search),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                    )
                    Text(
                        stringResource(R.string.packs_summary, MlKitEngine.MODEL_SIZE_MB),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                    )
                    PackGroupCard {
                        PreferenceSwitch(stringResource(R.string.packs_wifi_only), wifiOnly, viewModel::setWifiOnly)
                    }
                }
            }
            if (down.isNotEmpty()) {
                item(key = "down-header") {
                    PreferenceHeader(
                        when {
                            exactTotalBytes > 0L -> stringResource(
                                R.string.packs_downloaded_exact,
                                down.size,
                                Formatter.formatShortFileSize(context, exactTotalBytes),
                            )
                            approxTotalMb > 0 -> stringResource(R.string.packs_downloaded_size, down.size, approxTotalMb)
                            else -> stringResource(R.string.packs_downloaded, down.size)
                        },
                    )
                }
                item(key = "down-card") {
                    PackGroupCard {
                        down.forEachIndexed { idx, p ->
                            if (idx > 0) HorizontalDivider(Modifier.padding(start = 56.dp, end = Dimens.l), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            PackRow(
                                p = p,
                                selecting = selecting,
                                isSelected = p.code in selected,
                                onToggleSelect = { viewModel.toggleSelect(p.code) },
                                onDownload = {},
                                onDelete = { confirmDelete = p },
                            )
                        }
                    }
                }
            }
            if (recommended.isNotEmpty()) {
                item(key = "rec-header") { PreferenceHeader(stringResource(R.string.packs_recommended)) }
                item(key = "rec-card") {
                    PackGroupCard {
                        recommended.forEachIndexed { idx, p ->
                            if (idx > 0) HorizontalDivider(Modifier.padding(start = 56.dp, end = Dimens.l), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            PackRow(
                                p = p,
                                selecting = selecting,
                                isSelected = p.code in selected,
                                onToggleSelect = { viewModel.toggleSelect(p.code) },
                                onDownload = { viewModel.download(p.code) },
                                onDelete = {},
                            )
                        }
                    }
                }
            }
            if (otherAvail.isNotEmpty()) {
                item(key = "avail-header") { PreferenceHeader(stringResource(R.string.packs_available)) }
                item(key = "avail-card") {
                    PackGroupCard {
                        otherAvail.forEachIndexed { idx, p ->
                            if (idx > 0) HorizontalDivider(Modifier.padding(start = 56.dp, end = Dimens.l), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            PackRow(
                                p = p,
                                selecting = selecting,
                                isSelected = p.code in selected,
                                onToggleSelect = { viewModel.toggleSelect(p.code) },
                                onDownload = { viewModel.download(p.code) },
                                onDelete = {},
                            )
                        }
                    }
                }
            }
        }
    }
    confirmDelete?.let { p ->
        ConfirmDialog(
            title = stringResource(R.string.packs_delete_title, p.name),
            text = stringResource(R.string.packs_delete_text),
            confirmLabel = stringResource(UiR.string.delete),
            onConfirm = { viewModel.delete(p.code); confirmDelete = null },
            onDismiss = { confirmDelete = null },
            destructive = true,
        )
    }
    if (confirmDeleteMulti && selectedDeletable.isNotEmpty()) {
        val totalBytes = selectedDeletable.sumOf { it.sizeBytes ?: (MlKitEngine.MODEL_SIZE_MB * 1024L * 1024L) }
        val sizeText = Formatter.formatShortFileSize(context, totalBytes)
        ConfirmDialog(
            title = stringResource(R.string.packs_delete_multi_title, selectedDeletable.size),
            text = stringResource(R.string.packs_delete_multi_text, sizeText),
            confirmLabel = stringResource(UiR.string.delete),
            onConfirm = { viewModel.deleteSelected(); confirmDeleteMulti = false },
            onDismiss = { confirmDeleteMulti = false },
            destructive = true,
        )
    }
}

@Composable
private fun PackGroupCard(content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
    ) {
        Column { content() }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PackRow(
    p: LanguagePack,
    selecting: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val selectable = p.code != "en"
    YomuListItem(
        shape = androidx.compose.ui.graphics.RectangleShape,
        containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f) else Color.Transparent,
        leadingContent = {
            if (selecting && selectable) {
                YomuCheckbox(checked = isSelected, onCheckedChange = null)
            } else {
                ResultIcon(
                    p.downloaded, Icons.Default.CheckCircle, Icons.Outlined.Translate, null,
                    onTint = MaterialTheme.colorScheme.primary, offTint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        headlineContent = { Text(p.name) },
        supportingContent = {
            Text(
                when {
                    p.code == "en" -> stringResource(R.string.packs_builtin)
                    p.downloaded && p.sizeBytes != null -> stringResource(
                        R.string.packs_ready_size,
                        Formatter.formatShortFileSize(context, p.sizeBytes),
                    )
                    p.downloaded -> stringResource(R.string.packs_ready)
                    else -> stringResource(R.string.packs_size, MlKitEngine.MODEL_SIZE_MB)
                },
            )
        },
        trailingContent = {
            if (!selecting) {
                when {
                    p.busy -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        ExpressiveLoadingIndicator(Modifier.size(24.dp))
                    }
                    p.code == "en" -> {}
                    p.downloaded -> GlassIconButton(onClick = onDelete) { Icon(ActionIcons.Delete, stringResource(UiR.string.delete)) }
                    else -> GlassIconButton(onClick = onDownload) { Icon(ActionIcons.Download, stringResource(R.string.packs_download)) }
                }
            }
        },
        modifier = if (selectable) {
            Modifier.combinedClickable(
                onClick = { if (selecting) onToggleSelect() },
                onLongClick = onToggleSelect,
            )
        } else {
            Modifier
        },
    )
}
