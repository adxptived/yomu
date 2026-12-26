package app.yomu.feature.catalog

import app.yomu.source.ConnectionKind
import app.yomu.source.ProbeResult
import java.net.URLDecoder

/** What the user wants to read. The first question of the wizard. */
enum class ConnectionContent { BOOKS, COMICS, AUDIO, FILES }

/**
 * How it gets into the app.
 *
 * [OPDS], [AUDIO_LINK] and [RSS] are saved by the wizard itself; the others are hand-offs to the screens that already
 * do the job (the extension list, the library's import sheet). A method that is not implemented yet says so instead of
 * looking like a connection that silently does nothing.
 */
enum class ConnectionMethod(val implemented: Boolean) {
    OPDS(true),
    AUDIOBOOKSHELF(true),
    AUDIO_LINK(true),
    RSS(true),
    EXTENSION(false),
    FILES(false),
    FOLDER(false),
}

/** Detected repository flavor when the user pastes an extension, JS plugin, or catalog pack repository link. */
enum class RepoLinkKind { TACHIYOMI, LNREADER, CATALOG_PACK }

/** Normalized repository link detected by [SourceConnectionFlow.detectRepoLink]. */
data class DetectedRepoLink(
    val kind: RepoLinkKind,
    val url: String,
)

/** Cross-screen handoff used when navigating to ExtensionsScreen from SourceConnectionScreen. */
internal object ExtensionRepoHandoff {
    @Volatile
    private var pending: DetectedRepoLink? = null

    fun set(url: String, isNovelPlugins: Boolean) {
        pending = DetectedRepoLink(
            kind = if (isNovelPlugins) RepoLinkKind.LNREADER else RepoLinkKind.TACHIYOMI,
            url = url,
        )
    }

    fun set(url: String, kind: RepoLinkKind) {
        pending = DetectedRepoLink(kind = kind, url = url)
    }

    fun consume(): DetectedRepoLink? {
        val current = pending
        pending = null
        return current
    }
}

/** Why the wizard could not finish. A failed check and a failed save are different causes with different advice. */
sealed interface ConnectionFailure {
    data class Check(val result: ProbeResult) : ConnectionFailure
    data class Save(val error: Throwable) : ConnectionFailure
}

/** One step of the wizard. */
sealed interface ConnectionStep {
    data object Content : ConnectionStep
    data object Method : ConnectionStep
    data class Address(val method: ConnectionMethod?) : ConnectionStep
    data class Probing(val address: String) : ConnectionStep
    data class Preview(val result: ProbeResult.Recognised) : ConnectionStep
    data object Saving : ConnectionStep
    data object Done : ConnectionStep
    data class Failed(val reason: ConnectionFailure) : ConnectionStep

    /** Files are being imported through the library's own import service. */
    data object Importing : ConnectionStep

    /** The import report: added, already in the library, failed. */
    data class Imported(val added: Int, val duplicates: Int, val failed: Int) : ConnectionStep

    /** The chosen method is a hand-off: the screen offers the existing flow instead of a form. */
    data class HandOff(val method: ConnectionMethod) : ConnectionStep

    /** A pasted link points to a Tachiyomi extension store, LNReader novel plugin repo, or catalog pack repo. */
    data class ExtensionRepo(
        val url: String,
        val isNovelPlugins: Boolean,
        val kind: RepoLinkKind = if (isNovelPlugins) RepoLinkKind.LNREADER else RepoLinkKind.TACHIYOMI,
    ) : ConnectionStep

    /** A local folder was connected as the browsable Local catalog source. */
    data class LocalConfigured(val folderName: String) : ConnectionStep
}

/**
 * The wizard's state. It holds no Android types, so every transition is a unit test; the password stays in this object
 * only for the length of the flow and is never written to the saved state.
 */
