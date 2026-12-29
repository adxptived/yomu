package app.yomu.feature.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.IntSize
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.navBarBottomPadding
import kotlinx.coroutines.delay

/**
 * One searchable option. [title] doubles as the anchor id: option rows register under
 * their displayed title (see [SettingsAnchor]), so the index needs no separate key table.
 * A null [anchor] means the entry is the section itself.
 */
internal data class SettingsSearchEntry(
    val section: SettingsSection,
    val sectionTitle: String,
    val title: String,
    val summary: String?,
    val anchor: String?,
    /** Everyday words that do not appear in the label: "где файлы" for storage, "поля PDF" for automatic crop. */
    val keywords: List<String> = emptyList(),
)

/** Title matches come first, then summary and section-name matches; order inside a group follows the index. */
internal fun filterSettings(entries: List<SettingsSearchEntry>, query: String): List<SettingsSearchEntry> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    val (byTitle, rest) = entries.partition { it.title.lowercase().contains(q) }
    val bySummary = rest.filter {
        it.summary?.lowercase()?.contains(q) == true ||
            it.sectionTitle.lowercase().contains(q) ||
            it.keywords.any { word -> word.contains(q) }
    }
    return (byTitle + bySummary).distinctBy { it.section to it.title }
}

/**
 * Words people use for a setting that the label itself does not contain. Keyed by string-resource name, so the same
 * table works in every language; queries in EN, RU, DE, FR, and ES are accepted in any locale.
 */
