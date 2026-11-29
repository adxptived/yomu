<p align="center">
  <img src="branding/app-icons/yomu.png" width="104" alt="Yomu">
</p>

<h1 align="center">Yomu</h1>

<p align="center">
  <b>An Android reader for books, PDFs, comics and manga — built for people who read in a foreign language.</b>
</p>

<p align="center">
  <a href="https://github.com/adxptived/yomu/actions/workflows/ci.yml"><img src="https://github.com/adxptived/yomu/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <a href="https://github.com/adxptived/yomu/releases/latest"><img src="https://img.shields.io/github/v/release/adxptived/yomu?label=release&color=8f7bd6" alt="Release"></a>
  <a href="https://github.com/adxptived/yomu/releases/tag/nightly"><img src="https://img.shields.io/badge/nightly-APK-8f7bd6" alt="Nightly"></a>
  <a href="https://github.com/adxptived/yomu/releases"><img src="https://img.shields.io/github/downloads/adxptived/yomu/total?color=8f7bd6" alt="Downloads"></a>
  <br>
  <a href="#license"><img src="https://img.shields.io/github/license/adxptived/yomu?color=8f7bd6" alt="License"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?logo=android&logoColor=white" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Kotlin-2.4-7f52ff?logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/Compose-Material%203-4285f4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/ads%20%26%20telemetry-none-3fb950" alt="No ads, no telemetry">
</p>

Tap any word to see it in a dictionary, translate sentences and pages, save words with their context and repeat them with flashcards. Yomu also includes a full book and manga editor and an online catalog with extensions.

**No accounts, no ads, no telemetry.** Your library stays on your device.

## Screenshots

| Library | Catalog | Journal |
|:---:|:---:|:---:|
| [![](docs/screenshots/library.png)](docs/screenshots/library.png) | [![](docs/screenshots/catalog.png)](docs/screenshots/catalog.png) | [![](docs/screenshots/journal.png)](docs/screenshots/journal.png) |

| Statistics | Dictionary | Settings |
|:---:|:---:|:---:|
| [![](docs/screenshots/stats.png)](docs/screenshots/stats.png) | [![](docs/screenshots/dictionary.png)](docs/screenshots/dictionary.png) | [![](docs/screenshots/settings.png)](docs/screenshots/settings.png) |

| Selection | Radial menu | Filters |
|:---:|:---:|:---:|
| [![](docs/screenshots/library-selection.png)](docs/screenshots/library-selection.png) | [![](docs/screenshots/library-wheel.png)](docs/screenshots/library-wheel.png) | [![](docs/screenshots/library-filters.png)](docs/screenshots/library-filters.png) |

### Home-screen widgets

| Continue reading | Shelf |
|:---:|:---:|
| [![](docs/screenshots/widget-continue.png)](docs/screenshots/widget-continue.png) | [![](docs/screenshots/widget-shelf.png)](docs/screenshots/widget-shelf.png) |

Five widgets ship with the app: Continue reading, New chapters, Shelf, Reading streak and an audio transport with the cover and player controls. *The preview above is captured in the Russian UI; the app ships in English and Russian.*

## Features

### Reading

- All the formats you are likely to have: EPUB, PDF, FB2, MOBI/AZW3, DOCX, TXT, HTML, CBZ/CBR/CB7 comics and plain image folders.
- A comfortable library: covers, metadata, custom shelves, tags, filters, sorting, "Continue reading" and bulk actions. Tick books with checkboxes, rate them with five stars, long-press one for a circular action wheel, and hide or move the "From the catalog" row. Point the app at a folder and it keeps itself up to date. **Smart shelves** save the current filters as a shelf that new matching books join automatically.
- Text reading done properly: your own fonts, sizes and margins, light/dark/sepia/AMOLED themes, pages, chapter scroll or a **long strip** that flows into the next chapter, read-aloud with highlighting, a voice sample and a sleep timer, in-book search and table of contents.
- Manga and comics: right-to-left, vertical and webtoon modes, dual pages, zoom, image filters. Online chapters open as one window of the current chapter and its neighbours, so an ordinary chapter boundary no longer reloads the reader. PDFs: night mode, margin crop with a preview, passwords, and highlights that are saved into the PDF file itself so other apps see them too.
- Audiobooks and podcasts: a full-screen player built around the cover, chapters, bookmarks with notes, a sleep timer, speed and skip settings, **rewind on resume (off/adaptive/fixed)**, offline downloads with a whole-book/next-tracks/selected choice, **ReplayGain levelling without clipping**, metadata corrections, linked text editions and a home-screen transport widget. Sources: catalog, YouTube, RSS or a single audio link.
- DOCX gets a bonus **page layout** mode that shows the document as it will be printed: A4 pages, headers and footers, footnotes and tables.
- A profile with your reading time, streaks, achievements and detailed statistics by day, hour and weekday.

