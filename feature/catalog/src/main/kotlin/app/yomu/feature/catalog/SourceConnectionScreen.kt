package app.yomu.feature.catalog

import app.yomu.core.ui.components.VisibilitySlashIcon
import app.yomu.core.ui.components.ExpandVisibility
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuTextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalNavBarInset
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSectionHeader
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassIndication
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.audio.YouTubeClient
import app.yomu.source.ConnectionKind
import app.yomu.source.LinkCandidate
import app.yomu.source.ProbeResult
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * Link-first smart add hub for adding OPDS catalogs, YouTube/audio/podcast links, extension & novel plugin
 * repositories, or local folders.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceConnectionScreen(
    viewModel: SourceConnectionViewModel,
    onBack: () -> Unit,
    onOpenExtensions: () -> Unit,
    /** Opens the built-in WebView (sharing cookies with OkHttp) for Cloudflare / browser challenges. */
    onOpenBrowser: (String) -> Unit = {},
    /** A link shared to Yomu: the hub opens with the field filled and auto-detection running. */
    onAddRepository: () -> Unit = onOpenExtensions,
    initialLink: String? = null,
    onLinkConsumed: (String) -> Unit = {},
    /** The saved result: a catalogue or the book that was just added. The default simply closes the wizard. */
    onSaved: (SourceConnectionEvent.Saved) -> Unit = { onBack() },
    /** Optional deep hand-off when a pasted link points to an extension or LNReader plugin repository. */
    onOpenExtensionsRepo: (String) -> Unit = { _ -> onOpenExtensions() },
    direct: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var showPassword by remember(state.loginAddress, state.step) { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var catalogName by rememberSaveable(state.checkedAddress) { mutableStateOf("") }
    val back = {
        when {
            state.preparing -> viewModel.cancelPreparation()
            direct && state.step is ConnectionStep.Address -> onBack()
            state.step is ConnectionStep.Content || state.step is ConnectionStep.Done ||
                state.step == ConnectionStep.Saving || state.step == ConnectionStep.Importing -> onBack()
            else -> viewModel.back()
        }
    }
    val saving = state.step is ConnectionStep.Saving || state.step is ConnectionStep.Importing
    BackHandler(enabled = state.step !is ConnectionStep.Content) { back() }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.importFiles(uris)
    }
    val libraryFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::importFolder)
    }
    val localCatalogPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::configureLocalCatalog)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is SourceConnectionEvent.Saved -> onSaved(event)
                is SourceConnectionEvent.OpenExtensionRepo -> onOpenExtensionsRepo(event.url)
            }
        }
    }
    val incoming = initialLink?.takeIf { it.isNotBlank() }
    if (incoming != null && !saving) {
        val accept = {
            pasted = incoming.trim()
            viewModel.checkLink(pasted)
            onLinkConsumed(incoming)
        }
        val dismiss = { onLinkConsumed(incoming) }
        when {
            state.step is ConnectionStep.Content && pasted.isBlank() -> LaunchedEffect(incoming) { accept() }
            incoming.trim() == state.address.trim() -> LaunchedEffect(incoming) { dismiss() }
            else -> YomuDialog(
                onDismissRequest = dismiss,
                title = { Text(stringResource(R.string.connection_replace_link)) },
                text = { Text(incoming, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                confirmButton = {
                    YomuTextButton(onClick = accept) { Text(stringResource(R.string.connection_paste_button)) }
                },
                dismissButton = { YomuTextButton(onClick = dismiss) { Text(stringResource(CoreR.string.cancel)) } },
            )
        }
    }

    var viewOpen by remember { mutableStateOf(false) }
    var guideOpen by rememberSaveable { mutableStateOf(false) }
    SourceViewHost(3, viewOpen, { viewOpen = false }) {
        val topBarBackdrop = rememberHazeState()
        Scaffold(
            contentWindowInsets = topLevelContentInsets(),
            topBar = {
                GlassTopBarBackground(topBarBackdrop) {
                    TopAppBar(
                        colors = glassTopBarColors(),
                        title = { TopBarTitle(stringResource(R.string.connection_title)) },
                        actions = {
                            GlassIconButton(onClick = { guideOpen = true }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.HelpOutline,
                                    stringResource(R.string.sources_guide_title),
                                )
                            }
                            YomuTextButton(onClick = { viewOpen = true }) { Text(stringResource(R.string.source_view)) }
                        },
                        navigationIcon = {
                            GlassIconButton(onClick = back) {
                                Icon(ActionIcons.Back, stringResource(CoreR.string.back))
                            }
                        },
                    )
                }
            },
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
                    .hazeSource(topBarBackdrop).verticalScroll(rememberScrollState())
                    .padding(start = Dimens.l, end = Dimens.l, top = Dimens.l, bottom = Dimens.l + LocalNavBarInset.current),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                when (val step = state.step) {
                    ConnectionStep.Content -> LinkFirstLanding(
                        link = pasted,
                        onLinkChange = { pasted = it },
                        onPasteClipboard = {
                            readClipboardText(context)?.trim()?.takeIf { it.isNotEmpty() }?.let { clip ->
                                pasted = clip
                            }
                        },
                        onSubmitLink = {
                            focusManager.clearFocus()
                            viewModel.checkLink(pasted)
                        },
                        onOpenExtensions = onOpenExtensions,
                        onAddRepository = onAddRepository,
                        onOpenOpds = { viewModel.chooseMethod(ConnectionMethod.OPDS) },
                        onOpenAudiobookshelf = { viewModel.chooseMethod(ConnectionMethod.AUDIOBOOKSHELF) },
                        onOpenAudio = { viewModel.chooseMethod(ConnectionMethod.AUDIO_LINK) },
                        onOpenLocalFolder = { viewModel.chooseMethod(ConnectionMethod.FOLDER) },
                    )

                    ConnectionStep.Method -> {
                        Text(stringResource(R.string.connection_how), style = MaterialTheme.typography.titleLarge)
                        SourceConnectionFlow.methodsFor(state.content).forEach { method ->
                            ChoiceCard(method.title(), method.hint(), method.icon()) { viewModel.chooseMethod(method) }
                        }
                    }

                    is ConnectionStep.Address -> AddressStep(
                        state = state,
                        signedIn = state.loginEnabled,
                        showPassword = showPassword,
                        onToggleSignIn = {
                            viewModel.setLogin(!state.loginEnabled)
                        },
                        onTogglePassword = { showPassword = !showPassword },
                        onAddress = { a, u, p -> viewModel.editAddress(address = a, username = u, password = p) },
                        onApiKey = { key -> viewModel.editAddress(apiKey = key) },
                        onPasteClipboard = {
                            readClipboardText(context)?.trim()?.takeIf { it.isNotEmpty() }?.let { clip ->
                                viewModel.editAddress(address = clip)
                            }
                        },
                        onCheck = {
                            focusManager.clearFocus()
                            viewModel.check()
                        },
                    )

                    is ConnectionStep.Probing -> {
                        Busy(stringResource(R.string.connection_checking), step.address)
                        YomuTextButton(onClick = viewModel::back, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(CoreR.string.cancel))
                        }
                    }

                    is ConnectionStep.ExtensionRepo -> ExtensionRepoDetectedStep(
                        url = step.url,
                        kind = step.kind,
                        onOpenExtensions = {
                            ExtensionRepoHandoff.set(step.url, step.kind)
                            onOpenExtensionsRepo(step.url)
                        },
                        onBack = viewModel::back,
                    )

                    is ConnectionStep.LocalConfigured -> {
                        YomuCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                                    Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(step.folderName, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            stringResource(R.string.connection_local_catalog_done),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                GlassButton(
                                    accent = true,
                                    onClick = onBack,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
                                ) {
                                    Text(stringResource(CoreR.string.done))
                                }
                            }
                        }
                    }

                    is ConnectionStep.Preview -> {
                        val isCatalog = step.result.kind == ConnectionKind.OPDS || step.result.kind == ConnectionKind.AUDIOBOOKSHELF
                        val isFeed = step.result.kind == ConnectionKind.RSS
                        val isYouTube = step.result.kind == ConnectionKind.AUDIO &&
                            YouTubeClient.parseUrl(state.checkedAddress) != null
                        Text(stringResource(R.string.connection_preview_title), style = MaterialTheme.typography.titleLarge)
                        YomuCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(Dimens.s))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            state.checkedTitle?.takeIf { it.isNotBlank() } ?: SourceConnectionFlow.suggestedName(state),
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            when {
                                                isYouTube -> stringResource(R.string.connection_kind_youtube)
                                                step.result.kind == ConnectionKind.OPDS -> stringResource(R.string.connection_kind_opds)
                                                step.result.kind == ConnectionKind.AUDIOBOOKSHELF -> stringResource(R.string.connection_kind_audiobookshelf)
                                                step.result.kind == ConnectionKind.RSS -> stringResource(R.string.connection_kind_rss)
                                                step.result.kind == ConnectionKind.AUDIO -> stringResource(R.string.connection_kind_audio)
                                                else -> stringResource(R.string.connection_kind_page)
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (step.result.sampleItems > 0) {
                                            Text(
                                                pluralStringResource(
                                                    if (isFeed) R.plurals.connection_audio_samples else R.plurals.connection_samples,
                                                    step.result.sampleItems,
                                                    step.result.sampleItems,
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            state.checkedAddress,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        if (step.result.kind == ConnectionKind.WEB_PAGE) {
                            val links = step.result.candidates
                            if (links.isEmpty()) {
                                Text(stringResource(R.string.connection_page_none), style = MaterialTheme.typography.bodyMedium)
                            } else {
                                Text(stringResource(R.string.connection_page_links), style = MaterialTheme.typography.titleSmall)
                                links.forEach { candidate -> CandidateCard(candidate) { viewModel.checkLink(candidate.url) } }
                                Text(
                                    stringResource(R.string.connection_page_choose),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            YomuTextButton(onClick = viewModel::useAsAudioLink, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.connection_use_audio))
                            }
                        } else {
                            if (isCatalog && state.existingCatalog == null) {
                                GlassTextField(
                                    value = catalogName,
                                    onValueChange = { catalogName = it },
                                    label = { Text(stringResource(R.string.connection_catalog_name)) },
                                    placeholder = { Text(SourceConnectionFlow.suggestedName(state)) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if ((isCatalog && state.existingCatalog == null) || isFeed) {
                                Text(
                                    stringResource(if (isFeed) R.string.connection_feed_preview_note else R.string.connection_preview_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            GlassButton(
                                onClick = { viewModel.save(catalogName) },
                                accent = true,
                                modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
                            ) {
                                Text(stringResource(when {
                                    isCatalog && state.existingCatalog != null -> R.string.connection_open_existing
                                    isCatalog -> R.string.connection_add_catalog
                                    isFeed -> R.string.connection_subscribe
                                    else -> R.string.connection_add_audio
                                }))
                            }
                        }
                    }

                    ConnectionStep.Saving -> Busy(stringResource(R.string.connection_saving), stringResource(R.string.connection_background))

                    is ConnectionStep.Failed -> {
                        val cause = (step.reason as? ConnectionFailure.Check)?.result
                        val action = when (cause) {
                            ProbeResult.NoAudioEpisodes -> FailureAction.ADDRESS
                            is ProbeResult.NeedsAuth -> FailureAction.LOGIN
                            is ProbeResult.NetworkError -> FailureAction.RETRY
                            is ProbeResult.HttpFailure -> if (cause.status in setOf(403, 404, 410)) FailureAction.ADDRESS else FailureAction.RETRY
                            is ProbeResult.TransportFailure -> {
                                if (cause.issue == ProbeResult.TransportIssue.REDIRECT) FailureAction.ADDRESS else FailureAction.RETRY
                            }
                            is ProbeResult.NeedsBrowser -> FailureAction.BROWSER
                            is ProbeResult.Unsupported -> if (cause.detected == ConnectionKind.WEB_PAGE) FailureAction.CATALOG else FailureAction.RETRY
                            is ProbeResult.InvalidUrl -> FailureAction.ADDRESS
                            else -> FailureAction.RETRY
                        }
                        Text(stringResource(R.string.connection_failed), style = MaterialTheme.typography.titleLarge)
                        Text(failureText(step, context), style = MaterialTheme.typography.bodyMedium)
                        GlassButton(
                            accent = true,
                            onClick = {
                                when (action) {
                                    FailureAction.LOGIN -> {
                                        viewModel.chooseMethod(ConnectionMethod.OPDS)
                                        viewModel.setLogin(true)
                                    }
                                    FailureAction.ADDRESS, FailureAction.CATALOG -> viewModel.back()
                                    FailureAction.RETRY -> viewModel.retry()
                                    FailureAction.BROWSER -> {
                                        val target = state.checkedAddress.ifBlank { state.address }
                                        if (target.isNotBlank()) onOpenBrowser(target)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
                        ) {
                            Text(stringResource(action.label))
                        }
                        if (action != FailureAction.ADDRESS && action != FailureAction.CATALOG && action != FailureAction.LOGIN) {
                            YomuTextButton(onClick = viewModel::back, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.connection_action_address))
                            }
                        }
                    }

                    ConnectionStep.Done -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.width(Dimens.m))
                            Text(stringResource(R.string.connection_done_title), style = MaterialTheme.typography.titleLarge)
                        }
                        Text(stringResource(R.string.connection_done_text, SourceConnectionFlow.suggestedName(state)))
                        GlassButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch)) {
                            Text(stringResource(CoreR.string.done))
                        }
                    }

                    is ConnectionStep.HandOff -> HandOffStep(
                        method = step.method,
                        onOpenExtensions = onOpenExtensions,
                        onImportFiles = { filePicker.launch(arrayOf("*/*")) },
                        onConfigureCatalogFolder = { localCatalogPicker.launch(null) },
                        onImportFolder = { libraryFolderPicker.launch(null) },
                        onUseAudioLink = { viewModel.chooseMethod(ConnectionMethod.AUDIO_LINK) },
                        onBack = viewModel::back,
                    )

                    ConnectionStep.Importing -> if (state.preparing) {
                        Busy(stringResource(R.string.connection_importing), stringResource(R.string.connection_importing_hint))
                        YomuTextButton(onClick = viewModel::cancelPreparation) { Text(stringResource(CoreR.string.cancel)) }
                    } else {
                        Busy(stringResource(R.string.connection_importing), stringResource(R.string.connection_background))
                    }

                    is ConnectionStep.Imported -> {
                        Text(stringResource(R.string.connection_imported_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.connection_imported_text, step.added, step.duplicates, step.failed),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        GlassButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch)) {
                            Text(stringResource(CoreR.string.done))
                        }
                        YomuTextButton(onClick = viewModel::back, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.connection_import_more))
                        }
                    }
                }
            }
        }
    }
    if (guideOpen) {
        SourcesGuideSheet(
            onDismiss = { guideOpen = false },
            onPickFolder = { viewModel.chooseMethod(ConnectionMethod.FOLDER) },
            onOpenOpds = { viewModel.chooseMethod(ConnectionMethod.OPDS) },
            onOpenAudiobookshelf = { viewModel.chooseMethod(ConnectionMethod.AUDIOBOOKSHELF) },
            onOpenAudio = { viewModel.chooseMethod(ConnectionMethod.AUDIO_LINK) },
            onOpenRepositories = onAddRepository,
            onOpenAvailable = onOpenExtensions,
        )
    }
}

