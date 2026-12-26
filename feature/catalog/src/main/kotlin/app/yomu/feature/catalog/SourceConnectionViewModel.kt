package app.yomu.feature.catalog

import android.content.Context
import android.net.Uri
import app.yomu.data.library.prepareStorageAccess
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.ScreenErrors
import app.yomu.data.audio.AudioSubscriptionRepository
import app.yomu.data.audio.AudiobookStore
import app.yomu.data.audio.YouTubeClient
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.library.ImportOutcome
import app.yomu.data.library.ImportService
import app.yomu.data.source.SourceManager
import app.yomu.data.source.audiobookshelf.AudiobookshelfClient
import app.yomu.source.ConnectionKind
import app.yomu.source.ConnectionProbe
import app.yomu.source.ProbeResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One-shot results of the wizard. */
sealed interface SourceConnectionEvent {
    /**
     * The connection was saved and is usable: [sourceId] for a catalogue, [bookId] for an audio link or a podcast
     * subscription. The caller can open the exact result instead of guessing from the title.
     */
    data class Saved(val sourceId: Long?, val title: String, val bookId: Long? = null) : SourceConnectionEvent

    /** A pasted link was recognised as a Tachiyomi extension store or LNReader plugin repository. */
    data class OpenExtensionRepo(val url: String, val isNovelPlugins: Boolean) : SourceConnectionEvent
}

/**
 * The connection wizard's owner.
 *
 * The checks and the save run here, not in the composable: a rotation during the probe must not lose it, and a second
 * tap on "Add" must not save the same catalogue twice ([saveJob] guards the whole flow).
 */