### Journal and widgets

- The **reading journal** opens on the last book or audiobook: the saved chapter or page, today's goal and the streak, with history, statistics, downloads, notes and trackers one tap away. The blocks it shows are configurable in Settings.
- Five home-screen widgets: Continue reading, New chapters, Shelf, Reading streak and the audio transport. They follow the app theme, work in light, dark and AMOLED, and hide themselves in incognito.
- **AniList, MangaBaka and MyAnimeList** metadata: a match is previewed before anything is applied, with the external cover, description, characters, staff and relations for the confirmed title.

### Dictionaries and translation

- Tap a word while reading to get its definition instantly — offline, thanks to bundled-format dictionaries (StarDict, DSL, JMdict, Wiktionary dumps).
- Translate a selection, a paragraph or a whole page: offline translation on the device (ML Kit) or online (Google, DeepL, LibreTranslate or your own OpenAI-compatible endpoint).
- Translate an entire book or build a bilingual edition with the original under each paragraph.
- OCR translates manga pages: speech bubbles are detected, translated and typeset right into the image.

### Words and notes

- Save words in one tap with the sentence they appeared in, then review them with spaced repetition (SM-2) until they stick. Export to CSV or Anki.
- Highlight in five colors, write Markdown notes with #tags, drop bookmarks, export quotes as shareable images.
- Everything is searchable and exports to Markdown (Obsidian-friendly), JSON, HTML, TXT and Readwise CSV.

### Editor

- Books: edit metadata and covers, restructure chapters, fix text and styles visually or in source mode, run regex find & replace, clean up typography, translate selected chapters.
- Manga: reorder, rotate and crop pages, fix colors, split spreads, recompress archives, edit ComicInfo.xml, and translate pages via OCR with typesetting.
- Works on a copy of the book until you decide to save.

### Catalog and downloads

- Built-in sources: OPDS (Project Gutenberg, Standard Ebooks, your Calibre/Kavita/Komga), Gutendex, Open Library / Internet Archive, plus novel sources RanobeLib and NovelBin.
- **Mihon/Tachiyomi extensions**: install sources from any extension repository, or use the five built-in ones (MangaDex, MANGA Plus, Webtoons, GlobalComix, AComics).
- Import your whole library from a Mihon/Tachiyomi backup, track titles with Shikimori, AniList, MyAnimeList, Kitsu and MangaUpdates.
- A download queue with pause and priorities, auto-download of new chapters, "download while reading" and full offline reading.

### Sync between devices

- Backups (manual and scheduled) with category manifests, an explicit merge or replace choice and a journaled restore that can be undone; sync through your own WebDAV server, a private GitHub repository or a shared folder: progress, highlights, notes, bookmarks, words, the online library, per-book reader/audio settings, ratings, favourites and podcast subscriptions — and, optionally, the book files themselves. Unknown sync categories from a newer client are carried through untouched.
- Conflicts are resolved by you, in the app: changed files, edited image folders and book deletions appear on a dedicated "Sync conflicts" screen with clear actions. Changed copies are never overwritten or deleted silently.
- Source migration starts with a preview: every chapter match has a confidence, ambiguous and missing chapters are listed, and page numbers are transferred only within the same release.

### Comfort

- Dark (default), light and AMOLED themes, ten accent colors plus a custom one, or Material You; an adaptive launcher icon that follows the system theme on Android 13+.
- PIN or biometric lock, incognito mode, English and Russian interface, phones and tablets, error log for bug reports.
- Optional **DNS-over-HTTPS**, a scoped "clear site data" and a privacy contract that hides content on the lock screen in incognito.

## Download

Requires Android 8.0+.