@Composable
internal fun InlineFieldIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = glassIndication(),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (icon == Icons.Default.Visibility || icon == Icons.Default.VisibilityOff) {
            VisibilitySlashIcon(
                hidden = icon == Icons.Default.VisibilityOff,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        } else Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun SourceLinkField(
    link: String,
    onLinkChange: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onSubmitLink: () -> Unit,
    method: ConnectionMethod? = null,
    typeSelector: (@Composable () -> Unit)? = null,
    repository: Boolean = false,
    onPickFolder: (() -> Unit)? = null,
    onOpenGuide: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (typeSelector == null) Dimens.m else Dimens.s),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    modifier = Modifier.weight(1f).padding(end = Dimens.xs),
                    text = stringResource(when (method) {
                        ConnectionMethod.OPDS -> R.string.connection_method_opds
                        ConnectionMethod.AUDIO_LINK -> R.string.connection_method_audio
                        else -> if (repository) R.string.ext_repo_url else R.string.source_link
                    }),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                )
                if (onOpenGuide != null) {
                    val guideInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = guideInteraction,
                                indication = glassIndication(),
                                role = Role.Button,
                                onClick = onOpenGuide,
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(R.string.sources_guide_chip),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                GlassTextField(
                    value = link,
                    onValueChange = onLinkChange,
                    placeholder = { Text(stringResource(if (repository) R.string.ext_repo_url_hint else R.string.connection_hero_placeholder)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onDone = { if (link.isNotBlank()) onSubmitLink() }),
                    trailingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (link.isNotEmpty()) {
                                InlineFieldIconButton(
                                    onClick = { onLinkChange("") },
                                    contentDescription = stringResource(CoreR.string.clear),
                                    icon = ActionIcons.Close,
                                )
                            }
                            if (link.isEmpty() || onPickFolder == null) {
                                InlineFieldIconButton(
                                    onClick = onPasteClipboard,
                                    contentDescription = stringResource(R.string.ext_repo_paste),
                                    icon = Icons.Default.ContentPaste,
                                )
                            }
                            if (onPickFolder != null && link.isBlank() && method == null) {
                                InlineFieldIconButton(
                                    onClick = onPickFolder,
                                    contentDescription = stringResource(R.string.connection_pick_folder),
                                    icon = Icons.Default.FolderOpen,
                                )
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                if (onPickFolder != null && (link.isNotBlank() || method != null)) {
                    GlassIconButton(onClick = onSubmitLink) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            stringResource(when {
                                repository -> R.string.ext_repo_check
                                link.isBlank() -> R.string.title_continue
                                else -> R.string.connection_connect
                            }),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        ExpandVisibility(repository && method == null && link.isNotBlank()) {
            Text(
                stringResource(R.string.source_repo),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = Dimens.m),
            )
        }
        typeSelector?.invoke()
        if (onPickFolder == null && !repository && (link.isNotBlank() || method != null)) GlassButton(
            accent = true,
            onClick = onSubmitLink,
            enabled = link.isNotBlank() || method != null,
            modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
        ) {
            Icon(Icons.Default.Link, null, Modifier.size(18.dp))
            Text(stringResource(if (link.isBlank()) R.string.title_continue else R.string.connection_connect), Modifier.padding(start = Dimens.s))
        }
    }
}

@Composable
private fun LinkFirstLanding(
    link: String,
    onLinkChange: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onSubmitLink: () -> Unit,
    onOpenExtensions: () -> Unit,
    onAddRepository: () -> Unit,
    onOpenOpds: () -> Unit,
    onOpenAudiobookshelf: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenLocalFolder: () -> Unit,
) {
    SourceLinkField(link, onLinkChange, onPasteClipboard, onSubmitLink)

    YomuSectionHeader(
        title = stringResource(R.string.connection_quick_choices),
        modifier = Modifier.padding(top = Dimens.xs),
    )

    val actions = listOf(onOpenExtensions, onAddRepository, onOpenOpds, onOpenAudio, onOpenLocalFolder)
    val hints = listOf(
        R.string.connection_card_extensions_hint, R.string.source_repo_hint, R.string.connection_card_opds_hint,
        R.string.connection_card_audio_hint, R.string.connection_card_local_hint,
    )
    val icons = listOf(Icons.Default.Extension, Icons.Default.Link, Icons.AutoMirrored.Filled.MenuBook,
        Icons.Default.Headphones, Icons.Default.FolderOpen)
    LocalShortcutOrder.current.forEach { id ->
        ChoiceCard(stringResource(shortcutLabels[id]), stringResource(hints[id]), icons[id], actions[id])
    }
    ChoiceCard(
        title = stringResource(R.string.connection_card_abs_title),
        hint = stringResource(R.string.connection_card_abs_hint),
        icon = Icons.Default.Storage,
        onClick = onOpenAudiobookshelf,
    )
}

@Composable
private fun ExtensionRepoDetectedStep(
    url: String,
    kind: RepoLinkKind,
    onOpenExtensions: () -> Unit,
    onBack: () -> Unit,
) {
    YomuCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                Icon(
                    imageVector = when (kind) {
                        RepoLinkKind.LNREADER -> Icons.AutoMirrored.Filled.MenuBook
                        RepoLinkKind.CATALOG_PACK -> Icons.Default.Storage
                        RepoLinkKind.TACHIYOMI -> Icons.Default.Extension
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xxs)) {
                    Text(
                        text = stringResource(
                            when (kind) {
                                RepoLinkKind.LNREADER -> R.string.connection_repo_detected_ln
                                RepoLinkKind.CATALOG_PACK -> R.string.ext_repo_section_packs
                                RepoLinkKind.TACHIYOMI -> R.string.connection_repo_detected_tachi
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = stringResource(R.string.connection_repo_detected_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            GlassButton(
                accent = true,
                onClick = onOpenExtensions,
                modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
            ) {
                Text(stringResource(R.string.connection_repo_open_extensions))
            }
            YomuTextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.connection_choose_another))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddressStep(
    state: SourceConnectionState,
    signedIn: Boolean,
    showPassword: Boolean,
    onToggleSignIn: () -> Unit,
    onTogglePassword: () -> Unit,
    onAddress: (String?, String?, String?) -> Unit,
    onApiKey: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onCheck: () -> Unit,
) {
    val method = state.method
    val auto = method == null
    val booking = method == ConnectionMethod.OPDS
    val abs = method == ConnectionMethod.AUDIOBOOKSHELF
    val feed = method == ConnectionMethod.RSS
    Text(
        stringResource(
            when {
                auto -> R.string.connection_paste_title
                booking -> R.string.connection_address_title
                abs -> R.string.connection_card_abs_title
                feed -> R.string.connection_feed_title
                else -> R.string.connection_audio_title
            },
        ),
        style = MaterialTheme.typography.titleLarge,
    )
    Text(
        stringResource(
            when {
                auto -> R.string.connection_paste_hint
                booking -> R.string.connection_help_opds
                abs -> R.string.connection_help_abs
                feed -> R.string.connection_help_feed
                else -> R.string.connection_audio_guide
            },
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    GlassTextField(
        state.address,
        { onAddress(it, null, null) },
        label = {
            Text(
                stringResource(
                    when {
                        auto -> R.string.connection_paste_label
                        abs -> R.string.connection_abs_url
                        booking -> R.string.opds_url
                        feed -> R.string.connection_feed_url
                        else -> R.string.connection_audio_url
                    },
                ),
            )
        },
        placeholder = {
            Text(
                stringResource(
                    when {
                        abs -> R.string.connection_abs_placeholder
                        auto || booking -> R.string.opds_url_placeholder
                        feed -> R.string.connection_feed_placeholder
                        else -> R.string.connection_audio_placeholder
                    },
                ),
            )
        },
        trailingIcon = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (state.address.isNotEmpty()) {
                    InlineFieldIconButton(
                        onClick = { onAddress("", null, null) },
                        contentDescription = stringResource(CoreR.string.clear),
                        icon = ActionIcons.Close,
                    )
                }
                InlineFieldIconButton(
                    onClick = onPasteClipboard,
                    contentDescription = stringResource(R.string.ext_repo_paste),
                    icon = Icons.Default.ContentPaste,
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { if (state.address.isNotBlank()) onCheck() }),
        modifier = Modifier.fillMaxWidth(),
    )
    if (booking || abs) {
        if (booking) YomuTextButton(onClick = onToggleSignIn) { Text(stringResource(R.string.connection_signin)) }
        if (signedIn || abs) {
            GlassTextField(
                state.username,
                { onAddress(null, it, null) },
                label = { Text(stringResource(R.string.opds_user)) },
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            GlassTextField(
                state.password,
                { onAddress(null, null, it) },
                label = { Text(stringResource(R.string.opds_password)) },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (state.address.isNotBlank()) onCheck() }),
                trailingIcon = {
                    InlineFieldIconButton(
                        onClick = onTogglePassword,
                        contentDescription = stringResource(if (showPassword) R.string.opds_hide_password else R.string.opds_show_password),
                        icon = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            GlassTextField(
                state.apiKey,
                onApiKey,
                label = { Text(stringResource(if (abs) R.string.connection_abs_token_label else R.string.opds_api_key)) },
                placeholder = { Text(stringResource(if (abs) R.string.connection_abs_token_hint else R.string.opds_api_key_hint)) },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (state.address.isNotBlank()) onCheck() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (booking) {
            Text(
                text = stringResource(R.string.opds_quick_templates),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OPDS_QUICK_TEMPLATES.forEach { (label, url) ->
                    YomuAssistChip(
                        onClick = { onAddress(url, null, null) },
                        label = { Text(label) },
                    )
                }
            }
        }
    }
    GlassButton(
        accent = true,
        onClick = onCheck,
        enabled = state.address.isNotBlank(),
        modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
    ) {
        Icon(ActionIcons.Search, null, Modifier.size(18.dp))
        Text(stringResource(R.string.connection_check), Modifier.padding(start = Dimens.s))
    }
}

@Composable
private fun HandOffStep(
    method: ConnectionMethod,
    onOpenExtensions: () -> Unit,
    onImportFiles: () -> Unit,
    onConfigureCatalogFolder: () -> Unit,
    onImportFolder: () -> Unit,
    onUseAudioLink: () -> Unit,
    onBack: () -> Unit,
) {
    if (method == ConnectionMethod.FOLDER) {
        Text(stringResource(R.string.connection_card_local_title), style = MaterialTheme.typography.titleLarge)
        YomuCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Text(stringResource(R.string.connection_local_catalog_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.connection_local_catalog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GlassButton(
                    accent = true,
                    onClick = onConfigureCatalogFolder,
                    modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
                ) {
                    Text(stringResource(R.string.connection_local_catalog_action))
                }
            }
        }
        YomuCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Text(stringResource(R.string.connection_local_library_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.connection_local_library_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    YomuSecondaryButton(
                        onClick = onImportFolder,
                        modifier = Modifier.weight(1f).heightIn(min = Dimens.touch),
                    ) {
                        Text(stringResource(R.string.connection_pick_folder))
                    }
                    YomuSecondaryButton(
                        onClick = onImportFiles,
                        modifier = Modifier.weight(1f).heightIn(min = Dimens.touch),
                    ) {
                        Text(stringResource(R.string.connection_pick_files))
                    }
                }
            }
        }
        YomuTextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.connection_choose_another)) }
        return
    }

    Text(method.title(), style = MaterialTheme.typography.titleLarge)
    Text(method.handOffText(), style = MaterialTheme.typography.bodyMedium)
    when (method) {
        ConnectionMethod.EXTENSION -> GlassButton(onClick = onOpenExtensions, modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch)) {
            Text(stringResource(R.string.connection_open_extensions))
        }
        ConnectionMethod.FILES -> GlassButton(onClick = onImportFiles, modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch)) {
            Text(stringResource(R.string.connection_pick_files))
        }
        // A feed cannot be picked as a file: the one-time audio link is the working path until subscriptions exist.
        ConnectionMethod.RSS -> GlassButton(onClick = onUseAudioLink, modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch)) {
            Text(stringResource(R.string.connection_method_audio))
        }
        else -> Unit
    }
    YomuTextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.connection_choose_another)) }
}

/** One feed or catalogue found on a web page: its own name, kind and address, with a check action. */
@Composable
private fun CandidateCard(candidate: LinkCandidate, onClick: () -> Unit) {
    val kind = when (candidate.kind) {
        ConnectionKind.OPDS -> stringResource(R.string.connection_kind_opds)
        ConnectionKind.RSS -> stringResource(R.string.connection_kind_rss)
        else -> stringResource(R.string.connection_kind_page)
    }
    val name = candidate.title?.takeIf { it.isNotBlank() }
        ?: candidate.url.substringAfter("://").substringBefore('/').takeIf { it.isNotBlank() }
        ?: candidate.url
    ChoiceCard(name, "$kind · ${candidate.url}", Icons.Default.Link, onClick)
}

private enum class FailureAction(val label: Int) {
    LOGIN(R.string.connection_action_login),
    ADDRESS(R.string.connection_action_address),
    RETRY(R.string.connection_action_retry),
    BROWSER(R.string.connection_action_browser),
    CATALOG(R.string.connection_action_catalog),
}

@Composable
private fun ChoiceCard(title: String, hint: String, icon: ImageVector, onClick: () -> Unit) {
    YomuCard(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(Dimens.l).heightIn(min = Dimens.touch - Dimens.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(Dimens.l))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xxs)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (LocalSourceView.current.expanded) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Busy(text: String, detail: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = Dimens.xxl), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            ExpressiveLoadingIndicator()
            Text(text, style = MaterialTheme.typography.titleMedium)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun failureText(step: ConnectionStep.Failed, context: Context): String = when (val reason = step.reason) {
    is ConnectionFailure.Check -> when (val result = reason.result) {
        is ProbeResult.HttpFailure -> stringResource(result.message(), result.status.toString())
        else -> stringResource(result.message())
    }
    is ConnectionFailure.Save -> errorMessage(context, reason.error)
}

private fun ConnectionMethod.icon(): ImageVector = when (this) {
    ConnectionMethod.OPDS -> Icons.Default.Link
    ConnectionMethod.AUDIOBOOKSHELF -> Icons.Default.Storage
    ConnectionMethod.AUDIO_LINK -> Icons.Default.AudioFile
    ConnectionMethod.EXTENSION -> Icons.Default.Storage
    ConnectionMethod.RSS -> Icons.Default.RssFeed
    ConnectionMethod.FILES -> ActionIcons.Download
    ConnectionMethod.FOLDER -> Icons.Default.FolderOpen
}

@Composable
private fun ConnectionMethod.title(): String = stringResource(
    when (this) {
        ConnectionMethod.OPDS -> R.string.connection_method_opds
        ConnectionMethod.AUDIOBOOKSHELF -> R.string.connection_card_abs_title
        ConnectionMethod.AUDIO_LINK -> R.string.connection_method_audio
        ConnectionMethod.EXTENSION -> R.string.connection_method_extension
        ConnectionMethod.RSS -> R.string.connection_method_rss
        ConnectionMethod.FILES -> R.string.connection_method_files
        ConnectionMethod.FOLDER -> R.string.connection_method_folder
    },
)

@Composable
private fun ConnectionMethod.hint(): String = stringResource(
    when (this) {
        ConnectionMethod.OPDS -> R.string.connection_method_opds_hint
        ConnectionMethod.AUDIOBOOKSHELF -> R.string.connection_card_abs_hint
        ConnectionMethod.AUDIO_LINK -> R.string.connection_method_audio_hint
        ConnectionMethod.EXTENSION -> R.string.connection_method_extension_hint
        ConnectionMethod.RSS -> R.string.connection_method_rss_hint
        ConnectionMethod.FILES -> R.string.connection_method_files_hint
        ConnectionMethod.FOLDER -> R.string.connection_method_folder_hint
    },
)

@Composable
private fun ConnectionMethod.handOffText(): String = stringResource(
    when (this) {
        ConnectionMethod.EXTENSION -> R.string.connection_handoff_extension
        ConnectionMethod.RSS -> R.string.connection_handoff_rss
        ConnectionMethod.FILES -> R.string.connection_handoff_files
        ConnectionMethod.FOLDER -> R.string.connection_handoff_folder
        else -> R.string.connection_handoff_generic
    },
)

internal fun readClipboardText(context: Context): String? = runCatching {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
}.getOrNull()

private val OPDS_QUICK_TEMPLATES = listOf(
    "Open Library" to "https://openlibrary.org/opds/",
    "ImWerden (RU)" to "https://imwerden.de/opds/",
    "Calibre" to "http://192.168.1.10:8080/opds",
    "Calibre-Web" to "http://192.168.1.10:8083/opds",
    "Komga" to "http://192.168.1.10:25600/opds/v1.2/catalog",
)
