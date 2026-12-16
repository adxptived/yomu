# Decisions

One line per decision. Format: **what was chosen** — why / how it differs from the plan.

## Stack and architecture

- **Schema 21 adds translation glossary values, progress-count snapshots and repository kinds through explicit Room migration 20→21** — legacy rows retain safe defaults and no destructive fallback is used.
- **Translation shielding is pure domain logic** — links, email and optional long numbers are masked before online translation, glossary markers are restored after translation, and the rule fingerprint participates in cache identity.

- **Koin 4 instead of Hilt** — no kapt/ksp DI generation, faster builds of a multi-module project; ViewModels with parameters via `parametersOf`. No Hilt R8 rules needed.
- **A custom EPUB engine (WebView + CSS columns + a JS bridge) instead of Readium** — Readium Kotlin pulls heavy dependencies and a complicated navigator license; a custom engine is easier to integrate with the floating selection panel, tap-dictionary and paragraph translation. The project license stays Apache-2.0.
- **FB2, TXT, HTML, DOCX, MOBI/AZW3 are converted to EPUB at import** — one text engine instead of five; the original file is kept, the converted copy lives in `files/converted/`.
- **PDF — `io.legere:pdfiumandroid` (PDFium)** — faster and more stable than `PdfRenderer`, with a text layer for search/selection and password support.
- **Manga: CBZ/ZIP and CB7 — Apache Commons Compress, CBR — junrar; an image folder — via SAF.**
- **Offline translation — ML Kit Translation, language ID — ML Kit Language ID, OCR — ML Kit Text Recognition (Latin, Japanese, Chinese, Korean).** Models are downloaded on the user's request.
- **Online translation: Google (the public translate.googleapis.com endpoint), DeepL (own key), LibreTranslate (own server), any OpenAI-compatible LLM (own URL/key/model).** Keys are stored only by the user.
- **Online dictionary — dictionaryapi.dev (en) and Wiktionary REST**; offline — StarDict, DSL, JMdict, Wiktionary (kaikki JSONL) imports into Room FTS.
- **Room + FTS4** for the library, annotations, words, dictionaries and the catalog; **Paging 3** for large lists (library, catalog).
- **DataStore (Preferences)** for settings; complex values (reader settings, selection panels) are JSON via kotlinx.serialization.
- **WorkManager** for folder scans, downloads (foreground dataSync), the chapter-update check, auto-backup, sync and reminders.
- **Coil 3 + OkHttp 5** for covers and pages; **telephoto** for manga page and image zoom.
- **Navigation Compose with type-safe routes (`@Serializable`) + Material 3 `NavigationSuiteScaffold`** — a bottom bar on phones, a rail on tablets.
- **One `MainActivity` (singleTask)**, all screens are Compose; VIEW/SEND/PROCESS_TEXT intents are handled by `MainViewModel`.
- **Shared glass controls** — toolbars share one blurred backdrop where content scrolls behind them. Static bars and popup windows use solid surfaces. Navigation and toolbar selections use neutral contrast, leaving accent colours for content and status.
- **Search motion** — animate the glass behind a fixed-width input so text stays readable. The separate close button exits search, Clear edits the query and reduced motion skips the reveal.
- **Glass motion tokens stay in `core:ui`** — search, press, selection, menu, navigation and reduced-motion timing are shared by components and shells instead of being redefined in features.
- **Unified `GlassEase` navigation, tab and hierarchical deck motion** — top-level tab switches (`TabsHost`), app-wide route classes (`YomuNavHost`) and nested `Settings`/`Activity` sections (`HierarchicalDeck` with `SeekableTransitionState` predictive back) share `YomuMotion` curves and own per-page scaffolds/top bars so header changes never jump exiting content.
- **Cover-derived accent colors are opt-in and radial wheel ring labels default to concise 1–2 word forms** — `CoverTheme` keeps the user's app accent on details/player screens by default (with an Appearance switch to enable cover tinting), while `RadialMenu` defaults to short labels and allows icons-only or full text in settings.

## Catalog and extensions