data class SourceConnectionState(
    val step: ConnectionStep = ConnectionStep.Content,
    val content: ConnectionContent? = null,
    val method: ConnectionMethod? = null,
    /** The method chosen before probing; Back from preview/failure restores it so audio/auto flows stay open. */
    val chosenMethod: ConnectionMethod? = null,
    val address: String = "",
    val preparing: Boolean = false,
    val loginAddress: String? = null,
    val username: String = "",
    val password: String = "",
    val apiKey: String = "",
    /** Transient JWT returned by Audiobookshelf login/authorize; never written to saved state. */
    val absToken: String? = null,
    val absRefreshToken: String? = null,
    /** The address whose preview is shown; saving repeats exactly this one. */
    val checkedAddress: String = "",
    val checkedTitle: String? = null,
    val existingCatalog: Long? = null,
    /** The document the address answered with; kept so Back from a save returns to its preview. */
    val checked: ProbeResult.Recognised? = null,
    val saveError: ConnectionFailure? = null,
) {
    val loginEnabled: Boolean
        get() = (method == ConnectionMethod.OPDS || method == ConnectionMethod.AUDIOBOOKSHELF) &&
            (method == ConnectionMethod.AUDIOBOOKSHELF || (loginAddress != null && loginAddress == address))

    private fun allowsLogin(url: String): Boolean =
        loginEnabled && (username.isNotBlank() || apiKey.isNotBlank()) &&
            (method == ConnectionMethod.AUDIOBOOKSHELF || url == (webAddress(address) ?: address.trim()))

    fun loginFor(url: String) = takeIf { allowsLogin(url) }

    fun normalized(url: String): SourceConnectionState {
        val form = if (allowsLogin(url) || (loginEnabled && (username.isNotBlank() || apiKey.isNotBlank()) && sameOrigin(address, url))) {
            copy(loginAddress = url)
        } else {
            withoutLogin()
        }
        return form.copy(address = url, checkedAddress = url)
    }

    private fun sameOrigin(a: String, b: String): Boolean {
        val left = (webAddress(a) ?: a.trim())
        val right = (webAddress(b) ?: b.trim())
        return left.substringBefore("://").equals(right.substringBefore("://"), ignoreCase = true) &&
            left.substringAfter("://").substringBefore('/').equals(right.substringAfter("://").substringBefore('/'), ignoreCase = true)
    }

    fun withoutLogin() = copy(loginAddress = null, username = "", password = "", apiKey = "", absToken = null, absRefreshToken = null)

    override fun toString() = "SourceConnectionState(method=$method)"
}

/**
 * The transitions of the wizard.
 *
 * Back never saves a half-working source: it returns to the previous question, and from the first question closes the
 * wizard.
 */
object SourceConnectionFlow {
    val initial = SourceConnectionState()

    fun chooseContent(state: SourceConnectionState, content: ConnectionContent): SourceConnectionState =
        state.withoutLogin().copy(step = ConnectionStep.Method, content = content, method = null, chosenMethod = null)

    fun chooseMethod(state: SourceConnectionState, method: ConnectionMethod): SourceConnectionState = state.withoutLogin().copy(
        step = if (method.implemented) ConnectionStep.Address(method) else ConnectionStep.HandOff(method),
        method = method,
        chosenMethod = method,
        saveError = null,
    )

    fun setLogin(state: SourceConnectionState, enabled: Boolean): SourceConnectionState =
        if (enabled && (state.method == ConnectionMethod.OPDS || state.method == ConnectionMethod.AUDIOBOOKSHELF)) state.copy(loginAddress = state.address)
        else state.withoutLogin()

    fun editAddress(
        state: SourceConnectionState,
        address: String = state.address,
        username: String = state.username,
        password: String = state.password,
        apiKey: String = state.apiKey,
    ): SourceConnectionState = if (state.method == ConnectionMethod.AUDIOBOOKSHELF) {
        val changedUrl = state.address != address
        state.copy(
            address = address,
            loginAddress = address,
            username = username,
            password = password,
            apiKey = apiKey,
            absToken = if (changedUrl) null else state.absToken,
            absRefreshToken = if (changedUrl) null else state.absRefreshToken,
            saveError = null,
        )
    } else if (state.loginEnabled && state.address == address) {
        state.copy(username = username, password = password, apiKey = apiKey, saveError = null)
    } else {
        state.withoutLogin().copy(address = address, saveError = null)
    }

