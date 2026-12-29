package app.yomu.domain.catalog

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SourceGroupingTest {
    private fun input(
        id: Long,
        name: String = "AsmHentai",
        lang: String = "en",
        contentName: String = "MANGA",
        kindName: String = "EXTENSION",
        extensionPkg: String? = "eu.kanade.tachiyomi.extension.all.asmhentai",
        pinned: Boolean = false,
        enabled: Boolean = true,
        isNsfw: Boolean = false,
        hidden: Boolean = false,
        lastUsedAt: Long = 0L,
    ) = SourceGroupInput(
        id = id,
        name = name,
        lang = lang,
        contentName = contentName,
        kindName = kindName,
        extensionPkg = extensionPkg,
        pinned = pinned,
        enabled = enabled,
        isNsfw = isNsfw,
        hidden = hidden,
        lastUsedAt = lastUsedAt,
    )

    @Test
    fun `merges multilingual extension variants into single group`() {
        val groups = SourceGrouping.group(
            inputs = listOf(
                input(1L, lang = "zh"),
                input(2L, lang = "en"),
                input(3L, lang = "jp"),
                input(4L, lang = "multi"),
            ),
            deviceLanguage = "ru",
        )

        assertEquals(1, groups.size)
        val group = groups.single()
        assertEquals("AsmHentai", group.title)
        assertEquals(4, group.variants.size)
        // Multi first, then English, then alphabetical (jp, zh)
        assertEquals(listOf("multi", "en", "jp", "zh"), group.variants.map { it.lang })
        // Fallback prefers EN over Multi when device language (ru) is absent and none recently used
        assertEquals(2L, group.activeVariant.sourceId)
    }

    @Test
    fun `opds and local sources never merge even when names match`() {
        val groups = SourceGrouping.group(
            inputs = listOf(
                input(10L, name = "My Library", lang = "all", kindName = "OPDS", extensionPkg = null),
                input(11L, name = "My Library", lang = "all", kindName = "OPDS", extensionPkg = null),
                input(12L, name = "Local Folder", lang = "all", kindName = "LOCAL", extensionPkg = null),
                input(13L, name = "Local Folder", lang = "all", kindName = "LOCAL", extensionPkg = null),
            ),
        )

        assertEquals(4, groups.size)
        assertEquals(setOf("OPDS:10", "OPDS:11", "LOCAL:12", "LOCAL:13"), groups.map { it.groupKey }.toSet())
    }

    @Test
    fun `active variant honors preferred language then recent then device then en then multi`() {
        val baseInputs = listOf(
            input(1L, name = "MangaDex", lang = "ja"),
            input(2L, name = "MangaDex", lang = "ru"),
            input(3L, name = "MangaDex", lang = "en"),
            input(4L, name = "MangaDex", lang = "multi"),
        )
        val key = SourceGrouping.groupKeyOf(baseInputs.first())

        // 1. Preferred language wins over everything
        val preferred = SourceGrouping.group(
            inputs = baseInputs.map { if (it.id == 2L) it.copy(lastUsedAt = 999L) else it },
            preferredLanguages = mapOf(key to "ja"),
            deviceLanguage = "ru",
        ).single()
        assertEquals("ja", preferred.activeVariant.lang)

        // 2. Highest lastUsedAt wins when no preferred override
        val recent = SourceGrouping.group(
            inputs = baseInputs.map { if (it.id == 1L) it.copy(lastUsedAt = 500L) else it },
            deviceLanguage = "ru",
        ).single()
        assertEquals("ja", recent.activeVariant.lang)

        // 3. Device language wins when nothing preferred or used
        val device = SourceGrouping.group(inputs = baseInputs, deviceLanguage = "ru").single()
        assertEquals("ru", device.activeVariant.lang)

        // 4. English wins when device language not present
        val english = SourceGrouping.group(inputs = baseInputs, deviceLanguage = "de").single()
        assertEquals("en", english.activeVariant.lang)

        // 5. Multi-lang wins when neither device nor English present
        val multiOnly = SourceGrouping.group(
            inputs = listOf(
                input(1L, name = "MultiSrc", lang = "ja"),
                input(4L, name = "MultiSrc", lang = "all"),
            ),
            deviceLanguage = "de",
        ).single()
        assertEquals("all", multiOnly.activeVariant.lang)

        // 6. First sorted variant wins otherwise
        val firstFallback = SourceGrouping.group(
            inputs = listOf(
                input(10L, name = "OnlyAsian", lang = "zh"),
                input(11L, name = "OnlyAsian", lang = "ja"),
            ),
            deviceLanguage = "de",
        ).single()
        assertEquals("ja", firstFallback.activeVariant.lang)
    }

    @Test
    fun `aggregates pinned and nsfw across variants and prefers healthy duplicate for same lang`() {
        val groups = SourceGrouping.group(
            inputs = listOf(
                input(1L, lang = "en", pinned = false, enabled = false, isNsfw = false),
                input(2L, lang = "en", pinned = true, enabled = true, isNsfw = false),
                input(3L, lang = "jp", pinned = false, enabled = true, isNsfw = true),
            ),
        )

        assertEquals(1, groups.size)
        val group = groups.single()
        assertTrue(group.pinned)
        assertTrue(group.isNsfw)
        assertEquals(2L, group.variants.first { it.lang == "en" }.sourceId)

        val safeGroups = SourceGrouping.group(listOf(input(4L, name = "Safe", isNsfw = false)))
        assertFalse(safeGroups.single().isNsfw)
        assertFalse(safeGroups.single().pinned)
    }
}