internal val SEARCH_ALIASES: Map<String, List<String>> = mapOf(
    "set_font_size" to listOf("шрифт", "размер текста", "font", "text size", "schriftgröße", "textgröße", "taille du texte", "police", "tamaño de texto", "fuente"),
    "set_fonts" to listOf("шрифт", "гарнитура", "font", "typeface", "schriftart", "schrift", "police", "typographie", "fuente", "tipografía"),
    "set_folders" to listOf("где файлы", "папка", "локальная папка", "files", "folder", "local folder", "library files", "ordner", "dateien", "dossier", "fichiers", "carpeta", "archivos"),
    "set_import_mode" to listOf("где файлы", "импорт", "локальная папка", "import", "files", "local folder", "importieren", "importer", "importar"),
    "set_storage" to listOf("где файлы", "хранилище", "storage", "files", "space", "speicher", "platz", "stockage", "espace", "almacenamiento", "espacio"),
    "set_pdf_autocrop" to listOf("поля pdf", "обрезка", "pdf margins", "crop", "pdf ränder", "zuschneiden", "marges pdf", "rognage", "márgenes pdf", "recorte"),
    "set_pdf_mode" to listOf("поля pdf", "pdf layout", "страницы pdf", "pdf seiten", "pages pdf", "páginas pdf"),
    "set_reading" to listOf("таймер сна", "sleep timer", "чтение", "reading", "lesen", "schlaftimer", "lecture", "minuterie", "lectura", "temporizador"),
    "set_reduce_motion" to listOf("уменьшить анимации", "анимации", "движение", "motion", "animations", "reduce", "bewegung", "animationen", "mouvement", "animations", "movimiento", "animaciones"),
    "set_profile" to listOf("активность", "журнал", "история", "профиль", "activity", "journal", "history", "profile", "aktivität", "verlauf", "profil", "activité", "historique", "actividad", "historial", "perfil"),
    "set_profile_blocks" to listOf("активность", "блоки активности", "журнал", "блоки журнала", "activity", "activity blocks", "journal", "journal blocks", "aktivitätsblöcke", "blocs d'activité", "bloques de actividad"),
    "set_profile_recent" to listOf("активность", "журнал", "продолжить", "последняя книга", "activity", "journal", "continue", "last book", "weiterlesen", "letztes buch", "reprendre", "dernier livre", "continuar", "último libro"),
    "set_profile_stats" to listOf("активность", "журнал", "статистика", "activity", "journal", "statistics", "stats", "statistiken", "statistiques", "estadísticas"),
    "set_cover_accent" to listOf("обложка", "цвет обложки", "обложки", "акцент", "кнопка", "cover", "accent", "continue", "player", "akzentfarbe", "couverture", "accentuation", "portada", "color"),
    "set_radial_labels" to listOf("круговое", "подписи", "иконки", "radial", "wheel", "labels", "icons", "radiales menü", "beschriftungen", "roue radiale", "étiquettes", "rueda radial", "etiquetas"),
    "set_catalog" to listOf("opds", "опдс", "каталог", "расширения", "плагины", "lnreader", "plugin", "plugins", "extensions", "katalog", "erweiterungen", "catalogue", "catálogo", "extensiones"),
    "set_extensions" to listOf("opds", "опдс", "lnreader", "плагин", "плагины", "расширение", "расширения", "источники", "plugin", "plugins", "extension", "erweiterungen", "quellen", "sources", "extensiones", "fuentes"),
    "set_youtube" to listOf("youtube", "ютуб", "видео", "аудио", "подкаст", "video", "audio", "podcast", "hörbuch", "vidéo", "livre audio", "vídeo", "audiolibro"),
    "set_youtube_sign_in" to listOf("youtube", "ютуб", "видео", "video", "anmelden", "connexion", "iniciar sesión"),
    "set_library" to listOf("жанр", "жанры", "тег", "теги", "локальная папка", "genre", "genres", "tag", "tags", "local folder", "bibliothek", "bibliothèque", "biblioteca", "etiquetas"),
    "set_app_lock" to listOf("pin", "пин", "пин-код", "пароль", "блокировка", "приватность", "lock", "privacy", "sperre", "passwort", "verrouillage", "mot de passe", "bloqueo", "contraseña"),
    "set_change_pin" to listOf("pin", "пин", "пин-код", "пароль", "password", "passwort", "code pin", "mot de passe", "contraseña"),
    "set_incognito" to listOf("инкогнито", "приватность", "конфиденциальность", "incognito", "privacy", "private", "inkognito", "datenschutz", "privé", "incógnito", "privacidad"),
    "set_privacy" to listOf("инкогнито", "приватность", "конфиденциальность", "incognito", "privacy", "datenschutz", "inkognito", "confidentialité", "privacidad"),
    "set_secure_screen" to listOf("приватность", "скриншоты", "privacy", "incognito", "screenshots", "bildschirmfoto", "captures d'écran", "capturas de pantalla"),
    "set_check_updates" to listOf("apk", "апк", "обновление", "релиз", "github", "update", "release", "aktualisierung", "mise à jour", "actualización"),
    "set_update_auto" to listOf("apk", "апк", "обновление", "update", "aktualisierung", "mise à jour", "actualización"),
    "set_scale" to listOf("zoom", "зум", "масштаб", "растянуть", "fit", "skalierung", "anpassen", "échelle", "ajuster", "escala", "ajustar"),
    "set_direction" to listOf("webtoon", "вебтун", "лента", "прокрутка", "vertical", "scroll", "richtung", "scrollen", "sens de lecture", "défilement", "dirección", "desplazamiento"),
    "set_always_open_browser" to listOf("браузер", "ссылка", "внешний", "browser", "external", "extern", "navigateur", "externe", "navegador", "externo"),
    "set_discover_preferences" to listOf("discover", "обзор", "подборки", "баннер", "карусель", "карусели", "banner", "carousel", "entdecken", "découvrir", "descubrir", "carrusel"),
    "set_backup" to listOf("бэкап", "бекап", "резерв", "резервная копия", "копия", "перенести", "перенос", "экспорт", "импорт", "архив", "восстановление", "backup", "restore", "export", "transfer", "migrate", "sicherung", "wiederherstellen", "sauvegarde", "restaurer", "copia de seguridad", "respaldo", "restaurar"),
    "set_backup_create" to listOf("бэкап", "бекап", "резервная копия", "сохранить копию", "перенести", "backup", "create backup", "export", "transfer", "sicherung erstellen", "créer une sauvegarde", "crear copia"),
    "set_backup_restore" to listOf("бэкап", "бекап", "восстановить", "импорт", "резервная копия", "перенести", "restore", "import", "backup", "transfer", "wiederherstellen", "restaurer", "restaurar"),
    "set_backup_folder" to listOf("папка бэкапов", "синхронизация", "облако", "webdav", "sync", "cloud", "backup folder", "synchronisierung", "synchronisation", "sincronización", "nube"),
    "set_downloads" to listOf("загрузки", "скачивание", "не скачивает", "офлайн", "downloads", "not downloading", "offline", "herunterladen", "téléchargements", "descargas"),
    "set_download_wifi" to listOf("не скачивает", "вайфай", "wi-fi", "мобильный интернет", "not downloading", "wifi only"),
    "set_repair_downloads" to listOf("не скачивает", "проверка загрузок", "ремонт", "офлайн", "повреждённые главы", "repair downloads", "offline check", "not downloading"),
    "set_error_log" to listOf("лог", "логи", "журнал", "журнал ошибок", "ошибки", "вылет", "краш", "log", "logs", "error log", "crash", "fehlerprotokoll", "journal d'erreurs", "registro de errores"),
    "set_tts" to listOf("tts", "ттс", "озвучка", "чтение вслух", "голос", "диктор", "аудио", "speech", "voice", "read aloud", "vorlesen", "stimme", "sprachausgabe", "synthèse vocale", "voix", "lire à voix haute", "voz", "leer en voz alta"),
    "set_tts_speed" to listOf("скорость речи", "скорость озвучки", "tts", "speech rate", "speed", "geschwindigkeit", "vitesse", "velocidad"),
    "set_tts_pitch" to listOf("тон голоса", "высота голоса", "tts", "pitch", "tonhöhe", "hauteur", "tono"),
    "set_dictionary" to listOf("словарь", "словари", "перевод слов", "карточки", "anki", "yomitan", "stardict", "dictionary", "vocab", "wörterbuch", "vokabeln", "dictionnaire", "vocabulaire", "diccionario", "vocabulario"),
    "set_dictionaries" to listOf("словарь", "словари", "stardict", "dsl", "yomitan", "csv", "dictionary", "dictionaries", "import", "wörterbücher", "dictionnaires", "diccionarios"),
    "set_dictionary_lang" to listOf("язык словаря", "словарь", "dictionary language", "wörterbuchsprache", "langue du dictionnaire", "idioma del diccionario"),
    "set_translation" to listOf("перевод", "переводчик", "гугл", "deepl", "ai", "ии", "gemini", "translator", "translate", "translation", "übersetzung", "übersetzer", "traduction", "traducteur", "traducción", "traductor"),
    "set_translation_mode" to listOf("переводчик", "режим перевода", "офлайн перевод", "онлайн перевод", "translation mode", "translator", "übersetzungsmodus", "mode de traduction", "modo de traducción"),
    "set_translation_cache" to listOf("кэш перевода", "кеш перевода", "переводчик", "translation cache", "übersetzungscache", "cache de traduction", "caché de traducción"),
    "set_crop_borders" to listOf("обрезка", "белые поля", "поля манги", "рамки", "crop", "margins", "borders", "trim", "ränder zuschneiden", "rognage", "bordures", "recortar bordes", "márgenes"),
    "set_manga" to listOf("манга", "комиксы", "поля", "обрезка", "вебтун", "manga", "comic", "crop", "margins", "ocr", "comics", "bd", "cómics"),
    "set_theme" to listOf("тема", "ночью", "ночная тема", "ночной режим", "тёмная", "темная", "amoled", "амолед", "dark", "night", "night mode", "theme", "dunkel", "nachtmodus", "sombre", "nuit", "oscuro", "noche"),
    "set_reader_theme" to listOf("тема чтения", "ночью", "ночная тема", "amoled", "амолед", "сепия", "тёмная", "темная", "dark", "night", "sepia", "theme", "dunkel", "nachtmodus", "sombre", "nuit", "oscuro", "noche"),
)