    /**
     * The address is checked only when it can be: a blank field or a non-http address never reaches the network. The
     * caller starts the request when this returns [ConnectionStep.Probing].
     */
    fun startCheck(state: SourceConnectionState): SourceConnectionState {
        val address = state.address.trim()
        if (address.isEmpty()) {
            return state.copy(
                step = ConnectionStep.Failed(ConnectionFailure.Check(ProbeResult.InvalidUrl("empty"))),
                checkedAddress = "",
            )
        }
        return state.copy(step = ConnectionStep.Probing(address), checkedAddress = address)
    }

    /**
     * "Paste a link" on the first screen: the type is not chosen by the reader, so the method stays open until the
     * document itself says what it is. The caller probes with every supported kind.
     */
    fun startPastedLink(state: SourceConnectionState, address: String): SourceConnectionState = state.withoutLogin().copy(
        address = address.trim(),
        method = null,
        chosenMethod = null,
        content = null,
        step = ConnectionStep.Probing(address.trim()),
        checkedAddress = address.trim(),
        checked = null,
        saveError = null,
    ).let {
        if (it.checkedAddress.isEmpty()) {
            it.copy(step = ConnectionStep.Failed(ConnectionFailure.Check(ProbeResult.InvalidUrl("empty"))))
        } else {
            it
        }
    }

    /**
     * The result of a check started without a chosen method: the recognised document selects the method, so the save
     * step writes the right kind of connection.
     */
    fun detected(state: SourceConnectionState, result: ProbeResult): SourceConnectionState {
        val next = if (result is ProbeResult.Recognised) {
            val resolvedMethod = when {
                state.method == null -> result.kind.method()
                state.method == ConnectionMethod.AUDIO_LINK && result.kind == ConnectionKind.RSS -> ConnectionMethod.RSS
                else -> state.method
            }
            state.copy(method = resolvedMethod)
        } else {
            state
        }
        return checked(next, result)
    }

    /** The result of the check: only a recognised document goes on to the preview. */
    fun checked(state: SourceConnectionState, result: ProbeResult): SourceConnectionState = when (result) {
        is ProbeResult.Recognised -> state.copy(
            step = ConnectionStep.Preview(result),
            checkedTitle = result.title,
            checked = result,
            saveError = null,
        )
        else -> state.copy(step = ConnectionStep.Failed(ConnectionFailure.Check(result)), checked = null)
    }

    fun extensionRepoDetected(
        state: SourceConnectionState,
        url: String,
        isNovelPlugins: Boolean,
        kind: RepoLinkKind = if (isNovelPlugins) RepoLinkKind.LNREADER else RepoLinkKind.TACHIYOMI,
    ): SourceConnectionState = state.copy(
        step = ConnectionStep.ExtensionRepo(url = url, isNovelPlugins = isNovelPlugins, kind = kind),
        checkedAddress = url,
        saveError = null,
    )

    fun localConfigured(
        state: SourceConnectionState,
        folderName: String,
    ): SourceConnectionState = state.copy(
        step = ConnectionStep.LocalConfigured(folderName),
        saveError = null,
    )

    fun startSave(state: SourceConnectionState): SourceConnectionState? = when {
        state.step !is ConnectionStep.Preview -> null
        state.checkedAddress.isBlank() -> null
        // A web page is a source of candidates, not a connection: one of its feeds has to be checked first.
        state.method == null -> null
        state.checked?.kind == ConnectionKind.WEB_PAGE -> null
        else -> state.copy(step = ConnectionStep.Saving, saveError = null)
    }

