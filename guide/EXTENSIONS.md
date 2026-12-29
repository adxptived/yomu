<p align="right">
  <b>English</b> · <a href="EXTENSIONS.ru.md">Русский</a>
</p>

# Sources, Extensions & Plugins

Yomu supports multiple ways to add online manga, comics, light novels, books, and audiobooks:

1. **Mihon / Tachiyomi extension repositories** — ready-to-use manga & comics extensions (lib 1.4 & 1.6).
2. **LNReader & Yomu JS plugin repositories** — lightweight `.js` plugins for light novels, books, and audio running inside a sandboxed QuickJS runtime.
3. **OPDS catalogs & JSON Catalog Packs** — connect self-hosted **Calibre, Kavita, Komga**, public book catalogs, or curated bundles of OPDS feeds and RSS podcasts.
4. **Custom Yomu APK extensions (`source-api`)** — for developers building custom book, novel, or manga sources in Kotlin.

---

## Built-in sources

Out of the box, Yomu includes open catalogs and five pre-bundled manga/comic extensions (Apache-2.0 builds from [Keiyoushi](https://github.com/keiyoushi/extensions)):

| Type | Built-in sources |
|---|---|
| **Manga & comics** | MangaDex, MANGA Plus by SHUEISHA, Webtoons.com, GlobalComix, AComics |
| **Light novels** | RanobeLib (RU), NovelBin (EN) |
| **Books** | Project Gutenberg, Standard Ebooks, Feedbooks, ManyBooks, Google Books, Open Library / Internet Archive |
| **Audiobooks** | LibriVox, YouTube, Audiobookshelf (your own server), RSS podcasts |

Any built-in extension or source you don't use can be hidden or removed anytime — removed built-ins stay removed on future launches.

---

## Adding Mihon / Tachiyomi repositories

Open **Catalog → ⋮ → Extensions → Repositories → Add repository**. You can add a repository in any of these ways:

- Paste the URL of `index.min.json`, `repo.json`, or a GitHub repository page (`https://github.com/owner/repo/tree/branch`) — Yomu locates the index automatically.
- Tap an **"Add to Mihon"** / **"Add to Tachiyomi"** button on a repository website (`mihon://extension-store?url=…` or `tachiyomi://add-repo?url=…`) — Yomu opens directly with a confirmation dialog.

Both legacy JSON (`index.min.json` + `repo.json`) and index v2 (protobuf or JSON, gzipped) formats are supported. Like Mihon, Yomu ships no third-party repository list — add only repositories you trust.

- **Available tab**: search extensions, filter by language (defaults to device language + English), view 18+ badges, and tap **Install**.
- **Installed tab**: update individual extensions or tap **Update all**, configure source settings, uninstall, or **Install from file**.

### Trust, signatures & 18+

- When you add a repository, its signing key fingerprint is remembered and extensions signed by that key are trusted automatically. If a repository's signing key changes unexpectedly, updates are blocked until you re-add it.
- Extensions installed from an APK file or external package do not load until you explicitly tap **Trust** (remembered by `package:SHA-256`).
- **18+ extensions** stay hidden until you enable **Show 18+ extensions** in settings.

### Compatibility

Yomu implements the public Mihon/Tachiyomi extension API (**lib 1.4 and 1.6**), including `HttpSource`, `ParsedHttpSource`, `ConfigurableSource`, `SourceFactory`, filters, shared OkHttp/cookies, built-in WebView Cloudflare check, QuickJS, and per-source preferences. Extensions relying on private Mihon internals are safely marked as incompatible without affecting other sources.

---

## LNReader & Yomu JS plugin repositories (`plugins.min.json`)

Add a JS plugin repository in **Catalog → ⋮ → Extensions → Repositories**. Single-file `.js` plugins run inside a sandboxed QuickJS environment with SHA-256 integrity checks and explicit user confirmation.

For custom Yomu JS book/audio plugins, add `"content": "BOOK"` or `"content": "AUDIO"` in the manifest and return download/audio links from `parseNovel(path)`:

```json
{
  "path": "/books/42",
  "name": "Example Book",
  "author": "Author Name",
  "links": [
    { "url": "https://example.org/files/42.epub", "mimeType": "application/epub+zip", "title": "EPUB" }
  ],
  "audioFeed": "https://example.org/audiobooks/42/feed.xml",
  "audioStream": "https://example.org/audiobooks/42/stream.mp3"
}
```

---

## OPDS catalogs & JSON Catalog Packs

- **OPDS**: go to **Catalog → ⋮ → Add source** and paste any OPDS URL (Calibre, Kavita, Komga, or public catalogs). Password-protected catalogs are supported — credentials are encrypted with Android Keystore.
- **JSON Catalog Pack (`catalog-pack.json`)**: a lightweight HTTPS JSON file (up to 256 KiB) bundling curated OPDS catalogs and RSS podcast feeds for one-tap installation:

```json
{
  "schema": "yomu-catalog-pack-v1",
  "name": "Open Legal Catalogs",
  "website": "https://example.org",
  "entries": [
    {
      "id": "gutenberg",
      "name": "Project Gutenberg",
      "lang": "all",
      "content": "BOOK",
      "protocol": "OPDS",
      "url": "https://www.gutenberg.org/ebooks/search.opds/",
      "description": "Free public-domain ebooks"
    }
  ]
}
```

---

## Building custom Yomu APK extensions (`source-api`)

For developers who want to write a native Kotlin source (books, novels, audio, or manga), implement `app.yomu.source.CatalogSource` or inherit from `HttpSource` (`EXTENSION_API_VERSION = 1`).

```kotlin
package com.example.yomu.ext

import app.yomu.source.*
import org.jsoup.Jsoup

class ExampleSource : HttpSource() {
    override val name = "Example"
    override val lang = "en"
    override val baseUrl = "https://example.org"
    override val content = SourceContent.MANGA // BOOK, NOVEL, MANGA, AUDIO
    override val supportsLatest = true

    override suspend fun getPopular(page: Int) = parseList("$baseUrl/popular?page=$page")
    override suspend fun getLatest(page: Int) = parseList("$baseUrl/latest?page=$page")
    override suspend fun search(query: String, filters: FilterList, page: Int) =
        parseList("$baseUrl/search?q=${java.net.URLEncoder.encode(query, "UTF-8")}&page=$page")

    private suspend fun parseList(url: String): ItemsPage {
        val doc = Jsoup.parse(getText(url), url)
        val items = doc.select(".item").map {
            SItem(
                url = it.select("a").attr("abs:href"),
                title = it.select(".title").text(),
                thumbnailUrl = it.select("img").attr("abs:src")
            )
        }
        return ItemsPage(items, hasNextPage = doc.selectFirst(".next") != null)
    }

    override suspend fun getChapters(item: SItem): List<SChapter> =
        Jsoup.parse(getText(item.url), item.url)
            .select(".chapter a")
            .map { SChapter(url = it.attr("abs:href"), name = it.text()) }

    override suspend fun getPages(chapter: SChapter): List<Page> =
        Jsoup.parse(getText(chapter.url), chapter.url)
            .select(".page img")
            .mapIndexed { i, img -> Page(i, imageUrl = img.attr("abs:src")) }

    override fun imageHeaders() = mapOf("Referer" to baseUrl)
}
```

### Packaging & manifest

1. Depend on `source-api` (`./gradlew :source-api:jar`), Kotlin stdlib, coroutines, OkHttp, Okio, and Jsoup as **`compileOnly`** (provided by Yomu at runtime).
2. Declare your source class in `AndroidManifest.xml`:

```xml
<application android:label="Yomu: Example" android:icon="@mipmap/ic_launcher" android:hasCode="true">
    <meta-data android:name="yomu.extension.class" android:value=".ExampleSource" />
    <meta-data android:name="yomu.extension.api" android:value="1" />
    <meta-data android:name="yomu.extension.nsfw" android:value="0" />
</application>
```

3. Keep a public no-arg constructor and do not obfuscate source classes.
4. For an APK repository (`index.min.json`), place APKs in `apk/` alongside the index and optionally set `"content": "BOOK" | "AUDIO" | "NOVEL" | "MANGA"`. See `modules/sources/opds/OpdsSource.kt` and `modules/sources/mangadex/MangaDexSource.kt` in the repository for full examples.
