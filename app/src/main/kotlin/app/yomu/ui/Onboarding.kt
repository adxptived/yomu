package app.yomu.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.R
import app.yomu.core.common.ScreenErrors
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.PagerDots
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetAction
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.yomuAnimateContentSize
import app.yomu.core.ui.theme.Accent
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.data.backup.BackupManager
import app.yomu.data.backup.BackupPreview
import app.yomu.data.backup.MihonImporter
import app.yomu.data.backup.RestoreResult
import app.yomu.data.library.ImportOutcome
import app.yomu.data.library.ImportService
import app.yomu.data.library.prepareStorageAccess
import app.yomu.data.work.LibraryScanWorker
import app.yomu.domain.backup.KotatsuBackupReport
import app.yomu.domain.recommendations.RecommendationsRepository
import app.yomu.domain.recommendations.TagPreferenceState
import app.yomu.feature.settings.R as SettingsR
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

private val LANGUAGES = listOf("en", "ru", "uk", "de", "fr", "es", "it", "pt", "pl", "tr", "ja", "zh", "ko")

/** The task chosen on the first screen: it only picks the shortest path, everything stays available afterwards. */
private enum class StartGoal { READ, MANGA, AUDIO, LANGUAGE }

private val starterGenres = listOf(
    "fantasy" to R.string.onboarding_genre_fantasy,
    "adventure" to R.string.onboarding_genre_adventure,
    "romance" to R.string.onboarding_genre_romance,
    "comedy" to R.string.onboarding_genre_comedy,
    "drama" to R.string.onboarding_genre_drama,
    "sci_fi" to R.string.onboarding_genre_sci_fi,
    "action" to R.string.onboarding_genre_action,
    "mystery" to R.string.onboarding_genre_mystery,
    "thriller" to R.string.onboarding_genre_thriller,
    "historical" to R.string.onboarding_genre_historical,
    "horror" to R.string.onboarding_genre_horror,
    "slice_of_life" to R.string.onboarding_genre_slice_of_life,
)

