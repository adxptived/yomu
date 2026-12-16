package app.yomu.sources.opds

import app.yomu.source.Source
import app.yomu.source.SourceCapabilities
import app.yomu.source.SourceContent
import app.yomu.source.SourceProvider
import app.yomu.source.SourceProviderDescriptor

/**
 * Providers shipped with Yomu.  The list is deliberately data-driven: adding another public
 * catalogue means adding one provider here, rather than teaching the source manager about a new
 * concrete class.  Custom OPDS endpoints and third-party extensions still use their existing
 * configuration/extension paths.
 */
object BuiltInSourceProviders {
    val all: List<SourceProvider> = listOf(
        GutenbergProvider,
        InternetArchiveProvider,
        OpenLibraryProvider,
        GoogleBooksProvider,
        LibriVoxProvider,
        WikisourceProvider,
    )

    /** Creates all built-in catalog sources in a stable order. */
    fun createSources(): List<Source> = all.flatMap { it.createSources() }
}

private object GutenbergProvider : SourceProvider {
    override val descriptor = SourceProviderDescriptor(
        id = "gutenberg",
        name = "Project Gutenberg",
        website = "https://www.gutenberg.org",
        content = SourceContent.BOOK,
        capabilities = SourceCapabilities(files = true, textContent = true),
    )

    override fun createSources(): List<Source> = listOf(GutenbergSource())
}

private object InternetArchiveProvider : SourceProvider {
    override val descriptor = SourceProviderDescriptor(
        id = "internet-archive",
        name = "Internet Archive",
        website = "https://archive.org",
        content = SourceContent.BOOK,
        capabilities = SourceCapabilities(files = true, search = true, latest = true, popular = true),
    )

    override fun createSources(): List<Source> = listOf(InternetArchiveSource())
}

private object OpenLibraryProvider : SourceProvider {
    override val descriptor = SourceProviderDescriptor(
        id = "open-library",
        name = "Open Library",
        website = "https://openlibrary.org",
        content = SourceContent.BOOK,
        capabilities = SourceCapabilities(files = true, search = true, latest = false, popular = true),
    )

    override fun createSources(): List<Source> = listOf(OpenLibrarySource())
}

private object LibriVoxProvider : SourceProvider {
    override val descriptor = SourceProviderDescriptor(
        id = "librivox",
        name = "LibriVox",
        website = "https://librivox.org",
        content = SourceContent.AUDIO,
        capabilities = SourceCapabilities(
            files = true,
            streaming = true,
            subscriptions = false,
            search = true,
            latest = true,
            popular = true,
        ),
    )

    override fun createSources(): List<Source> = listOf(LibriVoxSource())
}

private object GoogleBooksProvider : SourceProvider {
    override val descriptor = SourceProviderDescriptor(
        id = "google-books",
        name = "Google Books",
        website = "https://books.google.com",
        content = SourceContent.BOOK,
        capabilities = SourceCapabilities(files = true, search = true, latest = true, popular = true),
    )

    override fun createSources(): List<Source> = listOf(GoogleBooksSource())
}

private object WikisourceProvider : SourceProvider {
    override val descriptor = SourceProviderDescriptor(
        id = "wikisource",
        name = "Wikisource",
        website = "https://wikisource.org",
        content = SourceContent.BOOK,
        languages = setOf("en", "ru", "de", "fr"),
        capabilities = SourceCapabilities(files = true, search = true, latest = false, popular = true),
    )

    override fun createSources(): List<Source> = listOf("en", "ru", "de", "fr").map(::WikisourceSource)
}
