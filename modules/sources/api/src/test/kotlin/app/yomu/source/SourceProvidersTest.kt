package app.yomu.source

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SourceProvidersTest {
    private fun provider(id: String, sourceId: Long = id.hashCode().toLong()) = object : SourceProvider {
        override val descriptor = SourceProviderDescriptor(id, "Provider $id", content = SourceContent.BOOK)
        override fun createSources(): List<Source> = listOf(object : Source {
            override val id = sourceId
            override val name = descriptor.name
            override val lang = "all"
            override val content = descriptor.content
            override val supportsLatest = true
        })
    }

    @Test
    fun `registry preserves provider order and creates all sources`() {
        val registry = SourceProviderRegistry(listOf(provider("first"), provider("second")))

        assertEquals(listOf("first", "second"), registry.all().map { it.descriptor.id })
        assertEquals(2, registry.createSources().size)
        assertEquals("Provider second", registry.get("second")?.descriptor?.name)
    }

    @Test
    fun `duplicate provider ids do not shadow the first provider`() {
        val first = provider("same", 1)
        val second = provider("same", 2)
        val registry = SourceProviderRegistry(listOf(first))

        assertFalse(registry.register(second))
        assertEquals(1L, registry.createSources().single().id)
    }

    @Test
    fun `invalid descriptor ids fail early`() {
        val invalid = object : SourceProvider {
            override val descriptor = SourceProviderDescriptor(" ", "Bad", content = SourceContent.BOOK)
            override fun createSources() = emptyList<Source>()
        }
        assertThrows(IllegalArgumentException::class.java) { SourceProviderRegistry(listOf(invalid)) }

        val spaced = object : SourceProvider {
            override val descriptor = SourceProviderDescriptor(" bad ", "Bad", content = SourceContent.BOOK)
            override fun createSources() = emptyList<Source>()
        }
        assertThrows(IllegalArgumentException::class.java) { SourceProviderRegistry(listOf(spaced)) }
    }

    @Test
    fun `audio providers get streaming defaults`() {
        val descriptor = SourceProviderDescriptor("audio", "Audio", content = SourceContent.AUDIO)
        assertTrue(descriptor.capabilities.streaming)
        assertTrue(descriptor.capabilities.files)
        assertTrue(descriptor.capabilities.subscriptions)
        assertNull(descriptor.website)
    }
}