- **External metadata matching is a full-screen route reusing the title ViewModel** — previews never write, and a successful save returns to the same title or pane.
- **Title tags are measured into two rows** — a searchable sheet preserves the full normalized list without crowding out chapters.
- **A custom `source-api` + a Mihon/Tachiyomi extension compatibility layer (`compat/tachiyomi`, since 1.1.0)** — the public extension API (`eu.kanade.tachiyomi.*`, lib 1.4/1.6) is ported from Mihon (Apache-2.0), so unchanged extension APKs load as is; each source is wrapped into a `CatalogSource` (`TachiyomiSource`) and the rest of the catalog works with one API. Custom extensions can still be written against `app.yomu.source.*`.
- **Built-in extensions — unchanged Keiyoushi APKs in `assets/extensions`**: copied to a private folder at startup and trusted only for their own package and signing key. Official platforms and open catalogs were chosen (MangaDex, MANGA Plus, Webtoons, GlobalComix, AComics); each was verified with a live test, a failing one (Comikey) is not included. Yomu ships no third-party repository lists — like Mihon.
- **A source with the same id from an extension replaces the built-in one** (MangaDex) — favorites and progress survive the transition.
- **User-Agent: `Yomu/<version>` for the MangaDex API** (the API answers a protection HTML page to a browser UA), a browser UA for extensions, as in Mihon. HTML instead of JSON → `WebViewRequiredException`.
- **Default catalog languages — the device language and English** (as in Mihon): built-in extensions offer over a hundred language variants; global search uses the same filter.
- **Extensions: installed APKs with the `yomu.extension.class` meta-data + APKs from repositories in a private folder (DexClassLoader).** Every new signature requires explicit user trust.
- **`QUERY_ALL_PACKAGES`** — needed to find installed APK extensions on Android 11+. For a Google Play release this permission must be justified or replaced with `<queries>` for specific packages.
- **Built-in sources: OPDS (Project Gutenberg, Standard Ebooks, Feedbooks, ManyBooks + custom catalogs), Gutendex, Open Library/Internet Archive, MangaDex, a local folder.**
- **Cleartext traffic is allowed (`network_security_config`)** — home OPDS servers (Calibre, Kavita, Komga) often run plain `http://` on the LAN.
- **Cloudflare/captcha — through the built-in WebView**: a source throws `WebViewRequiredException`, the WebView screen saves cookies for OkHttp.
- **LNReader JavaScript plugins run in a dedicated single-thread QuickJS host (`wang.harlon.quickjs:wrapper-android` in `:data`) with a Jsoup DOM bridge and restricted HTTP/filesystem capabilities** — `compat:tachiyomi` keeps its existing QuickJS artifact untouched for ABI compatibility, while LNReader plugins use a separate evaluator with Promise job draining, atomic revision installs/rollbacks, and isolated plugin storage/settings.
- **The catalog always opens the source showcase** — Popular and Latest shelves use the respective source feeds; trackers enrich matched source titles but do not supply standalone catalog results.
- **Source shortcuts restore browsing context; shelf actions open that exact feed from its beginning** — an old search or scroll position must not replace the selected collection.

## The DOCX page layout

