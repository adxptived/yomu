package app.yomu.data.source

import app.yomu.source.ConnectionKind
import app.yomu.source.ConnectionProbe
import app.yomu.source.SourceContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RuleCatalogSourceTest {
    @Test
    fun parsesValidRuleSpec() {
        val raw = """
            {
              "schema": "yomu-source-v1",
              "id": "example.manga",
              "name": "Example Scans",
              "lang": "en",
              "content": "MANGA",
              "baseUrl": "https://example.org",
              "popular": { "url": "/popular?page={page}", "list": ".card", "title": ".title", "link": "a@href" }
            }
        """.trimIndent()
        val spec = SourceRuleSpec.parse(raw)
        val source = RuleCatalogSource(spec)
        assertEquals("Example Scans", source.name)
        assertEquals(SourceContent.MANGA, source.content)
        assertEquals("https://example.org", source.baseUrl)
    }

    @Test
    fun rejectsUnknownSchemaOrNonHttpUrl() {
        assertThrows(IllegalArgumentException::class.java) {
            SourceRuleSpec.parse("""{"schema":"other","id":"x","name":"X","baseUrl":"https://a.b","popular":{"url":"/","list":".a","title":".t","link":"a@href"}}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SourceRuleSpec.parse("""{"schema":"yomu-source-v1","id":"x","name":"X","baseUrl":"javascript:alert(1)","popular":{"url":"/","list":".a","title":".t","link":"a@href"}}""")
        }
    }

    @Test
    fun connectionProbeClassifiesReposAndRuleSources() {
        assertEquals(
            ConnectionKind.YOMU_RULE_SOURCE,
            ConnectionProbe.classify("application/json", """{"schema":"yomu-source-v1","id":"test"}"""),
        )
        assertEquals(
            ConnectionKind.MIHON_REPO,
            ConnectionProbe.classify("application/json", """[{"pkg":"eu.kanade.tachiyomi.extension.en.a","apk":"a.apk"}]"""),
        )
        assertEquals(
            ConnectionKind.LN_REPO,
            ConnectionProbe.classify("application/json", """[{"id":"foo","site":"https://foo.bar"}]"""),
        )
    }
}