/** Index built from the same string resources the sections render; `<title>_sum` is used as the summary when present. */
@Composable
internal fun rememberSettingsIndex(): List<SettingsSearchEntry> {
    val resources = LocalResources.current
    val pkg = LocalContext.current.packageName
    return remember(resources) {
        SettingsSection.entries.filter { it.visible }.flatMap { s ->
            val sectionTitle = resources.getString(s.title)
            val sectionAliases = SEARCH_ALIASES[resources.getResourceEntryName(s.title)].orEmpty()
            val own =
                SettingsSearchEntry(s, sectionTitle, sectionTitle, resources.getString(s.summary), anchor = null, keywords = sectionAliases)
            val items = s.items.map { res ->
                val name = resources.getResourceEntryName(res)
                val sumId = resources.getIdentifier(name + "_sum", "string", pkg)
                SettingsSearchEntry(
                    s, sectionTitle, resources.getString(res),
                    sumId.takeIf { it != 0 }?.let(resources::getString),
                    anchor = resources.getString(res),
                    keywords = SEARCH_ALIASES[name].orEmpty(),
                )
            }
            listOf(own) + items
        }
    }
}

/** Option title a section should scroll to and flash once it is shown. */
@Stable
internal class SettingsFocus {
    var target by mutableStateOf<String?>(null)
    var nonce by mutableStateOf(0)
        private set