- **A custom DOCX → HTML converter with page geometry + `paginate.js` in a WebView** — Chromium breaks the lines itself, the script lays blocks into pages (headers and footers, footnotes, repeated table headers, keep-with-next, breaks). LibreOffice/PDF rendering on-device is too heavy. The result is cached in `cacheDir/docx-layout/<id>`.
- **Liberation Serif/Sans and Carlito fonts (SIL OFL)** — metrically compatible with Times New Roman, Arial and Calibri, so line breaks are close to Word's.
- **Paragraph spacing follows the Word rules for DOCX** (the larger of "after" and "before", as in LibreOffice's DOCX import). Verified against a LibreOffice render of a test document.
- **The mode is supplementary**: the main mode for DOCX remains the EPUB reflow (dictionary, selection, notes, TTS).
- **Both DOCX paths count decompressed parts while reading.** Each XML part may use up to 16 MiB, each embedded image up to 64 MiB, and the operation up to 256 MiB total. The page layout stages its cache until HTML and media are ready.

## History and statistics

- **History is built from reading sessions (`reading_sessions`) and the catalog's chapter history**; "remove from history" only hides sessions (`hidden`), statistics keep them. Computations are the pure `StatsCalculator` function (domain, covered by tests).
- **The Journal tab is now the Bento-style Activity hub (`NavTab.HISTORY` preserved internally for saved bar orders)** — pairs a live Bento Overview (continue + recent strip, today/7-day sparkline, live downloads/storage, notes & quotes counter, tracking sync, compact export dock) with overview shortcuts to History, Updates and Statistics; the page title and back affordance handle detail panes while the global floating bar remains available for top-level navigation.

## Editor

- **The editor works on a working copy (an unpacked EPUB / manga pages) with a disk undo/redo history** (`History`: before/after snapshots per step, surviving restarts). The original file changes only on "Save".
- **Non-EPUB books are saved as EPUB, manga from CBR/CB7/a folder as CBZ** (writing RAR is impossible with free libraries).
- **Manga cleaning and typesetting are not implemented** — instead there are margin crop, rotation, brightness/contrast, dual-page splitting, merging and recompression. See KNOWN_LIMITATIONS.
- **Saving is a two-phase publish (20 ноября).** Before `TaskRegistry.beginPublish` a cancel aborts and leaves the original byte-identical; once the write is claimed it moves to `appScope` and is non-cancellable — a later cancel request (or ViewModel-scope death) cannot relabel committed work as cancelled. The task stays RUNNING until the write really settles, and `SavePublisher` owns the terminal state, journal event, temp cleanup and UI outcome in one `NonCancellable` block. Implemented as a `publishing` flag on `LongTask`, not a new `TaskState`, so other exhaustive `when` branches keep compiling.

## Security and privacy

- **The PIN is stored as PBKDF2-HMAC-SHA256 (20 000 iterations, a 16-byte salt)**, biometrics via AndroidX Biometric; `FLAG_SECURE` — optional.
- **A settings secret is written only after the Keystore encrypted it (2.21.1).** A failed encryption fails the save and keeps the previous value; plaintext is never written. Reads are tri-state (empty, readable, key unavailable, key lost), and a PIN hash that cannot be opened keeps the app locked instead of silently disabling the lock. The lock screen offers a retry and, for a lost key, a reset of the app lock that clears the PIN and turns the lock off while keeping books, notes and settings — anyone holding the unlocked device could clear the app data anyway, so the reset trades a dead end for an honest door.
- **Biometric app unlock requires a strong biometric and an Android Keystore operation authorized per use.** If enrollment invalidates the key, a successful app PIN unlock allows the key to be recreated.
- **No analytics, no ads, no own server.** The network is used only by user action or a schedule the user enabled (chapter updates, sync).
- **Sync — a file in a user-chosen folder (SAF: Syncthing, Google Drive, a WebDAV documents provider)**, merging by record modification time.
- **Sync 2.0 (2.0.0) — a three-way merge against the last sync's base.** The device keeps `files/sync/base.json`: which records existed after the previous sync. A record that existed and disappeared is a deletion here (a mark in the file); a mark in the file deletes a record only if it did not change after the deletion. Without a mark nothing is deleted: an old-version file, a fresh install or a missing book erase no data. Version-2 fields have defaults, so 1.x reads the file and 2.0 reads 1.x files. WebDAV — direct OkHttp requests with `If-Match` by ETag instead of a SAF provider: WebDAV SAF providers are rare and do not allow safe overwrites.
- **Adopting a changed book publishes in the order: verified bytes → index marker → metadata → local row (2.21.1).** The upload uses a private snapshot taken before publication, so a marker never points at a version that is not on the target; the durable journal records the stage and a retry resumes instead of restarting. A book whose document came from the system picker (`content:` URI) is never rewritten in place: the other device's version is installed as a private copy in `files/synced-books` and the row is switched atomically, so a provider failure cannot truncate the user's only copy; an app-owned `file:` document is replaced through a hard-link rollback, and the previous bytes stay available until the row update commits.
- **File imports verify complete content before treating a legacy hash match as a duplicate.** A different file receives an identifier derived from its SHA-256 and byte count while existing books keep their original identifiers. File sync checks either identity against the verified bytes.
- **A failed background sync is reported by reason, not by message.** The worker classifies the failure (no connection, lost permission, refused sign-in, full target, server status, unknown) and the notification and the conflicts screen render a localized sentence from it; the exception's text never reaches them. A recorded problem is stored with addresses, user names, passwords and request tokens masked, so the file a user may share cannot carry credentials.
- **Trackers — OAuth in a browser with a `yomu://…-auth` return, tokens only in private SharedPreferences** (not in backups or the sync file). App keys are build properties, not code: an open repository does not hand out other people's keys, and a user can enter their own.
- **Queued tracking edits belong to the account that linked the title.** An account change preserves the local queue. Legacy pending edits with no known owner stay local until the user relinks the title. Sync shares title links without their account or list state.
- **PDF highlights in the file — a custom JVM PDF parser and incremental writer (`data/book/pdf`), not PDFium:** the in-app PDFium wrapper can only read, and an incremental update (ISO 32000-1, 7.5.6) leaves the original bytes untouched — signatures and foreign changes do not break, and Yomu's own update can be cut off and replaced. The reader opens the file without Yomu's update and draws the highlights itself so they do not double. The database stays the source of truth.
- **A backup is a ZIP: a JSON dump of the DB tables + settings + (optionally) book files**; auto-backups rotate the last N.
- **The visual editor's WebView has no file access (2.21.1).** The chapter, styles, images and fonts are served by a `WebViewAssetLoader` handler under `https://appassets.androidplatform.net/book/` from the book's working copy only: a path that resolves outside it, an absolute path or a type a book should not contain is refused. `allowFileAccess`, `allowContentAccess`, file-to-file access and universal access are off, network loads are blocked and navigation is cancelled; the `YomuEditor` bridge exposes only input/state callbacks and is removed before the WebView is destroyed. Other WebViews (catalog sign-in, OAuth) keep their own rules.
- **Imports are budgeted by the bytes actually read (2.21.1).** `ImportBudget`/`ImportLimits` cap a dictionary archive at 4 GiB total, 512 MiB per entry and 200 000 entries; an audiobook ZIP uses the same helper with the previous 8 GiB cap; an FB2 inside a ZIP and a dictzip dictionary are read into memory only up to 256/512 MiB. The dictionary unpacker keeps the folders inside an archive (sanitized, never escaping the work directory), so two dictionaries with the same file names no longer overwrite each other; a refusal deletes the working directory and leaves no half-imported dictionary row.
- **The backup preview and the restore act on one verified archive (2.21.1).** The preview reads the ZIP central directory or streams a large or size-less archive and returns the SHA-256 of the bytes with the format, version and category checks. Restore recomputes the hash while staging and refuses a different file before any write. The cancel button and the start of the database transaction compete for the same phase transition. Once applying starts, file publication and the database transaction finish together. Settings import and sync-state reset have separate outcomes after the data commit.
- **Cloud sync supports Dropbox and OneDrive App Folder OAuth (PKCE) with persistent encrypted auth state, token refresh rotation, chunked transfer and explicit revoked-account reporting** — tokens and pending PKCE verifiers live in encrypted settings (`privateKeys`), while cached display profile and revoked flags live in `deviceKeys` so they stay out of backups and sync files.
- **Kotatsu `.bk.zip` import and export run directly against Room DAOs in a transaction** — reading both unified and multi-entry archives, remapping known tracker service IDs (1..5) and reporting skipped or incompatible entries.

## Build and quality

- **Release: R8 + shrinkResources; signing from the `YOMU_KEYSTORE_*` environment variables, without them — the debug key** (so `assembleRelease` works locally and in CI without secrets). Since 1.1.0 published APKs are signed with a permanent key (stored outside the repository); 1.0.0 was signed with a temporary debug key, so moving to 1.1.0 requires a reinstall.
- **ABI splits arm64-v8a and x86_64** — native libraries (PDFium, ML Kit) inflate a universal APK; armeabi-v7a is not built.
- **`lint.checkReleaseBuilds = false`** — lint runs as a separate CI task, not on every release build (time and memory savings).
- **Tests: JUnit 5 for logic (domain, data, editor, OPDS), Robolectric + Roborazzi (JUnit 4/vintage) for the app smoke test with screenshots.**
- **Shared module settings are convention plugins in `build-logic`**, versions live in `gradle/libs.versions.toml`.
- **Host unit tests are disabled for `planQa` alongside `fast` and `release`** — `planQa` inherits from `fast` (minified R8 build without the debug-only Compose test manifest) and is dedicated to isolated on-device acceptance testing (`app.yomu.reader.acceptance`).

## Audiobooks

- **Media3 (ExoPlayer + MediaSessionService) for audiobooks** — background playback, notification, lock-screen and Bluetooth controls, HLS; the service owns the playlist, saves positions and resolves streams, so playback survives leaving the screen.
- **One `AUDIO` format for files, folders and `.yaudio` manifests** — a book is an audio file, a folder of tracks, or a small JSON manifest of online tracks (YouTube, feeds, catalog streams). Positions use the common `Locator` (chapter = track, offset = milliseconds), so history, statistics and progress sync work unchanged.
- **YouTube without NewPipeExtractor or yt-dlp** — they are GPL or need Python; a small InnerTube client with the JavaScript-free clients (visionOS HLS, Android VR, iOS) keeps the Apache-2.0 license. The client table lives in one place (`YouTubeClient.CLIENTS`) for updates; with a signed-in Google session the regular web client is tried after them, because it is the one that accepts the session's `SAPISIDHASH` and visitor id when the JS-less clients meet a bot check. Playlists and search use the visionOS client too: its classic renderers page to the end, while the web client’s continuations return nothing after the first page (November 2026).
- **NotebookLM through files** — no public API for personal notebooks, and Google sign-in is blocked in WebViews; downloaded or shared audio overviews import like any audio.
- **Catalog audiobooks use `SourceContent.AUDIO`** — the source list shows an "Audiobooks" badge and the filter has its own type; the audio itself is still one more acquisition-link type (`application/rss+xml`, `application/x-yomu-audio-stream`). Existing extensions compiled against the old enum keep working: AUDIO is only produced by built-in sources.
- **Offline copies live next to the manifest** — `x.yaudio` keeps its tracks in `x.files/` and records each in `AudioTrack.file`; the original address stays, so a missing copy streams again and the book stays one row. Downloads run in a per-book WorkManager job, YouTube in 10 MB ranges (its servers slow down long single requests).
- **Continue is an action beside primary navigation, not a tab** — it resumes the latest eligible local or online item, supports a configurable content scope, is hidden in incognito, and long-press opens details; the shared contrast scrim is clipped to each control, with only a progressive edge blur around them.