class SourceConnectionViewModel(
    private val context: Context,
    private val catalog: CatalogRepository,
    private val sources: SourceManager,
    private val audiobooks: AudiobookStore,
    private val subscriptions: AudioSubscriptionRepository,
    private val importer: ImportService,
    private val httpClient: () -> okhttp3.OkHttpClient = { app.yomu.source.SourceNetwork.client },
) : ViewModel() {
    private val _state = MutableStateFlow(SourceConnectionFlow.initial)
    val state: StateFlow<SourceConnectionState> = _state

    private val _events = Channel<SourceConnectionEvent>(Channel.BUFFERED)
    val events: Flow<SourceConnectionEvent> = _events.receiveAsFlow()

    /** One request at a time: a second check would race the first answer into the screen. */
    private var checkJob: Job? = null
    private var saveJob: Job? = null
    private var preparation: Job? = null

    fun cancelPreparation() {
        if (!_state.value.preparing) return
        preparation?.cancel()
        _state.update { SourceConnectionFlow.back(it).copy(preparing = false) }
    }

    fun chooseContent(content: ConnectionContent) = _state.update { SourceConnectionFlow.chooseContent(it, content) }

    fun chooseMethod(method: ConnectionMethod) = _state.update { SourceConnectionFlow.chooseMethod(it, method) }

    fun setLogin(enabled: Boolean) = _state.update { SourceConnectionFlow.setLogin(it, enabled) }

    fun editAddress(address: String? = null, username: String? = null, password: String? = null, apiKey: String? = null) = _state.update {
        SourceConnectionFlow.editAddress(
            it,
            address ?: it.address,
            username ?: it.username,
            password ?: it.password,
            apiKey ?: it.apiKey,
        )
    }

    fun back() {
        checkJob?.cancel()
        checkJob = null
        _state.update { SourceConnectionFlow.back(it) }
    }

    /** Checks the address and advances to the preview only when the document was recognised. */
    fun check() {
        if (checkJob?.isActive == true) return
        check(SourceConnectionFlow.startCheck(_state.value))
    }

    private fun check(next: SourceConnectionState) {
        _state.value = next
        val probing = next.step as? ConnectionStep.Probing ?: return
        val rawAddress = probing.address

        if (next.method == null) {
            SourceConnectionFlow.detectRepoLink(rawAddress)?.let { repo ->
                val isNovel = repo.kind == RepoLinkKind.LNREADER
                ExtensionRepoHandoff.set(repo.url, repo.kind)
                _state.update { SourceConnectionFlow.extensionRepoDetected(it, repo.url, isNovel, repo.kind) }
                _events.trySend(SourceConnectionEvent.OpenExtensionRepo(repo.url, isNovel))
                return
            }
        }

        if ((next.method == null || next.method == ConnectionMethod.AUDIO_LINK) && YouTubeClient.parseUrl(rawAddress) != null) {
            val ytUrl = if (rawAddress.startsWith("http://", ignoreCase = true) || rawAddress.startsWith("https://", ignoreCase = true)) {
                rawAddress
            } else {
                "https://$rawAddress"
            }
            _state.update { state ->
                SourceConnectionFlow.detected(
                    state.copy(address = ytUrl, checkedAddress = ytUrl),
                    ProbeResult.Recognised(ConnectionKind.AUDIO),
                )
            }
            return
        }

        val probeUrl = webAddress(rawAddress) ?: rawAddress

        if (looksLikeAudioFile(probeUrl) && (next.method == null || next.method == ConnectionMethod.AUDIO_LINK)) {
            val invalid = ConnectionProbe.validateUrl(probeUrl)
            _state.update { state ->
                if (invalid == null) {
                    SourceConnectionFlow.detected(
                        state.copy(address = probeUrl, checkedAddress = probeUrl),
                        ProbeResult.Recognised(ConnectionKind.AUDIO),
                    )
                } else {
                    SourceConnectionFlow.checked(state, invalid)
                }
            }
            return
        }

        if (next.method == ConnectionMethod.AUDIOBOOKSHELF) {
            ConnectionProbe.validateUrl(probeUrl)?.let { invalid ->
                _state.update { SourceConnectionFlow.checked(it, invalid) }
                return
            }
            checkJob = viewModelScope.launch(ScreenErrors) {
                val cleanUrl = probeUrl.trim().trimEnd('/')
                val key = next.apiKey.trim()
                val user = next.username.trim()
                val pass = next.password
                val outcome = try {
                    when {
                        key.isNotEmpty() -> {
                            val auth = AudiobookshelfClient.authorize(cleanUrl, key, httpClient)
                            val libs = AudiobookshelfClient(cleanUrl, auth.token, httpClient).libraries()
                            AbsProbeOutcome(
                                result = ProbeResult.Recognised(ConnectionKind.AUDIOBOOKSHELF, title = auth.serverName ?: "Audiobookshelf", sampleItems = libs.size),
                                token = auth.token,
                                refreshToken = auth.refreshToken,
                                existingId = sources.existingAudiobookshelf(cleanUrl),
                            )
                        }
                        user.isNotEmpty() -> {
                            val auth = AudiobookshelfClient.login(cleanUrl, user, pass, httpClient)
                            val libs = AudiobookshelfClient(cleanUrl, auth.token, httpClient, auth.refreshToken).libraries()
                            AbsProbeOutcome(
                                result = ProbeResult.Recognised(ConnectionKind.AUDIOBOOKSHELF, title = auth.serverName ?: "Audiobookshelf", sampleItems = libs.size),
                                token = auth.token,
                                refreshToken = auth.refreshToken,
                                existingId = sources.existingAudiobookshelf(cleanUrl),
                            )
                        }
                        else -> {
                            val alive = AudiobookshelfClient.ping(cleanUrl, httpClient)
                            AbsProbeOutcome(if (alive) ProbeResult.NeedsAuth else ProbeResult.NetworkError, null, null, null)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    val res = if (e.message?.contains("Invalid", ignoreCase = true) == true || e.message?.contains("401") == true) {
                        ProbeResult.NeedsAuth
                    } else {
                        ProbeResult.NetworkError
                    }
                    AbsProbeOutcome(res, null, null, null)
                }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                _state.update {
                    if (it.step is ConnectionStep.Probing && it.checkedAddress == probing.address) {
                        SourceConnectionFlow.detected(
                            it.normalized(cleanUrl).copy(
                                absToken = outcome.token,
                                absRefreshToken = outcome.refreshToken,
                                existingCatalog = outcome.existingId,
                            ),
                            outcome.result,
                        )
                    } else {
                        it
                    }
                }
            }
            return
        }

        if (next.method == ConnectionMethod.AUDIO_LINK) {
            ConnectionProbe.validateUrl(probeUrl)?.let { invalid ->
                _state.update { SourceConnectionFlow.checked(it, invalid) }
                return
            }
        }

        checkJob = viewModelScope.launch(ScreenErrors) {
            val login = next.loginFor(probeUrl)
            val result = catalog.probeConnection(
                url = probeUrl,
                username = login?.username?.ifBlank { null },
                password = login?.password?.ifBlank { null },
                supported = supported(next.method),
                apiKey = login?.apiKey?.ifBlank { null },
                discoverOpdsPath = next.method == null || next.method == ConnectionMethod.OPDS,
            )
            val resolved = if (
                next.method == ConnectionMethod.AUDIO_LINK &&
                result is ProbeResult.Unsupported &&
                result.detected == ConnectionKind.UNKNOWN
            ) {
                ProbeResult.Recognised(ConnectionKind.AUDIO)
            } else {
                result
            }
            val finalUrl = (resolved as? ProbeResult.Recognised)?.resolvedUrl ?: probeUrl
            val existing = if (resolved is ProbeResult.Recognised && resolved.kind == ConnectionKind.OPDS) {
                sources.existingOpds(finalUrl)
            } else null
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            // A late answer to an address the user already replaced must not overwrite the current one.
            _state.update {
                if (it.step is ConnectionStep.Probing && it.checkedAddress == probing.address) {
                    SourceConnectionFlow.detected(
                        it.normalized(finalUrl).copy(existingCatalog = existing),
                        resolved,
                    )
                } else {
                    it
                }
            }
        }
    }

    /**
     * "Paste any link": probes without asking the type up front and routes to OPDS, YouTube, RSS, audio file,
     * extension repository, or novel plugin repository.
     */
    fun checkLink(address: String) {
        checkJob?.cancel()
        val fresh = _state.value.withoutLogin()
        check(SourceConnectionFlow.startPastedLink(fresh, address))
    }

    /**
     * A web page that is not a catalogue can still be a YouTube video or another page the audio importer knows how to
     * turn into an audiobook. The reader chooses that explicitly; the import then says whether it worked.
     */
    fun useAsAudioLink() {
        val state = _state.value
        val checked = state.checked ?: return
        val audio = checked.copy(kind = ConnectionKind.AUDIO)
        _state.value = state.withoutLogin().copy(
            method = ConnectionMethod.AUDIO_LINK,
            checked = audio,
            checkedTitle = state.checkedTitle ?: SourceConnectionFlow.suggestedName(state),
            step = ConnectionStep.Preview(audio),
        )
    }

    /** Repeats the check of the address that failed, without retyping it. */
    fun retry() {
        if (_state.value.address.isNotBlank()) check()
    }

    /** Saves the checked connection exactly once; a second call while saving is ignored. */
    fun save(catalogName: String = "") {
        if (saveJob?.isActive == true) return
        val next = SourceConnectionFlow.startSave(_state.value) ?: return
        val name = catalogName.trim().takeIf {
            (next.method == ConnectionMethod.OPDS || next.method == ConnectionMethod.AUDIOBOOKSHELF) && it.isNotEmpty()
        } ?: SourceConnectionFlow.suggestedName(next)
        _state.value = next
        saveJob = viewModelScope.launch(ScreenErrors) {
            withContext(NonCancellable) {
                try {
                    val sourceId: Long?
                    val bookId: Long?
                    when (next.method) {
                        ConnectionMethod.OPDS -> {
                            // The probe already answered for this address; the source is saved with the same name the
                            // preview showed.
                            val login = next.loginFor(next.checkedAddress)
                            sourceId = next.existingCatalog ?: sources.addOpds(
                                name = name,
                                url = next.checkedAddress,
                                username = login?.username?.ifBlank { null },
                                password = login?.password?.ifBlank { null },
                                preserveExisting = true,
                                apiKey = login?.apiKey?.ifBlank { null },
                            )
                            bookId = null
                        }
                        ConnectionMethod.AUDIOBOOKSHELF -> {
                            val token = next.absToken?.takeIf { it.isNotBlank() }
                                ?: next.apiKey.trim().takeIf { it.isNotEmpty() }
                            sourceId = if (token != null) {
                                sources.addAudiobookshelf(
                                    name = name,
                                    url = next.checkedAddress,
                                    token = token,
                                    refreshToken = next.absRefreshToken,
                                )
                            } else {
                                next.existingCatalog ?: throw IllegalStateException("Audiobookshelf sign-in required")
                            }
                            bookId = null
                        }
                        ConnectionMethod.AUDIO_LINK -> {
                            sourceId = null
                            bookId = when (val outcome = audiobooks.addLink(next.checkedAddress)) {
                                is ImportOutcome.Added -> outcome.bookId
                                is ImportOutcome.Duplicate -> outcome.bookId
                                is ImportOutcome.Failed -> throw outcome.error
                            }
                        }
                        ConnectionMethod.RSS -> {
                            // A subscription keeps the address and updates the book; the feed was already parsed by the
                            // check, and `subscribe` parses it once more before anything is written.
                            sourceId = null
                            bookId = subscriptions.subscribe(next.checkedAddress, SourceConnectionFlow.suggestedName(next))
                                .getOrElse { throw it }
                                .bookId
                        }
                        else -> return@withContext
                    }
                    _state.update { SourceConnectionFlow.saved(it) }
                    _events.send(SourceConnectionEvent.Saved(sourceId, name, bookId))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    _state.update { SourceConnectionFlow.saveFailed(it, e) }
                }
            }
        }
    }

    /** Connects a picked directory as the browsable Local catalog source without copying files into the library. */
    fun configureLocalCatalog(tree: Uri) = prepareImport(listOf(tree)) {
        sources.configureLocal(tree.toString())
        _state.update { SourceConnectionFlow.localConfigured(it, folderName) }
    }

    fun importFiles(uris: List<Uri>) = prepareImport(uris, directory = false) {
        val outcomes = importer.import(uris)
        _state.update { SourceConnectionFlow.imported(it, outcomes) }
    }

    fun importFolder(tree: Uri) = prepareImport(listOf(tree)) {
        val outcome = importer.importFolder(tree, folderName)
        _state.update { SourceConnectionFlow.imported(it, listOf(outcome)) }
    }

    private class Selection(val folderName: String)

    private fun prepareImport(
        uris: List<Uri>,
        directory: Boolean = true,
        commit: suspend Selection.() -> Unit,
    ) {
        val current = _state.value
        if (uris.isEmpty() || current.step == ConnectionStep.Importing || current.step == ConnectionStep.Saving) return
        _state.value = SourceConnectionFlow.importing(current).copy(preparing = true)
        preparation = viewModelScope.launch(ScreenErrors) {
            try {
                val name = prepareStorageAccess(context, uris, directory)
                val selection = Selection(name.orEmpty().ifBlank { "Folder" })
                // From here the repository owns a write. Leaving the route must not interrupt it.
                _state.update { it.copy(preparing = false) }
                withContext(NonCancellable) { selection.commit() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _state.update { SourceConnectionFlow.saveFailed(it.copy(preparing = false), failure) }
            }
        }
    }

    /** The document kinds a save can accept for [method]. */
    private fun supported(method: ConnectionMethod?): Set<ConnectionKind> = when (method) {
        null -> AUTO_SUPPORTED
        ConnectionMethod.OPDS -> setOf(ConnectionKind.OPDS)
        ConnectionMethod.RSS -> setOf(ConnectionKind.RSS)
        ConnectionMethod.AUDIO_LINK -> setOf(ConnectionKind.RSS, ConnectionKind.AUDIO, ConnectionKind.WEB_PAGE)
        else -> emptySet()
    }

    private fun looksLikeAudioFile(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return AUDIO_EXTENSIONS.any { path.endsWith(it) }
    }

    private data class AbsProbeOutcome(
        val result: ProbeResult,
        val token: String?,
        val refreshToken: String?,
        val existingId: Long?,
    )

    private companion object {
        val AUDIO_EXTENSIONS = listOf(".mp3", ".m4a", ".m4b", ".aac", ".ogg", ".opus", ".flac", ".wav", ".mp4")

        /** Every kind "paste a link" can recognise; a web page is included so its feed links can be offered. */
        val AUTO_SUPPORTED: Set<ConnectionKind> = setOf(
            ConnectionKind.OPDS,
            ConnectionKind.RSS,
            ConnectionKind.AUDIO,
            ConnectionKind.WEB_PAGE,
        )
    }
}
