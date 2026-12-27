package app.yomu.feature.translator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.UiState
import app.yomu.core.datastore.AppSettings
import app.yomu.data.glossary.GlossaryRepository
import app.yomu.data.translation.TranslationService
import app.yomu.domain.translation.CloudConsentRequest
import app.yomu.domain.translation.CloudConsentRequired
import app.yomu.domain.translation.TextShield
import app.yomu.domain.translation.TranslationException
import app.yomu.domain.translation.TranslationPrivacy
import app.yomu.domain.translation.TranslationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EngineOption(val id: String, val name: String, val offline: Boolean, val configured: Boolean)

data class TranslationUi(
    val source: String = "",
    /** null = detect automatically. */
    val from: String? = null,
    val to: String = "",
    /** null = automatic engine chain from the settings. */
    val engineId: String? = null,
    val bookId: Long? = null,
    val retainHonorifics: Boolean = false,
    val engines: List<EngineOption> = emptyList(),
    val downloadedModels: Set<String> = emptySet(),
    val missingModels: List<String> = emptyList(),
    val sameLanguage: Boolean = false,
    val result: UiState<TranslationResult> = UiState.Empty,
    val refreshing: Boolean = false,
    val translationError: TranslationException.Kind? = null,
    val consent: CloudConsentRequest? = null,
    val downloading: Boolean = false,
    val modelDownloadError: Throwable? = null,
)

/** State of the translation bottom sheet: one source text, switchable engine and languages. */
class TranslationViewModel(
    private val service: TranslationService,
    private val settings: AppSettings,
    val speaker: Speaker,
    private val glossary: GlossaryRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(TranslationUi())
    val state: StateFlow<TranslationUi> = _state
    private var job: Job? = null

    init {
        viewModelScope.launch(ScreenErrors) {
            val engines = service.engines.map { EngineOption(it.id, it.displayName, it.isOffline, it.isConfigured()) }
            val downloaded = runCatching { service.mlKit.downloadedModels() + "en" }.getOrDefault(setOf("en"))
            _state.update { it.copy(engines = engines, downloadedModels = downloaded, to = it.to.ifBlank { service.targetLanguage() }) }
        }
    }

    fun start(text: String, from: String? = null, bookId: Long? = null, retainHonorifics: Boolean = false) {
        _state.update { it.copy(source = text.trim(), from = from, bookId = bookId, retainHonorifics = retainHonorifics) }
        translate()
    }

    fun updateSource(text: String) {
        _state.update { it.copy(source = text) }
        translate()
    }

    fun setEngine(id: String?) {
        _state.update { it.copy(engineId = id) }
        translate()
    }

    fun setFrom(lang: String?) {
        _state.update { it.copy(from = lang) }
        translate()
    }

    fun setTo(lang: String) {
        _state.update { it.copy(to = lang) }
        viewModelScope.launch(ScreenErrors) { settings.targetLang.set(lang) }
        translate()
    }

    fun swap() {
        val s = _state.value
        val detected = (s.result as? UiState.Data)?.value?.from ?: s.from ?: return
        val translated = (s.result as? UiState.Data)?.value?.translated
        _state.update { it.copy(from = s.to, to = detected, source = translated ?: s.source) }
        translate()
    }

    fun retry() = translate()

    fun approveCloud(request: CloudConsentRequest, privacy: TranslationPrivacy) {
        if (_state.value.consent != request) return
        viewModelScope.launch(ScreenErrors) {
            service.approve(request, privacy)
            if (_state.value.consent == request) translate()
        }
    }

    fun declineCloud() {
        _state.update { it.copy(consent = null) }
    }

    fun downloadModels() {
        val s = _state.value
        if (s.downloading) return
        _state.update { it.copy(downloading = true, modelDownloadError = null) }
        viewModelScope.launch(ScreenErrors) {
            try {
                val from = s.from ?: service.mlKit.detectLanguage(s.source)
                val to = s.to.ifBlank { service.targetLanguage() }
                val wifi = settings.modelsWifiOnly.get()
                val installed = service.mlKit.downloadedModels()
                listOfNotNull(from, to).distinct().filterNot { it in installed }.forEach { service.mlKit.download(it, wifi) }
                val updated = runCatching { service.mlKit.downloadedModels(forceRefresh = true) + "en" }.getOrDefault(s.downloadedModels)
                _state.update { it.copy(downloadedModels = updated, missingModels = emptyList()) }
                translate()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { current ->
                    if (current.source == s.source && current.from == s.from && current.to == s.to) {
                        current.copy(modelDownloadError = error)
                    } else {
                        current
                    }
                }
            } finally {
                _state.update { it.copy(downloading = false) }
            }
        }
    }

    private fun translate() {
        val s = _state.value
        job?.cancel()
        if (s.source.isBlank()) {
            _state.update {
                it.copy(
                    result = UiState.Empty,
                    refreshing = false,
                    translationError = null,
                    consent = null,
                    modelDownloadError = null,
                    missingModels = emptyList(),
                    sameLanguage = false,
                )
            }
            return
        }
        job = viewModelScope.launch(ScreenErrors) {
            _state.update {
                val keepPrevious = it.result is UiState.Data
                it.copy(
                    result = if (keepPrevious) it.result else UiState.Loading,
                    refreshing = keepPrevious,
                    translationError = null,
                    consent = null,
                    modelDownloadError = null,
                    missingModels = emptyList(),
                    sameLanguage = false,
                )
            }
            try {
                val to = s.to.ifBlank { service.targetLanguage() }
                val effectiveFrom = s.from ?: runCatching { service.detect(s.source) }.getOrNull()
                if (effectiveFrom != null && effectiveFrom.equals(to, ignoreCase = true)) {
                    _state.update {
                        it.copy(
                            result = UiState.Empty,
                            refreshing = false,
                            to = to,
                            sameLanguage = true,
                        )
                    }
                    return@launch
                }
                val shield = TextShield(glossary.shieldRules(s.bookId), s.retainHonorifics)
                ensureActive()
                val translated = service.translate(s.source, s.from, to, s.engineId, shield)
                ensureActive()
                _state.update { it.copy(result = UiState.Data(translated), refreshing = false, to = to, sameLanguage = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                val kind = (e as? TranslationException)?.kind
                val missing = if (kind == TranslationException.Kind.MODEL_MISSING) {
                    val to = s.to.ifBlank { service.targetLanguage() }
                    runCatching { service.mlKit.missingModels(s.from, to, s.source) }.getOrDefault(emptyList())
                } else emptyList()
                _state.update {
                    it.copy(
                        result = UiState.Error(app.yomu.core.common.AppError.from(e)),
                        refreshing = false,
                        translationError = kind,
                        missingModels = missing,
                        consent = (e as? CloudConsentRequired)?.request,
                    )
                }
            }
        }
    }

    override fun onCleared() {
        speaker.stop()
    }
}