    fun request(title: String?) {
        target = title
        nonce++
    }
}

internal val LocalSettingsFocus = compositionLocalOf { SettingsFocus() }

/** Registers an option row as a scroll/highlight target for [title]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SettingsAnchor(title: String, content: @Composable () -> Unit) {
    val focus = LocalSettingsFocus.current
    val requester = remember { BringIntoViewRequester() }
    val flash = remember { Animatable(0f) }
    val color = MaterialTheme.colorScheme.primary
    val hit = focus.target == title
    val reducedMotion = LocalReduceMotion.current
    val bottomInset = with(LocalDensity.current) { navBarBottomPadding().toPx() }
    var rowSize by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(hit, focus.nonce, reducedMotion, bottomInset) {
        if (!hit) return@LaunchedEffect
        delay(300) // let the section transition finish and the scroll range settle
        // The scroll viewport extends behind the floating navigation bar.
        val target = if (bottomInset > 0f && rowSize != IntSize.Zero) {
            Rect(0f, 0f, rowSize.width.toFloat(), rowSize.height + bottomInset)
        } else {
            null
        }
        requester.bringIntoView(target)
        if (reducedMotion) {
            flash.snapTo(1f)
            delay(650)
            flash.snapTo(0f)
        } else {
            flash.animateTo(1f, tween(180, easing = GlassEase))
            delay(300)
            flash.animateTo(0f, tween(240, easing = GlassEase))
        }
        focus.request(null)
    }
    Box(
        Modifier.fillMaxWidth().bringIntoViewRequester(requester).onSizeChanged { rowSize = it }
            .drawBehind { drawRect(color.copy(alpha = 0.22f * flash.value)) },
    ) { content() }
}

@Composable
private fun SettingsPreference(title: String, content: @Composable () -> Unit) {
    if (LocalSettingsCard.current) {
        SettingsAnchor(title, content)
    } else {
        SettingsCard { SettingsAnchor(title, content) }
    }
}

@Composable
internal fun PreferenceItem(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    showChevron: Boolean = true,
) = SettingsPreference(title) { app.yomu.core.ui.components.PreferenceItem(title, summary, icon, enabled, onClick, trailing, showChevron) }

@Composable
internal fun PreferenceSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) = SettingsPreference(title) { app.yomu.core.ui.components.PreferenceSwitch(title, checked, onCheckedChange, summary, icon, enabled) }

@Composable
internal fun <T> PreferenceChoice(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    icon: ImageVector? = null,
    summary: String? = null,
    optionIcons: Map<T, ImageVector> = emptyMap(),
) = SettingsPreference(title) { app.yomu.core.ui.components.PreferenceChoice(title, options, selected, onSelect, icon, summary, optionIcons) }

@Composable
internal fun SliderSetting(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    label: (Float) -> String,
    icon: ImageVector? = null,
    summary: String? = null,
    onCommit: (Float) -> Unit,
) = SettingsPreference(title) { SliderSettingRow(title, value, range, steps, label, icon, summary, onCommit) }
