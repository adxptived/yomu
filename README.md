<p align="right">
  <b>English</b> · <a href="guide/README.ru.md">Русский</a>
</p>

<p align="center">
  <img src="guide/branding/app-icons/yomu-mark.png" width="104" alt="Yomu">
</p>

<h1 align="center">Yomu · 読む</h1>

<p align="center">
  <b>Books, manga, light novels &amp; audiobooks — all in one Android app.</b><br>
  Free, open source, no ads, no accounts. Your library stays on your device.
</p>

<p align="center">
  <a href="https://github.com/adxptived/yomu/releases/latest">
    <img src="https://img.shields.io/badge/Download_APK-Latest_Release-8f7bd6?style=for-the-badge&logo=android&logoColor=white" alt="Download APK">
  </a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/adxptived/yomu">
    <img src="https://img.shields.io/badge/Get_it_on-Obtainium-6e56cf?style=for-the-badge&logo=github&logoColor=white" alt="Add to Obtainium">
  </a>
</p>

<p align="center">
  <a href="https://github.com/adxptived/yomu/releases/latest"><img src="https://img.shields.io/github/v/release/adxptived/yomu?label=version&color=8f7bd6&style=flat-square" alt="Latest Release"></a>
  <a href="https://github.com/adxptived/yomu/releases"><img src="https://img.shields.io/github/downloads/adxptived/yomu/total?color=8f7bd6&style=flat-square" alt="Downloads"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+">
  <a href="https://github.com/adxptived/yomu/releases/tag/nightly"><img src="https://img.shields.io/badge/nightly-APK-2b2738?style=flat-square" alt="Nightly"></a>
</p>

---

## Screenshots

| Library | Catalog | Title Details |
|:---:|:---:|:---:|
| [![](guide/screenshots/library.png)](guide/screenshots/library.png) | [![](guide/screenshots/catalog.png)](guide/screenshots/catalog.png) | [![](guide/screenshots/details.png)](guide/screenshots/details.png) |

| Reader & Dictionary | Manga Reader | Activity |
|:---:|:---:|:---:|
| [![](guide/screenshots/reader.png)](guide/screenshots/reader.png) | [![](guide/screenshots/manga.png)](guide/screenshots/manga.png) | [![](guide/screenshots/journal.png)](guide/screenshots/journal.png) |

## What Yomu does

- **Books & documents** — EPUB, PDF (margin crop, text reflow, in-file highlights), FB2, MOBI/AZW3, DOCX (with A4 page layout), TXT, HTML, read-aloud (TTS) & E-ink preset.
- **Manga, comics & light novels** — CBZ/CBR/CB7 & image folders, RTL / vertical / webtoon / dual-page spread modes, auto-split wide scans, and seamless chapter-to-chapter reading without loading screens.
- **Sources & extensions** — Built-in **MangaDex, MANGA Plus, Webtoons, GlobalComix, AComics, RanobeLib, NovelBin, Gutenberg, Standard Ebooks, LibriVox & YouTube**. Add any **Mihon/Tachiyomi extension repo** (supports `mihon://` & `tachiyomi://` links), **LNReader JS plugins**, **OPDS** (**Calibre, Kavita, Komga**), or JSON Catalog Packs. Includes global search, source migration with progress preview, Cloudflare WebView bypass, and **Mihon (`.tachibk`) / Kotatsu** backup import.
- **Offline downloads** — Download manga/novel chapters (next 1/5/10/25, unread, or all), OPDS books, podcasts & YouTube audio for offline use. **Auto-download new chapters** on library updates, **download ahead while reading**, background queue with priority & retries, parallel page downloads, CBZ packing, Wi-Fi-only mode, and auto-delete after reading.
- **Trackers** — Automatically sync chapters read, status, dates, and scores with **AniList, MyAnimeList, Shikimori, Kitsu & MangaUpdates** (for both online titles and local books). Works offline with an automatic retry queue and carries bindings over from Mihon backups.
- **Audiobooks & podcasts** — Cover-driven player with **Audiobookshelf** two-way sync, RSS podcasts, YouTube videos/playlists as chapters, ReplayGain, silence skip, sleep timer & offline downloads.
- **Dictionaries, translation & OCR** — Tap any word for offline **StarDict / DSL / JMdict / Wiktionary** definitions, translate pages or whole books (ML Kit, DeepL, LibreTranslate, OpenAI-compatible LLMs), **manga speech-bubble OCR**, SM-2 flashcards & Anki export.
- **Sync & built-in editor** — Sync progress, notes, words & files via **WebDAV, private GitHub repo, Dropbox, OneDrive, or a shared folder** (with conflict resolution). Edit EPUBs & manga archives directly inside the app.
- **Comfort & privacy** — Translucent Material 3 UI (**Yomu Glass**), AMOLED & Material You, radial long-press menu, smart shelves, ratings & tier lists, reading stats & streaks, 5 home widgets, PIN/biometrics, strict Incognito mode & English/Russian UI.

