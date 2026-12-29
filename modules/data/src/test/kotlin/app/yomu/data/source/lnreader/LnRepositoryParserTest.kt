package app.yomu.data.source.lnreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LnRepositoryParserTest {
    @Test
    fun parsesArrayAndSkipsInvalidEntries() {
        val result = LnRepositoryParser.parse("""
            [{"id":"novel.one","name":"Novel One","version":"1.2","lang":"en"},{"name":"missing id"},{"id":"bad/id"}]
        """)
        assertEquals(1, result.size)
        assertEquals("novel.one", result.single().id)
        assertEquals("en", result.single().language)
    }

    @Test
    fun parsesWrappedIndexAndMalformedJsonAsEmpty() {
        val result = LnRepositoryParser.parse("""{"plugins":[{"slug":"source.two","name":"Source Two"}]}""")
        assertEquals("source.two", result.single().id)
        assertTrue(LnRepositoryParser.parse("not json").isEmpty())
    }
}
