package app.yomu.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import app.yomu.core.ui.components.GlassIconButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Translate
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuFilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.yomu.data.library.prepareStorageAccess
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.R
import app.yomu.core.common.ScreenErrors
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.theme.Accent
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.data.backup.BackupManager
import app.yomu.data.backup.BackupPreview
import app.yomu.data.backup.RestoreResult
import app.yomu.data.library.ImportOutcome
import app.yomu.data.library.ImportService
import app.yomu.data.work.LibraryScanWorker
import app.yomu.domain.backup.KotatsuBackupReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import app.yomu.core.ui.R as CoreR
import app.yomu.feature.settings.R as SettingsR

private val LANGUAGES = listOf("en", "ru", "uk", "de", "fr", "es", "it", "pt", "pl", "tr", "ja", "zh", "ko")

/** The task chosen on the first screen: it only picks the shortest path, everything stays available afterwards. */
private enum class StartGoal { READ, MANGA, AUDIO, LANGUAGE }

/**
 * First start: what the user wants to do, one way to get the first book, and the translation language. Every step can
 * be skipped, and nothing is requested outside the chosen path: no notification permission, no account, no sources.
 */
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
    val pages = if (goal == StartGoal.LANGUAGE) 3 else 2
    val pager = rememberPagerState { pages }
    val reduceMotion = LocalReduceMotion.current

    suspend fun moveToPage(page: Int) {
        if (reduceMotion) pager.scrollToPage(page) else pager.animateScrollToPage(page, animationSpec = tween(460, easing = GlassEase))
    }

    var importing by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }
    val busy = importing || restoring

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
        if (importing || restoring) return
        scope.launch(ScreenErrors) {
            settings.targetLang.set(language)
            onDone(openCatalog)
        }
    }

    val goBack: () -> Unit = {
        val previous = (pager.currentPage - 1).coerceAtLeast(0)
        scope.launch { moveToPage(previous) }
    }
    BackHandler(enabled = busy || pager.currentPage > 0) { if (!busy) goBack() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(48.dp)) {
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
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.onboarding_back))
                }
            }
        }
        HorizontalPager(state = pager, userScrollEnabled = !busy, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (page == 0) 10.dp else 16.dp),
                ) {
                    when (page) {
                        0 -> {
                            PageHeader(
                                Icons.AutoMirrored.Outlined.MenuBook,
                                stringResource(R.string.onboarding_welcome_title),
                                stringResource(R.string.onboarding_goal_title),
                            )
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
                            OnboardingAppearance(settings)
                        }
                        1 -> {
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
                                    Text(stringResource(R.string.onboarding_file_added, added), style = MaterialTheme.typography.bodyLarge)
                                }
                                name != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                                    Text(stringResource(R.string.onboarding_folder_chosen, name), style = MaterialTheme.typography.bodyLarge)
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
                                YomuSecondaryButton(onClick = { folderPicker.launch(null) }, enabled = !busy) { Text(stringResource(R.string.onboarding_folder_pick)) }
                                YomuSecondaryButton(onClick = { filePicker.launch(arrayOf("*/*")) }, enabled = !busy) { Text(stringResource(R.string.onboarding_file_pick)) }
                            }
                            Text(
                                stringResource(R.string.onboarding_folder_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            OnboardingRestore(busy) { restoring = it }
                            TextButton(onClick = { finish(openCatalog = true) }, enabled = !busy) {
                                Text(stringResource(R.string.onboarding_open_catalog))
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
        if (busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            repeat(pages) { index ->
                key(index) {
                    val selected = pager.currentPage == index
                    val color = MaterialTheme.colorScheme.onSurface
                    val dotWidth by animateDpAsState(
                        targetValue = if (selected) 20.dp else 7.dp,
                        animationSpec = motionSpec(tween(240, easing = GlassEase)),
                        label = "onboarding-dot-width-$index",
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (selected) color else color.copy(alpha = 0.24f),
                        animationSpec = motionSpec(tween(240, easing = GlassEase)),
                        label = "onboarding-dot-color-$index",
                    )
                    Box(Modifier.height(7.dp).width(dotWidth).background(dotColor, CircleShape))
                }
            }
        }
        val last = pager.currentPage == pages - 1
        val skipFraction by animateFloatAsState(
            targetValue = if (last) 0f else 1f,
            animationSpec = motionSpec(tween(280, easing = GlassEase)),
            label = "onboarding-skip",
        )
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (skipFraction > 0.005f) {
                Box(
                    Modifier
                        .weight(skipFraction)
                        .clipToBounds()
                        .graphicsLayer { alpha = ((skipFraction - 0.25f) / 0.75f).coerceIn(0f, 1f) },
                ) {
                    GlassButton(onClick = { finish() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(
                            stringResource(R.string.onboarding_skip),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp * skipFraction))
            }
            GlassButton(
                accent = true,
                enabled = !busy,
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
                    Text(
                        stringResource(if (isLast) R.string.onboarding_start else R.string.onboarding_next),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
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

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.onboarding_restore_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        val done = restored
        val kotatsuDone = kotatsuReport
        if (done != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(SettingsR.string.set_restore_done, done.rows, done.files), style = MaterialTheme.typography.bodyLarge)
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
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                YomuSecondaryButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy) {
                    Text(stringResource(SettingsR.string.set_backup_restore))
                }
                YomuSecondaryButton(onClick = { kotatsuPicker.launch(arrayOf("*/*")) }, enabled = !busy) {
                    Text(stringResource(R.string.onboarding_kotatsu_import))
                }
            }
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
        Text(stringResource(SettingsR.string.set_appearance), style = MaterialTheme.typography.titleMedium)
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
            Text(label, modifier = Modifier.weight(1f))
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
    YomuSecondaryButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics { this.selected = selected },
        border = androidx.compose.foundation.BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (selected) Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun PageHeader(icon: ImageVector, title: String, text: String) {
    Icon(icon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
    Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
