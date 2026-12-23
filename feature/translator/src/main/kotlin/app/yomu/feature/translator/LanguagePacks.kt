package app.yomu.feature.translator

import app.yomu.core.ui.components.ResultIcon
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Translate
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.YomuListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.PreferenceHeader
import app.yomu.core.ui.components.PreferenceSwitch
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.data.translation.MlKitEngine
import app.yomu.data.translation.ModelDownloadWifiRequired
import app.yomu.data.translation.TranslationService
import app.yomu.domain.translation.TranslationException
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LanguagePack(val code: String, val name: String, val downloaded: Boolean, val busy: Boolean = false)

internal fun modelDownloadErrorMessage(context: Context, error: Throwable): String = when (error) {
    is ModelDownloadWifiRequired -> context.getString(R.string.packs_wifi_required)
    is TranslationException -> if (error.kind == TranslationException.Kind.MODEL_CHECK_FAILED) {
        context.getString(R.string.tr_model_check_failed)
    } else {
        errorMessage(context, error)
    }
    else -> errorMessage(context, error)
}

/** Manages ML Kit offline translation models. */
class LanguagePacksViewModel(private val service: TranslationService, private val settings: AppSettings) : ViewModel() {
    private val _packs = MutableStateFlow<List<LanguagePack>?>(null)
    val packs: StateFlow<List<LanguagePack>?> = _packs
    private val _refreshError = MutableStateFlow<Throwable?>(null)
    val refreshError: StateFlow<Throwable?> = _refreshError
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
                service.mlKit.downloadedModels()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _refreshError.value = error
                return@launch
            }
            val all = service.mlKit.supportedLanguages()
            val busy = _packs.value.orEmpty().filter { it.busy }.map { it.code }.toSet()
            _packs.value = all.map { LanguagePack(it, Languages.name(it), it in downloaded || it == "en", it in busy) }
                .sortedWith(compareByDescending<LanguagePack> { it.downloaded }.thenBy { it.name })
        }
    }

    private fun setBusy(code: String, busy: Boolean) = _packs.update { l -> l?.map { if (it.code == code) it.copy(busy = busy) else it } }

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

    fun delete(code: String) = viewModelScope.launch(ScreenErrors) {
        setBusy(code, true)
        runCatching { service.mlKit.delete(code) }.onFailure { errors.send(it) }
        setBusy(code, false)
        refresh()
    }

    fun setWifiOnly(v: Boolean) = viewModelScope.launch(ScreenErrors) { settings.modelsWifiOnly.set(v) }
}

@Composable
fun LanguagePacksScreen(viewModel: LanguagePacksViewModel, onBack: () -> Unit) {
    val packs by viewModel.packs.collectAsStateWithLifecycle()
    val refreshError by viewModel.refreshError.collectAsStateWithLifecycle()
    val wifiOnly by viewModel.wifiOnly.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<LanguagePack?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.errorFlow.collect { snackbar.showSnackbar(modelDownloadErrorMessage(context, it)) } }
    val topBarBackdrop = rememberHazeState()
    Scaffold(
        snackbarHost = { YomuSnackbarHost(snackbar, backdrop = topBarBackdrop) },
        topBar = {
            GlassTopBarBackground(topBarBackdrop) { TopAppBar(
                colors = glassTopBarColors(),
                title = { TopBarTitle(stringResource(R.string.packs_title)) },
                navigationIcon = { GlassIconButton(onClick = onBack) { Icon(ActionIcons.Back, stringResource(UiR.string.back)) } },
            ) }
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
        LazyColumn(Modifier.fillMaxSize().hazeSource(topBarBackdrop),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = navBarBottomPadding(24.dp) + padding.calculateBottomPadding()),
        ) {
            item {
                Column {
                    Text(
                        stringResource(R.string.packs_summary, MlKitEngine.MODEL_SIZE_MB),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    PreferenceSwitch(stringResource(R.string.packs_wifi_only), wifiOnly, viewModel::setWifiOnly)
                }
            }
            val (down, avail) = list.partition { it.downloaded }
            item { PreferenceHeader(stringResource(R.string.packs_downloaded, down.size)) }
            items(down, key = { "d" + it.code }) { p -> PackRow(p, onDownload = {}, onDelete = { confirmDelete = p }) }
            item { PreferenceHeader(stringResource(R.string.packs_available)) }
            items(avail, key = { "a" + it.code }) { p -> PackRow(p, onDownload = { viewModel.download(p.code) }, onDelete = {}) }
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
}

@Composable
private fun PackRow(p: LanguagePack, onDownload: () -> Unit, onDelete: () -> Unit) {
    YomuListItem(
        leadingContent = {
            ResultIcon(
                p.downloaded, Icons.Default.CheckCircle, Icons.Outlined.Translate, null,
                onTint = MaterialTheme.colorScheme.primary, offTint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        headlineContent = { Text(p.name) },
        supportingContent = {
            Text(
                if (p.downloaded) stringResource(if (p.code == "en") R.string.packs_builtin else R.string.packs_ready) else stringResource(R.string.packs_size, MlKitEngine.MODEL_SIZE_MB),
            )
        },
        trailingContent = {
            when {
                p.busy -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    ExpressiveLoadingIndicator(Modifier.size(24.dp))
                }
                p.code == "en" -> {}
                p.downloaded -> GlassIconButton(onClick = onDelete) { Icon(ActionIcons.Delete, stringResource(UiR.string.delete)) }
                else -> GlassIconButton(onClick = onDownload) { Icon(ActionIcons.Download, stringResource(R.string.packs_download)) }
            }
        },
    )
}