/** Optional interests, then import and (for language learners) the translation language. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(settings: AppSettings, onDone: (openCatalog: Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val imports: ImportService = koinInject()
    var goal by rememberSaveable { mutableStateOf(StartGoal.READ) }
    var folderName by rememberSaveable { mutableStateOf<String?>(null) }
    var importedName by rememberSaveable { mutableStateOf<String?>(null) }
    var importFailed by rememberSaveable { mutableStateOf(false) }
    var language by rememberSaveable { mutableStateOf(Locale.getDefault().language.takeIf { it in LANGUAGES } ?: "en") }
    val recommendations: RecommendationsRepository = koinInject()
    var genres by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val pages = if (goal == StartGoal.LANGUAGE) 4 else 3
    val pager = rememberPagerState { pages }
    val reduceMotion = LocalReduceMotion.current

    suspend fun moveToPage(page: Int) {
        if (reduceMotion) pager.scrollToPage(page)
        else pager.animateScrollToPage(page, animationSpec = YomuMotion.effectsTween(YomuMotion.PAGER_SETTLE_MS))
    }

    var importing by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }
    var finishing by remember { mutableStateOf(false) }
    var appearance by rememberSaveable { mutableStateOf(false) }
    val busy = importing || restoring || finishing

    fun importSelection(action: suspend () -> Unit) {
        if (importing || restoring) return
        importing = true
        importFailed = false
        scope.launch(ScreenErrors) {
            try {
                action()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                importFailed = true
            } finally {
                importing = false
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        importSelection {
            val name = prepareStorageAccess(context, listOf(uri), directory = true)
            settings.scanFolders.update { it + uri.toString() }
            folderName = name
            LibraryScanWorker.runNow(context)
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        importSelection {
            val outcome = imports.import(listOf(uri)).firstOrNull()
            importedName = outcome?.takeIf { it !is ImportOutcome.Failed }?.name
            importFailed = outcome == null || outcome is ImportOutcome.Failed
        }
    }

    fun finish(openCatalog: Boolean = false) {
        if (importing || restoring || finishing) return
        finishing = true
        scope.launch(ScreenErrors) {
            try {
                settings.targetLang.set(language)
                val preferred = when (goal) {
                    StartGoal.MANGA -> setOf("MANGA", "NOVEL")
                    StartGoal.AUDIO -> setOf("AUDIO", "BOOK")
                    StartGoal.READ, StartGoal.LANGUAGE -> setOf("BOOK", "AUDIO")
                }
                settings.preferredContentTypes.set(preferred)
                // Only add explicit likes. A restored library may already have other likes and exclusions.
                if (pager.currentPage > 1) {
                    for (key in genres) recommendations.setTagPreference(key, TagPreferenceState.LIKED)
                    recommendations.markOnboardingCompleted()
                }
                onDone(openCatalog)
            } finally {
                finishing = false
            }
        }
    }

    val goBack: () -> Unit = {
        val previous = (pager.currentPage - 1).coerceAtLeast(0)
        scope.launch { moveToPage(previous) }
    }
    BackHandler(enabled = busy || pager.currentPage > 0) { if (!busy) goBack() }
    if (appearance) {
        YomuSheet(onDismiss = { appearance = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                OnboardingAppearance(settings)
            }
        }
    }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        app.yomu.core.ui.components.HazeShaderWarmup()
        Box(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 48.dp)) {
            if (pager.currentPage == 0) {
                val label = stringResource(SettingsR.string.set_appearance)
                YomuTextButton(onClick = { appearance = true }, modifier = Modifier.align(Alignment.CenterEnd)) {
                    Icon(Icons.Outlined.Palette, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(label)
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = pager.currentPage > 0,
                enter = if (reduceMotion) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(200, easing = GlassEase)) + scaleIn(tween(220, easing = GlassEase), initialScale = 0.85f)
                },
                exit = if (reduceMotion) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(150, easing = GlassEase)) + scaleOut(tween(180, easing = GlassEase), targetScale = 0.85f)
                },
            ) {
                GlassIconButton(onClick = goBack, enabled = !busy) {
                    Icon(ActionIcons.Back, stringResource(R.string.onboarding_back))
                }
            }
        }
        // Keep one neighbouring page ready after the launch reveal. Never delay a tap or swipe.
        var prepareNeighbour by remember { mutableStateOf(false) }
        LaunchedEffect(pager) {
            delay(500)
            if (!pager.isScrollInProgress) prepareNeighbour = true
        }
        HorizontalPager(
            state = pager,
            userScrollEnabled = !busy,
            beyondViewportPageCount = if (prepareNeighbour) 1 else 0,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { page ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (page == 0) 10.dp else 16.dp),
                ) {
                    when (page) {
                        0 -> {
                            Image(painterResource(R.drawable.yomu_welcome), null, Modifier.size(64.dp))
                            HeaderText(stringResource(R.string.onboarding_welcome_title), stringResource(R.string.onboarding_goal_title))
                            GoalOption(Icons.AutoMirrored.Outlined.MenuBook, R.string.onboarding_goal_read, goal == StartGoal.READ) { goal = StartGoal.READ }
                            GoalOption(Icons.Outlined.PhotoLibrary, R.string.onboarding_goal_manga, goal == StartGoal.MANGA) { goal = StartGoal.MANGA }
                            GoalOption(Icons.Outlined.Headphones, R.string.onboarding_goal_audio, goal == StartGoal.AUDIO) { goal = StartGoal.AUDIO }
                            GoalOption(Icons.Outlined.Translate, R.string.onboarding_goal_language, goal == StartGoal.LANGUAGE) { goal = StartGoal.LANGUAGE }
                            Text(
                                stringResource(R.string.onboarding_goal_switch),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                        1 -> {
                            PageHeader(
                                Icons.Outlined.FavoriteBorder,
                                stringResource(R.string.onboarding_genres_title),
                                stringResource(R.string.onboarding_genres_hint),
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                starterGenres.forEach { (key, label) ->
                                    val picked = key in genres
                                    YomuFilterChip(
                                        selected = picked,
                                        onClick = { genres = if (key in genres) genres - key else genres + key },
                                        label = { Text(stringResource(label)) },
                                    )
                                }
                            }
                        }
                        2 -> {
                            PageHeader(
                                Icons.Outlined.Folder,
                                stringResource(
                                    when (goal) {
                                        StartGoal.AUDIO -> R.string.onboarding_audio_title
                                        StartGoal.MANGA -> R.string.onboarding_manga_title
                                        else -> R.string.onboarding_folder_title
                                    },
                                ),
                                stringResource(
                                    when (goal) {
                                        StartGoal.AUDIO -> R.string.onboarding_audio_text
                                        StartGoal.MANGA -> R.string.onboarding_manga_text
                                        else -> R.string.onboarding_folder_text
                                    },
                                ),
                            )
                            val added = importedName
                            val name = folderName
                            when {
                                added != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                                    Text(stringResource(R.string.onboarding_file_added, added), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                                }
                                name != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                                    Text(stringResource(R.string.onboarding_folder_chosen, name), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                                }
                            }
                            if (importFailed) {
                                Text(
                                    stringResource(R.string.onboarding_file_failed),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                YomuSecondaryButton(onClick = { folderPicker.launch(null) }, enabled = !busy) { ActionLabel(Icons.Outlined.Folder, stringResource(R.string.onboarding_folder_pick)) }
                                YomuSecondaryButton(onClick = { filePicker.launch(arrayOf("*/*")) }, enabled = !busy) { ActionLabel(Icons.Outlined.Description, stringResource(R.string.onboarding_file_pick)) }
                            }
                            Text(
                                stringResource(R.string.onboarding_folder_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            YomuCard(Modifier.fillMaxWidth()) {
                                Box(Modifier.fillMaxWidth().yomuAnimateContentSize().padding(12.dp)) {
                                    OnboardingRestore(busy) { restoring = it }
                                }
                            }
                            YomuTextButton(onClick = { finish(openCatalog = true) }, enabled = !busy) {
                                ActionLabel(ActionIcons.Search, stringResource(R.string.onboarding_open_catalog))
                            }
                        }
                        else -> {
                            PageHeader(Icons.Outlined.Translate, stringResource(R.string.onboarding_language_title), stringResource(R.string.onboarding_language_text))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LANGUAGES.forEach { code ->
                                    val locale = Locale.forLanguageTag(code)
                                    YomuFilterChip(
                                        selected = language == code,
                                        onClick = { language = code },
                                        label = { Text(locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(4.dp)) {
            if (importing || restoring) YomuProgressBar(Modifier.fillMaxWidth())
        }
        PagerDots(
            pager = pager,
            active = MaterialTheme.colorScheme.onSurface,
            inactive = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
            diameter = 7.dp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp),
        )
        val last = pager.currentPage == pages - 1
        val stacked = LocalDensity.current.fontScale > StackActionsFontScale
        val skipFraction by animateFloatAsState(
            targetValue = if (last) 0f else 1f,
            animationSpec = motionSpec(tween(280, easing = GlassEase)),
            label = "onboarding-skip",
        )
        FlowRow(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            maxItemsInEachRow = if (stacked) 1 else 3,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (skipFraction > 0.005f) {
                Box(
                    Modifier
                        .weight(skipFraction)
                        .clipToBounds()
                        .graphicsLayer { alpha = ((skipFraction - 0.25f) / 0.75f).coerceIn(0f, 1f) },
                ) {
                    GlassButton(
                        onClick = {
                            if (pager.currentPage == 1) {
                                genres = emptyList()
                                scope.launch { moveToPage(2) }
                            } else {
                                finish()
                            }
                        },
                        enabled = !busy && !last && !pager.isScrollInProgress,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(
                            stringResource(R.string.onboarding_skip),
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                if (!stacked) Spacer(Modifier.width(8.dp * skipFraction))
            }
            GlassButton(
                accent = true,
                enabled = !busy && !pager.isScrollInProgress,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                onClick = {
                    if (last) finish() else {
                        val next = pager.currentPage + 1
                        scope.launch { moveToPage(next) }
                    }
                },
            ) {
                AnimatedContent(
                    targetState = last,
                    transitionSpec = {
                        if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None
                        else fadeIn(tween(200, easing = GlassEase)) togetherWith fadeOut(tween(140, easing = GlassEase))
                    },
                    label = "onboarding-cta",
                ) { isLast ->
                    if (isLast) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ActionLabel(Icons.Outlined.CheckCircle, stringResource(R.string.onboarding_start))
                        }
                    } else {
                        Text(stringResource(R.string.onboarding_next), textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

private const val StackActionsFontScale = 1.3f

@Composable
private fun ActionLabel(icon: ImageVector, label: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(label, textAlign = TextAlign.Center)
}

@Composable
private fun RestoreActions(enabled: Boolean, onRestore: () -> Unit, onImport: () -> Unit) {
    val stacked = LocalDensity.current.fontScale > StackActionsFontScale
    val shape = RoundedCornerShape(if (stacked) 28.dp else 50.dp)
    val surface = Modifier.padding(top = 4.dp).widthIn(max = 288.dp).fillMaxWidth().clip(shape).glassFinish(
        GlassFinishRole.Tool,
        shape,
        tintOverlay = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
    )
    val restore = stringResource(SettingsR.string.set_backup_restore)
    val backupLabel = stringResource(R.string.onboarding_backup_short)
    val importLabel = stringResource(R.string.onboarding_reader_import)
    if (stacked) {
        Column(surface) {
            RestoreAction(Modifier.fillMaxWidth(), Icons.Outlined.Restore, backupLabel, restore, enabled, onRestore)
            HorizontalDivider(Modifier.padding(horizontal = 20.dp))
            RestoreAction(Modifier.fillMaxWidth(), Icons.Outlined.FileDownload, importLabel, null, enabled, onImport)
        }
    } else {
        Row(surface.height(IntrinsicSize.Min)) {
            val half = Modifier.weight(1f).fillMaxHeight()
            RestoreAction(half, Icons.Outlined.Restore, backupLabel, restore, enabled, onRestore)
            VerticalDivider(Modifier.padding(vertical = 12.dp))
            RestoreAction(half, Icons.Outlined.FileDownload, importLabel, null, enabled, onImport)
        }
    }
}

@Composable
private fun RestoreAction(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    description: String?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ink = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)
    Row(
        modifier.heightIn(min = 48.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (description != null) contentDescription = description }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = if (enabled) colors.primary else ink)
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = ink,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Moving from another phone: a backup brings back the library, progress, notes and settings. The archive is previewed
 * before anything is written, and the step can be skipped like every other one.
 */
@Composable
private fun OnboardingRestore(busy: Boolean, onBusy: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backup: BackupManager = koinInject()
    val mihon: MihonImporter = koinInject()
    var chooseReader by rememberSaveable { mutableStateOf(false) }
    var mihonReport by remember { mutableStateOf<MihonImporter.Result?>(null) }
    var selected by remember { mutableStateOf<Uri?>(null) }
    var preview by remember { mutableStateOf<BackupPreview?>(null) }
    var restored by remember { mutableStateOf<RestoreResult?>(null) }
    var kotatsuReport by remember { mutableStateOf<KotatsuBackupReport?>(null) }
    var failed by remember { mutableStateOf(false) }

    fun restoreOperation(action: suspend () -> Unit) {
        if (busy) return
        scope.launch(ScreenErrors) {
            onBusy(true)
            failed = false
            try {
                action()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally {
                onBusy(false)
            }
        }
    }

    fun apply(uri: Uri, fingerprint: String?) {
        preview = null
        restoreOperation {
            restored = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { backup.restore(it, expectedFingerprint = fingerprint) }
                    ?: error("Cannot read the file")
            }
            LibraryScanWorker.runNow(context)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        restoreOperation {
            preview = withContext(Dispatchers.IO) { backup.preview(uri) }
            selected = uri
        }
    }

    val kotatsuPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        restoreOperation {
            kotatsuReport = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { backup.importKotatsuAndApply(it) }
                    ?: error("Cannot read the file")
            }
        }
    }

    val mihonPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        restoreOperation {
            mihonReport = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { mihon.import(it) }
                    ?: error("Cannot read the file")
            }
        }
    }

    if (chooseReader) {
        YomuSheet(onDismiss = { chooseReader = false }) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SheetTitle(stringResource(R.string.onboarding_choose_reader))
                SettingsGroup {
                    SheetAction(
                        icon = Icons.Outlined.FolderZip,
                        label = stringResource(R.string.onboarding_kotatsu_short),
                        subtitle = ".bk.zip",
                        showChevron = true,
                    ) {
                        chooseReader = false
                        kotatsuPicker.launch(arrayOf("*/*"))
                    }
                    SheetRowDivider()
                    SheetAction(
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        label = stringResource(R.string.onboarding_mihon_short),
                        subtitle = ".tachibk  ·  .proto.gz",
                        showChevron = true,
                    ) {
                        chooseReader = false
                        mihonPicker.launch(arrayOf("*/*"))
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.onboarding_restore_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        val done = restored
        val kotatsuDone = kotatsuReport
        val mihonDone = mihonReport
        if (done != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(SettingsR.string.set_restore_done, done.rows, done.files), style = MaterialTheme.typography.bodyLarge)
            }
        } else if (mihonDone != null) {
            Text(stringResource(SettingsR.string.set_mihon_done_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(
                    SettingsR.string.set_mihon_done_text,
                    mihonDone.titles, mihonDone.newTitles, mihonDone.chapters, mihonDone.tabs, mihonDone.tracks,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (mihonDone.missingSources.isNotEmpty()) {
                Text(stringResource(SettingsR.string.set_mihon_next), style = MaterialTheme.typography.bodySmall)
            }
        } else if (kotatsuDone != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(
                        R.string.onboarding_kotatsu_done,
                        kotatsuDone.importedFavorites,
                        kotatsuDone.importedHistory,
                        kotatsuDone.importedBookmarks,
                        kotatsuDone.importedCategories,
                        kotatsuDone.importedTracks,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (kotatsuDone.skipped.isNotEmpty()) {
                Text(
                    pluralStringResource(R.plurals.onboarding_kotatsu_skipped, kotatsuDone.skipped.size, kotatsuDone.skipped.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            RestoreActions(
                enabled = !busy,
                onRestore = { picker.launch(arrayOf("*/*")) },
                onImport = { chooseReader = true },
            )
        }
        if (failed) {
            Text(
                stringResource(R.string.onboarding_restore_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
    }

    preview?.let { p ->
        YomuDialog(
            onDismissRequest = { preview = null },
            title = { Text(stringResource(SettingsR.string.set_restore_preview_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (p.createdAt > 0) {
                        Text(
                            stringResource(
                                SettingsR.string.set_restore_preview_date,
                                SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(p.createdAt)),
                            ),
                        )
                    }
                    Text(stringResource(SettingsR.string.set_restore_preview_counts, p.books, p.highlights, p.notes, p.bookmarks, p.words))
                    if (p.files > 0) {
                        Text(stringResource(SettingsR.string.set_restore_preview_files, p.files, android.text.format.Formatter.formatShortFileSize(context, p.bytes)))
                    }
                    Text(stringResource(SettingsR.string.set_restore_preview_merge), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                GlassButton(accent = true, onClick = { selected?.let { apply(it, p.fingerprint) } }) { Text(stringResource(SettingsR.string.set_restore)) }
            },
            dismissButton = {
                YomuSecondaryButton(onClick = { preview = null }) { Text(stringResource(CoreR.string.cancel)) }
            },
        )
    }
}

@Composable
private fun OnboardingAppearance(settings: AppSettings) {
    val scope = rememberCoroutineScope()
    val mode by settings.themeMode.flow.collectAsStateWithLifecycle(initialValue = settings.themeMode.default)
    val accent by settings.accent.flow.collectAsStateWithLifecycle(initialValue = settings.accent.default)
    val amoled by settings.amoled.flow.collectAsStateWithLifecycle(initialValue = settings.amoled.default)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(SettingsR.string.set_appearance), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { choice ->
                val label = when (choice) {
                    ThemeMode.SYSTEM -> SettingsR.string.set_theme_system
                    ThemeMode.LIGHT -> SettingsR.string.set_theme_light
                    ThemeMode.DARK -> SettingsR.string.set_theme_dark
                }
                YomuFilterChip(
                    selected = mode == choice.name,
                    onClick = { scope.launch(ScreenErrors) { settings.themeMode.set(choice.name) } },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Accent.YOMU to R.string.onboarding_yomu_accent, Accent.CLASSIC to R.string.onboarding_classic_accent)
                .forEach { (choice, label) ->
                    YomuFilterChip(
                        selected = accent == choice.name,
                        onClick = { scope.launch(ScreenErrors) { settings.accent.set(choice.name) } },
                        label = { Text(stringResource(label)) },
                    )
                }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val label = stringResource(SettingsR.string.set_amoled)
            Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
            YomuSwitch(
                checked = amoled,
                onCheckedChange = { checked -> scope.launch(ScreenErrors) { settings.amoled.set(checked) } },
                modifier = Modifier.semantics { contentDescription = label },
            )
        }
    }
}

@Composable
private fun GoalOption(icon: ImageVector, label: Int, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(
        if (selected) colors.primaryContainer else colors.surfaceContainer,
        motionSpec(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase)),
        label = "goal-fill",
    )
    val check by animateFloatAsState(
        if (selected) 1f else 0f,
        motionSpec(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase)),
        label = "goal-check",
    )
    YomuCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics { this.selected = selected },
        color = fill,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.padding(horizontal = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(icon, null, tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant)
                Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
            Icon(
                Icons.Outlined.CheckCircle,
                null,
                Modifier.align(Alignment.CenterEnd).size(22.dp).graphicsLayer {
                    alpha = check
                    scaleX = 0.8f + 0.2f * check
                    scaleY = scaleX
                },
            )
        }
    }
}

@Composable
private fun PageHeader(icon: ImageVector, title: String, text: String) {
    Icon(icon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
    HeaderText(title, text)
}

@Composable
private fun HeaderText(title: String, text: String) {
    Text(title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
    Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
