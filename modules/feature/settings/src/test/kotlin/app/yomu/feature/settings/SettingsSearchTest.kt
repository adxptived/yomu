package app.yomu.feature.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsSearchTest {
    private fun entry(section: SettingsSection, sectionTitle: String, title: String, summary: String? = null) =
        SettingsSearchEntry(section, sectionTitle, title, summary, anchor = title)

    private val index = listOf(
        entry(SettingsSection.APPEARANCE, "Appearance", "Theme", "Light or dark"),
        entry(SettingsSection.APPEARANCE, "Appearance", "Pure black", "Black background in the dark theme"),
        entry(SettingsSection.READER, "Reader", "Font size"),
        entry(SettingsSection.LIBRARY, "Library", "Dark covers"),
    )

    @Test fun blankQueryGivesNothing() = assertTrue(filterSettings(index, "  ").isEmpty())

    @Test fun matchesCaseInsensitively() = assertEquals(listOf("Font size"), filterSettings(index, "FONT").map { it.title })

    @Test fun titleMatchesRankBeforeSummaryMatches() =
        assertEquals(listOf("Dark covers", "Theme", "Pure black"), filterSettings(index, "dark").map { it.title })

    @Test fun matchesSectionName() = assertEquals(listOf("Font size"), filterSettings(index, "reader").map { it.title })

    @Test fun noMatchIsEmpty() = assertTrue(filterSettings(index, "zzz").isEmpty())

    @Test fun everydayWordsFindTheirSetting() {
        val withAliases = index + SettingsSearchEntry(
            SettingsSection.READER, "Reader", "Crop margins automatically", null, anchor = "Crop margins automatically",
            keywords = listOf("поля pdf"),
        )
        assertEquals(listOf("Crop margins automatically"), filterSettings(withAliases, "поля pdf").map { it.title })
    }

    @Test fun aliasesSupportGermanFrenchAndSpanishQueries() {
        val backup = SettingsSearchEntry(
            SettingsSection.BACKUP, "Backup", "Backup", null, anchor = "Backup",
            keywords = SEARCH_ALIASES.getValue("set_backup"),
        )
        val tts = SettingsSearchEntry(
            SettingsSection.READER, "Reader", "Read aloud", null, anchor = "Read aloud",
            keywords = SEARCH_ALIASES.getValue("set_tts"),
        )
        val entries = listOf(backup, tts)
        assertEquals(listOf("Backup"), filterSettings(entries, "sicherung").map { it.title })
        assertEquals(listOf("Backup"), filterSettings(entries, "sauvegarde").map { it.title })
        assertEquals(listOf("Backup"), filterSettings(entries, "respaldo").map { it.title })
        assertEquals(listOf("Read aloud"), filterSettings(entries, "vorlesen").map { it.title })
        assertEquals(listOf("Read aloud"), filterSettings(entries, "synthèse vocale").map { it.title })
        assertEquals(listOf("Read aloud"), filterSettings(entries, "leer en voz alta").map { it.title })
    }

    @Test fun colloquialRussianQueriesFindExpectedSettings() {
        val entries = listOf(
            SettingsSearchEntry(SettingsSection.BACKUP, "Backup", "Backup", null, anchor = "Backup", keywords = SEARCH_ALIASES.getValue("set_backup")),
            SettingsSearchEntry(SettingsSection.DOWNLOADS, "Downloads", "Repair downloads", null, anchor = "Repair downloads", keywords = SEARCH_ALIASES.getValue("set_repair_downloads")),
            SettingsSearchEntry(SettingsSection.ADVANCED, "Advanced", "Error log", null, anchor = "Error log", keywords = SEARCH_ALIASES.getValue("set_error_log")),
            SettingsSearchEntry(SettingsSection.APPEARANCE, "Appearance", "Theme", null, anchor = "Theme", keywords = SEARCH_ALIASES.getValue("set_theme")),
        )
        assertEquals(listOf("Backup"), filterSettings(entries, "копия").map { it.title })
        assertEquals(listOf("Backup"), filterSettings(entries, "перенести").map { it.title })
        assertEquals(listOf("Repair downloads"), filterSettings(entries, "не скачивает").map { it.title })
        assertEquals(listOf("Error log"), filterSettings(entries, "лог").map { it.title })
        assertEquals(listOf("Theme"), filterSettings(entries, "ночью").map { it.title })
    }
}
