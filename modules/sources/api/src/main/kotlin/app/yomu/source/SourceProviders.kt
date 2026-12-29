package app.yomu.source

/**
 * Stable, human-readable description of a source provider.
 *
 * A provider is the installable unit behind one or more [Source] instances.  Keeping this
 * metadata separate from a concrete source means the host can show a useful catalogue of
 * available providers before it creates any network clients, and makes adding a new book or
 * audiobook backend independent from the catalog UI.  `id` is part of the provider contract and
 * must not be changed after a provider has shipped.
 */
data class SourceProviderDescriptor(
    val id: String,
    val name: String,
    val website: String? = null,
    val content: SourceContent,
    val languages: Set<String> = setOf("all"),
    val capabilities: SourceCapabilities = inferProviderDefaults(content),
)

/**
 * A factory for one or more related sources.
 *
 * This intentionally extends the existing [SourceFactory] contract.  Older extension APKs keep
 * working unchanged, while built-in and newer providers can expose a stable descriptor for
 * discovery, settings and future provider health UI.
 */
interface SourceProvider : SourceFactory {
    val descriptor: SourceProviderDescriptor
}

/**
 * Small registry used by the host and by tests.  Registration is deterministic and duplicate IDs
 * are rejected rather than silently replacing a provider, which prevents a newly installed
 * extension from shadowing a built-in source by accident.
 */
class SourceProviderRegistry(providers: Iterable<SourceProvider> = emptyList()) {
    private val byId = LinkedHashMap<String, SourceProvider>()

    init {
        providers.forEach(::register)
    }

    /** Adds [provider], returning false when its stable ID is already registered. */
    fun register(provider: SourceProvider): Boolean {
        val id = provider.descriptor.id.trim()
        require(id.isNotEmpty()) { "A source provider ID must not be blank" }
        require(provider.descriptor.name.isNotBlank()) { "A source provider name must not be blank" }
        require(id == provider.descriptor.id) { "A source provider ID must not have surrounding whitespace" }
        return if (byId.containsKey(id)) false else byId.put(id, provider) == null
    }

    fun get(id: String): SourceProvider? = byId[id]

    fun all(): List<SourceProvider> = byId.values.toList()

    /** Creates sources in registration order, preserving each provider's own order. */
    fun createSources(): List<Source> = all().flatMap { it.createSources() }
}

/** Conservative defaults for providers that do not yet report fine-grained capabilities. */
private fun inferProviderDefaults(content: SourceContent): SourceCapabilities =
    SourceCapabilities(
        files = content == SourceContent.BOOK || content == SourceContent.AUDIO,
        streaming = content == SourceContent.AUDIO,
        subscriptions = content == SourceContent.AUDIO,
        textContent = content == SourceContent.NOVEL,
    )