    fun saved(state: SourceConnectionState): SourceConnectionState = state.withoutLogin().copy(step = ConnectionStep.Done)

    /** A picked file set or folder starts importing; the report replaces the step when it finishes. */
    fun importing(state: SourceConnectionState): SourceConnectionState = state.copy(step = ConnectionStep.Importing)

    /** The import report: the same numbers the library's import shows. */
    fun imported(state: SourceConnectionState, outcomes: List<app.yomu.data.library.ImportOutcome>): SourceConnectionState =
        state.copy(
            step = ConnectionStep.Imported(
                added = outcomes.count { it is app.yomu.data.library.ImportOutcome.Added },
                duplicates = outcomes.count { it is app.yomu.data.library.ImportOutcome.Duplicate },
                failed = outcomes.count { it is app.yomu.data.library.ImportOutcome.Failed },
            ),
        )

    /** A save that failed after the check (the source disappeared, the database refused): the address can be checked again. */
    fun saveFailed(state: SourceConnectionState, error: Throwable): SourceConnectionState = state.copy(
        step = ConnectionStep.Failed(ConnectionFailure.Save(error)),
        saveError = ConnectionFailure.Save(error),
    )

    /**
     * One step back. A failure returns to the address it failed on; a preview returns to the address too, so the user
     * can correct it without starting over.
     */
    fun back(state: SourceConnectionState): SourceConnectionState = when (state.step) {
        ConnectionStep.Content -> state
        ConnectionStep.Method -> state.copy(step = ConnectionStep.Content, content = null)
        // A link pasted on the first screen never chose a content type: Back returns to that screen instead of an
        // empty method list.
        is ConnectionStep.Address -> if (state.content == null) {
            state.withoutLogin().copy(step = ConnectionStep.Content, method = null, chosenMethod = null)
        } else {
            state.withoutLogin().copy(step = ConnectionStep.Method, method = null, chosenMethod = null)
        }
        is ConnectionStep.HandOff -> if (state.content == null) {
            state.withoutLogin().copy(step = ConnectionStep.Content, method = null, chosenMethod = null)
        } else {
            state.withoutLogin().copy(step = ConnectionStep.Method, method = null, chosenMethod = null)
        }
        is ConnectionStep.ExtensionRepo -> state.withoutLogin().copy(step = ConnectionStep.Content, method = null, chosenMethod = null)
        is ConnectionStep.LocalConfigured -> state.copy(step = ConnectionStep.HandOff(ConnectionMethod.FOLDER))
        is ConnectionStep.Probing, is ConnectionStep.Preview, is ConnectionStep.Failed -> {
            val addressMethod = state.chosenMethod ?: state.method.takeIf { state.content != null }
            state.copy(step = ConnectionStep.Address(addressMethod), method = addressMethod)
        }
        ConnectionStep.Saving -> state.checked?.let { state.copy(step = ConnectionStep.Preview(it)) } ?: state
        ConnectionStep.Importing, is ConnectionStep.Imported -> if (state.content == null && state.method == null) {
            state.copy(step = ConnectionStep.Content)
        } else {
            state.copy(step = ConnectionStep.HandOff(state.method ?: ConnectionMethod.FILES))
        }
        ConnectionStep.Done -> state
    }

    /** The default name of a saved connection: the document's own title, otherwise the host of the address. */
    fun suggestedName(state: SourceConnectionState): String =
        state.checkedTitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: state.checkedAddress.substringAfter("://", state.checkedAddress).substringBefore('/').takeIf { it.isNotBlank() }
            ?: state.checkedAddress