- Get an APK from the [latest release](https://github.com/adxptived/yomu/releases/latest): `yomu-vX.Y.Z-arm64-v8a.apk` for phones and tablets, `yomu-vX.Y.Z-x86_64.apk` for emulators and x86 devices. Checksums are in `SHA256SUMS.txt`.
- Updates are built in: **Settings → About → Check for updates** downloads the APK for your device, verifies its SHA-256 and opens the installer. An optional daily check shows a dot on the Settings tab when a new version is out.
- Nightly builds from the latest `main` are also available.

Every release is signed with the same key, so updates install over each other. If your current copy came from a different key, Android will ask for a one-time clean install — make a backup first (Settings → Backup and sync).

## Building from source

Requires JDK 17 or 21 and an Android SDK (platform 36, build-tools 36). Set `sdk.dir` in `local.properties` or `ANDROID_HOME`.

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/
./gradlew assembleRelease        # app/build/outputs/apk/release/ (R8 + shrinkResources)
./gradlew assembleFast           # debug app built like a release
./gradlew test                   # unit tests + the app's Robolectric smoke test
./gradlew :app:testDebugUnitTest -Proborazzi.test.record=true   # + screenshots into app/build/outputs/roborazzi
./gradlew detekt lint            # static analysis
```

Tracker OAuth keys are optional: pass `-PYOMU_ANILIST_CLIENT_ID=…` etc. at build time (see [docs/TRACKING.md](docs/TRACKING.md)); without them users enter their own keys in Settings → Tracking.

Release signing: `assembleRelease` now refuses to build without the `YOMU_KEYSTORE_BASE64`, `YOMU_KEYSTORE_PASSWORD`, `YOMU_KEY_ALIAS` and `YOMU_KEY_PASSWORD` variables (the debug key is public and must not sign a published APK); for a local release-like check use `./gradlew assembleFast`. Published APKs are signed by CI with the repository's secret keystore. Tagging `vX.Y.Z` builds and publishes a release automatically; every green commit to `main` gets a `nightly` pre-release. See [docs/RELEASING.md](docs/RELEASING.md).

The build expects up to 4 GB of memory (`-Xmx2400m`, 2 workers).

## Extensions (for developers)

- **Mihon/Tachiyomi** extensions (lib 1.4 and 1.6) are loaded from user-added repositories — an `index.min.json`/`repo.json` URL, a GitHub page or an "Add to Mihon/Tachiyomi" link.
- **Yomu API**: implement `CatalogSource` from the `source-api` module and package it as an APK with the `yomu.extension.class` meta-data.

Details and signing checks: [docs/EXTENSIONS.md](docs/EXTENSIONS.md).

## Documentation

- [User guide](docs/USER_GUIDE.md) · [Changelog](CHANGELOG.md) · [Releasing](docs/RELEASING.md)
- [Architecture](docs/ARCHITECTURE.md) · [Decisions](docs/DECISIONS.md) · [Known limitations](docs/KNOWN_LIMITATIONS.md)
- [Extensions](docs/EXTENSIONS.md) · [Tracking](docs/TRACKING.md) · [Privacy](docs/PRIVACY.md) · [Contributing](CONTRIBUTING.md)

## License

Yomu is free software: you can use, study, share and modify it under the [Apache License 2.0](LICENSE). In short: do what you like, including commercial use, as long as the license and copyright notice are preserved; the software comes with no warranty.

Third-party components keep their own licenses:

- **Apache-2.0** — AndroidX/Jetpack Compose, Kotlin, kotlinx.coroutines/serialization, Koin, OkHttp/Okio, Coil, Timber, Apache Commons Compress, RxJava, quickjs-java, PDFium (via `io.legere:pdfiumandroid`); the `compat/tachiyomi` compatibility layer and the built-in extensions are Mihon/Keiyoushi code (see the NOTICE files).
- **MIT** — Injekt, Jsoup, QuickJS.
- **BSD-3-Clause** — PDFium's original C library.
- **0BSD** — XZ for Java.
- **SIL OFL 1.1** — the Liberation and Carlito fonts used by the DOCX page layout.
- **UnRAR license** — junrar: decompression of RAR archives is permitted, creating RAR archives is not.
- **Proprietary** — Google ML Kit (offline translation, language identification, OCR) ships under Google's own terms; an ML Kit-free flavor is planned for F-Droid (see [KNOWN_LIMITATIONS](docs/KNOWN_LIMITATIONS.md)).

## Author

**Shinoame** — [github.com/adxptived](https://github.com/adxptived). Bug reports and ideas are welcome in [Issues](https://github.com/adxptived/yomu/issues/new/choose).
