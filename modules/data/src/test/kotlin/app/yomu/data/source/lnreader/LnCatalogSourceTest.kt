package app.yomu.data.source.lnreader

import app.yomu.source.FilterList
import app.yomu.source.SourceContent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LnCatalogSourceTest {
    @Test
    fun `routes search details and chapter content through the same plugin`() = runBlocking {
        val calls = mutableListOf<Pair<String, List<String>>>()
        val runtime = LnPluginRuntime { function, args ->
            calls += function to args
            when (function) {
                "searchNovels" -> """[{"path":"/novel","name":"Novel"}]"""
                "parseNovel" -> """{"name":"Novel","author":"Author","chapters":[{"path":"/chapter","name":"First"}]}"""
                "parseChapter" -> """"<p>First chapter</p>""""
                else -> error("Unexpected function: $function")
            }
        }
        val manifest = LnPluginManifest("novel.example", "Example")
        val source = LnCatalogSource(manifest, runtime)
        assertTrue(calls.isEmpty())
        val item = source.search("term", FilterList(), 2).items.single()
        assertEquals(SourceContent.NOVEL, item.type)
        val (details, chapters) = source.getDetailsAndChapters(item)
        assertEquals("Author", details.author)
        assertEquals(item.url, details.url)
        assertEquals("<p>First chapter</p>", source.getContent(chapters.single()))
        assertEquals(listOf(
            "searchNovels" to listOf("term", "2"),
            "parseNovel" to listOf("/novel"),
            "parseChapter" to listOf("/chapter"),
        ), calls)
        assertEquals(source.id, LnCatalogSource(manifest.copy(name = "Renamed", version = "2"), runtime).id)
        assertNotEquals(source.id, LnCatalogSource(manifest.copy(id = "novel.other"), runtime).id)
    }
}