    /** What the first step offers for [content]. */
    fun methodsFor(content: ConnectionContent?): List<ConnectionMethod> = when (content) {
        ConnectionContent.BOOKS -> listOf(ConnectionMethod.OPDS, ConnectionMethod.FILES, ConnectionMethod.FOLDER)
        ConnectionContent.COMICS -> listOf(ConnectionMethod.OPDS, ConnectionMethod.EXTENSION, ConnectionMethod.FILES, ConnectionMethod.FOLDER)
        ConnectionContent.AUDIO -> listOf(ConnectionMethod.AUDIO_LINK, ConnectionMethod.RSS)
        ConnectionContent.FILES -> listOf(ConnectionMethod.FILES, ConnectionMethod.FOLDER)
        null -> emptyList()
    }

    /** The content a saved connection serves, for the preview line. */
    fun kindLabel(method: ConnectionMethod?): ConnectionKind? = when (method) {
        ConnectionMethod.OPDS -> ConnectionKind.OPDS
        ConnectionMethod.AUDIOBOOKSHELF -> ConnectionKind.AUDIOBOOKSHELF
        ConnectionMethod.AUDIO_LINK -> ConnectionKind.AUDIO
        ConnectionMethod.RSS -> ConnectionKind.RSS
        else -> null
    }

    /** Detects whether [raw] is a Tachiyomi/Mihon extension repo link or an LNReader plugin repository URL. */
    fun detectRepoLink(raw: String): DetectedRepoLink? {
        val compact = raw.trim().replace(Regex("""\s+"""), "")
        if (compact.isEmpty()) return null
        REPO_DEEP_LINK.find(compact)?.let { match ->
            val decoded = runCatching { URLDecoder.decode(match.groupValues[1], "UTF-8") }.getOrDefault(match.groupValues[1])
            val kind = if (decoded.lowercase().contains("plugins.min.json")) RepoLinkKind.LNREADER else RepoLinkKind.TACHIYOMI
            return DetectedRepoLink(kind, decoded)
        }
        val normalized = normalizeHttpUrl(compact) ?: return null
        val path = normalized.substringBefore('?').substringBefore('#').removeSuffix("/").lowercase()
        val host = normalized.substringAfter("://").substringBefore('/').substringBefore(':').lowercase()
        if (!host.contains('.') && !host.equals("localhost", ignoreCase = true)) return null
        return when {
            path.endsWith("/catalog-pack.json") || path.endsWith("/catalog-pack.min.json") || path.endsWith("/catalogs.json") ->
                DetectedRepoLink(RepoLinkKind.CATALOG_PACK, normalized)
            path.endsWith("/plugins.min.json") || path.endsWith("/plugins.json") ->
                DetectedRepoLink(RepoLinkKind.LNREADER, normalized)
            path.endsWith("/index.min.json") || path.endsWith("/index.json") || path.endsWith("/repo.json") ->
                DetectedRepoLink(RepoLinkKind.TACHIYOMI, normalized)
            (host == "raw.githubusercontent.com" || host == "github.com") && path.endsWith("/repo") ->
                DetectedRepoLink(RepoLinkKind.TACHIYOMI, normalized)
            else -> null
        }
    }

    private fun normalizeHttpUrl(raw: String): String? {
        val scheme = raw.substringBefore("://", "")
        if (scheme.isNotEmpty() && raw.contains("://")) {
            val lower = scheme.lowercase()
            return if (lower == "http" || lower == "https") lower + raw.substring(scheme.length) else null
        }
        return "https://" + raw.removePrefix("//")
    }

    private val REPO_DEEP_LINK = Regex("""^(?:tachiyomi|mihon)://[^?]*\?(?:.*&)?url=([^&#]+)""", RegexOption.IGNORE_CASE)
}

/** The wizard method a recognised document is saved with; a web page has no method until a candidate is checked. */
internal fun ConnectionKind.method(): ConnectionMethod? = when (this) {
    ConnectionKind.OPDS -> ConnectionMethod.OPDS
    ConnectionKind.AUDIOBOOKSHELF -> ConnectionMethod.AUDIOBOOKSHELF
    ConnectionKind.RSS -> ConnectionMethod.RSS
    ConnectionKind.AUDIO -> ConnectionMethod.AUDIO_LINK
    else -> null
}