<details>
<summary><b>More details</b></summary>

- **Library & Notes:** Smart shelves (auto-updating filters), watched folders, bulk metadata editing, quote cards as images, Markdown notes for **Obsidian** & **Readwise CSV** import/export.
- **Reader extras:** Continuous whole-book pagination, custom fonts & reader presets, bilingual EPUB generator, optional DNS-over-HTTPS.
- **Built-in Editor:** EPUB metadata, covers, chapter tree, visual & HTML/CSS editing, regex find & replace; manga page reorder, rotate, crop, color adjust, spread split, recompression & `ComicInfo.xml`.

</details>

## Download

Requires **Android 8.0+**.

- Grab `yomu-vX.Y.Z-arm64-v8a.apk` for 64-bit ARM, `armeabi-v7a` for 32-bit Android on ARM or `x86_64` for emulators from the [latest release](https://github.com/adxptived/yomu/releases/latest) — checksums are in `SHA256SUMS.txt`.
- Updates work automatically via [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/adxptived/yomu) or in-app (**Settings → About → Check for updates**).
- Want bleeding-edge changes? Try the automated [`nightly`](https://github.com/adxptived/yomu/releases/tag/nightly) builds.

<details>
<summary><b>Building from source</b></summary>

Requires **JDK 17 or 21** and **Android SDK 36** (`sdk.dir` in `local.properties` or `ANDROID_HOME`, up to 4 GB RAM).

```bash
./gradlew assembleDebug     # Debug APK
./gradlew assembleFast      # Release-like optimized build (R8)
./gradlew assembleRelease   # Signed release APK (needs YOMU_KEYSTORE_* env vars)
./gradlew test              # Unit + Robolectric smoke tests
./gradlew detekt lint       # Static analysis
```

See [guide/EXTENSIONS.md](guide/EXTENSIONS.md) and [guide/TRACKING.md](guide/TRACKING.md) for extension API and OAuth tracker key instructions.

</details>

## Guides & License

[User guide](guide/USER_GUIDE.md) · [Extensions](guide/EXTENSIONS.md) · [Tracking](guide/TRACKING.md) · [Privacy](guide/PRIVACY.md) · [Changelog](CHANGELOG.md) · [Contributing](.github/CONTRIBUTING.md)

Licensed under [Apache-2.0](LICENSE) · Made by **Shinoame** ([github.com/adxptived](https://github.com/adxptived)) · Bug reports & ideas in [Issues](https://github.com/adxptived/yomu/issues/new/choose).

<details>
<summary>Third-party licenses</summary>

- **Apache-2.0** — AndroidX / Jetpack Compose, Kotlin, kotlinx.coroutines/serialization, Koin, OkHttp/Okio, Coil, Haze, Media3, Timber, Apache Commons Compress, RxJava, quickjs-java, PDFium (`io.legere:pdfiumandroid`), Mihon/Keiyoushi compat layer & built-in extensions.
- **MIT** — Injekt, Jsoup, QuickJS · **BSD-3-Clause** — PDFium · **0BSD** — XZ for Java · **SIL OFL 1.1** — Liberation & Carlito fonts · **UnRAR** — junrar (decompression only).
- **Proprietary** — Google ML Kit (optional on-device translation & OCR; an ML Kit-free flavor is planned for F-Droid).

</details>
