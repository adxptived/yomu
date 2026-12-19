package app.yomu.feature.catalog

import app.yomu.data.source.AvailableExtension
import app.yomu.data.source.AvailableSource
import app.yomu.data.source.ContentWarning
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PackageFiltersTest {
    @Test
    fun searchAndFlatOrderAcrossRepositorySizes() {
        for (size in listOf(683, 2000)) {
            val all = (0 until size).map { id ->
                val lang = if (id % 2 == 0) "en" else "fr"
                AvailableExtension(
                    "https://store.example/$lang", "Repo $lang", "Entry $id", "pkg.$id",
                    "https://store.example/$id.apk", null, lang, 1L, "1", null,
                    if (id == 4) ContentWarning.NSFW else ContentWarning.SAFE,
                    listOf(AvailableSource(id.toLong(), "Source", lang, "https://source$id.example/?private")),
                )
            }
            val filters = PackageFilters(setOf("en", "fr"), grouped = false)
            fun results(term: String) = filters.select(all + all.first(), setOf("pkg.0"), term, false).flatMap { it.items }
            assertEquals(size - 2, results("").size)
            assertEquals(results("").map { it.name }.sorted(), results("").map { it.name })
            assertEquals(listOf(all[35]), results("SOURCE35.example"))
            assertEquals(size / 2, results("Repo fr").size)
            assertEquals(0, results("private").size)
            assertEquals(0, results("source4.example").size)
            assertEquals(0, results("source0.example").size)
            val french = filters.copy(provider = "https://store.example/fr", grouped = true)
            assertEquals(size / 2, french.select(all, emptySet(), "", true).single().items.size)
        }
    }
}
