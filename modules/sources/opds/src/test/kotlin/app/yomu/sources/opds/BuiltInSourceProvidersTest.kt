package app.yomu.sources.opds

import app.yomu.source.SourceContent
import app.yomu.source.SourceProviderRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BuiltInSourceProvidersTest {
    @Test
    fun `built in providers expose stable ids and create matching sources`() {
        val registry = SourceProviderRegistry(BuiltInSourceProviders.all)
        val ids = registry.all().map { it.descriptor.id }

        assertEquals(listOf("gutenberg", "internet-archive", "open-library", "google-books", "librivox", "wikisource"), ids)
        assertEquals(9, registry.createSources().size) // Five single sources and four Wikisource languages.
        assertEquals(SourceContent.AUDIO, registry.get("librivox")?.descriptor?.content)
        assertTrue(registry.get("librivox")!!.descriptor.capabilities.streaming)
    }
}
