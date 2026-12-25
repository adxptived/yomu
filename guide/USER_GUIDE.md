<p align="right">
  <b>English</b> · <a href="USER_GUIDE.ru.md">Русский</a>
</p>

# Yomu User Guide

**Yomu** (読む) is an all-in-one Android reader for books, PDFs, comics, manga, light novels, and audiobooks — with offline dictionaries, translation, OCR, online catalogs, trackers, cross-device sync, and a built-in editor.

---

## First launch

1. **Welcome** — quick overview of Yomu's main features.
2. **Book folders** — pick one or more folders on your device so Yomu imports existing books and watches for new files (interval configurable in **Settings → Library**). You can skip this and import files manually anytime.
3. **Translation language** — choose the target language for word lookups and page/book translation.
4. **Notifications** — optional permission used for download progress, new chapter/episode alerts, and vocabulary review reminders.

---

## Library

- **Supported formats**: EPUB, PDF, FB2 / FB2.ZIP, MOBI / AZW3, DOCX, TXT, HTML, CBZ / ZIP, CBR / RAR, CB7 / 7Z, image folders, and audio formats (MP3, M4A / M4B, AAC, OGG / Opus, FLAC, WAV).
- **Import**: tap **+** (files or folder), or use **Open with Yomu** / **Share** from other apps. Choose whether imported files are **copied** into Yomu's storage or **linked** in place.
- **Tabs**: **All**, **Online**, and your own custom tabs (**+** creates a tab; one tab can hold both local books and online titles). Long-press a tab to rename, reorder, or delete it.
- **Filters, sorting & Smart shelves**: filter by media type, reading status, tags, and language; sort by title, author, date added, last read, or progress; switch between grid and list layouts. Tap **Save shelf** to turn any filter combination into an auto-updating smart shelf.
- **Continue reading**: appears at the top of **All** with your latest book or unread online chapter, plus a carousel of recent reads.
- **Shared favorites**: starring a title stays in sync across both Library and Catalog.
- **Long-press radial menu**: hold any book or title to open a radial wheel of quick actions (read, details, rate, favorite, status, tabs, select, delete). Drag to an action and release, or hold without dragging to tap. Customize the style and actions in **Settings → Long-press menus**.
- **Bulk actions**: multi-select books to move to tabs, mark finished, delete, or **batch-edit metadata** (authors, series & numbering, language, publisher, status, tags).
- **Home widgets**: 5 widgets including **Continue reading**, **Audiobook player**, reading stats, and quick library access.

---

## Reading

### Books & documents (EPUB, FB2, MOBI/AZW3, DOCX, TXT, HTML)
- **Navigation**: tap left/right edges to turn pages (or use volume keys), tap center for the translucent reader menu (**Contents**, **Search**, **View**, and **⋮**). Swipe gestures open or dismiss reader panels smoothly.
- **Whole-book pagination**: reflowable books open as a single continuous document with exact page numbers and seamless turns across chapter boundaries. Also supports **Scroll chapter** and **Long strip** modes.
- **Appearance & presets**: customize font, spacing, margins, alignment, hyphenation, brightness, custom themes, independent control bar themes, and an **E-ink preset**. Save presets globally or per book.
- **Word documents (DOCX)**: reflows like an EPUB by default, or switch to **Page layout (A4)** (**⋮ → Page layout**) to view tables, margins, headers, footers, and footnotes as printed.
- **Read-aloud (TTS)**: built-in text-to-speech with sentence highlighting, speed/voice controls, and a sleep timer.

### PDF
- Single-page, scroll, or dual-page modes; pinch/double-tap zoom with one-tap **Fit the page** reset; margin crop; night inversion; simplified **text reflow** for multi-column documents; thumbnail **Pages** grid with bookmarks; password support.
- **In-file highlights**: highlights and underlines are saved directly inside the PDF as standard annotations (visible in other PDF readers), without altering original content. Toggle in **Settings → Manga and PDF**.

### Manga, comics & webtoons
- **Reading modes**: left-to-right, right-to-left, vertical, **webtoon** (continuous strip with configurable side margins/gaps), and **dual-page spreads** with automatic wide-scan splitting.
- **Seamless chapter window**: online chapters preload their neighbors so swiping past the last page transitions smoothly into the next chapter without a loading screen.
- **Image controls**: brightness, contrast, grayscale, invert, margin crop, gentler double-tap zoom, custom tap zones, and volume-key paging.
- **Long-press menu**: hold any manga page to translate (OCR), save, share, copy text, bookmark, add a page note, or set as cover.

---

## Catalog, sources & extensions

Open the **Catalog** tab to browse **Discover** (rotating spotlight, cached feeds, recent releases) and **Sources**.

### Built-in sources
- **Manga & comics**: MangaDex, MANGA Plus by SHUEISHA, Webtoons.com, GlobalComix, AComics.
- **Light novels**: RanobeLib (RU), NovelBin (EN).
- **Books**: Project Gutenberg, Standard Ebooks, Feedbooks, ManyBooks, Google Books, Open Library / Internet Archive.
- **Audiobooks**: LibriVox, YouTube, plus local folders.
- Unused built-in sources can be hidden or removed anytime.

### Adding more sources & extensions
Go to **Catalog → ⋮ → Extensions** (or **⋮ → Add source**):
- **Mihon / Tachiyomi extension repositories**: paste any repo URL (`index.min.json`, `repo.json`, or GitHub link), or tap an "Add to Mihon/Tachiyomi" link (`mihon://` or `tachiyomi://`) in your browser.
- **LNReader & Yomu JS plugins**: add JS plugin repositories for light novels, books, or audio.
- **OPDS catalogs**: connect self-hosted **Calibre, Kavita, Komga**, or public OPDS feeds (including password-protected servers — passwords are encrypted with Android Keystore).
- **JSON Catalog Packs**: install curated bundles of OPDS catalogs and RSS podcast feeds in one tap.
- **Direct link wizard**: paste or share any catalog, RSS podcast, or audio link and Yomu detects it automatically.
- **18+ content**: hidden by default until you enable it in settings; adult titles carry clear 18+ badges and separate tag filters.

See [EXTENSIONS.md](EXTENSIONS.md) for details on extension repositories, signing trust, and custom extensions.

### Browsing, search & migration
- **Languages**: defaults to your device language and English; use the searchable language picker to enable others.
- **Source filters & tags**: include (✓) or exclude (⛔) genres and tags, pin favorite filters, and switch between grouped, grid, chip, and list tag views.
- **Global search & migration**: search across all enabled sources at once. Pick any result to **migrate** a title from one source to another with a full chapter-matching preview (exact, likely, to-review, and missing chapters) while preserving your reading progress and tabs.
- **Chapter list**: clean reading-order numbering, scanlation group filter, **One chapter version** deduplication, multi-select, and chapter swipe gestures.
- **Cloudflare**: when a site requires a browser check, Yomu opens its built-in browser so you can pass the check and continue seamlessly.
- **Backup import**: import your existing library, read chapters, categories, repositories, and tracker bindings directly from **Mihon / Tachiyomi** (`.tachibk` / `.proto.gz`) or **Kotatsu** (**Settings → Backup and sync**).

---

## Offline downloads

- **Manga & novel chapters**: on any title page, tap **Download** to grab the next 1, 5, 10, or 25 chapters, all unread chapters, a custom count, or the entire series (automatically picking your chosen scanlation group).
- **Books & audio**: OPDS books download directly into your library. Online audiobooks (YouTube, podcasts, catalog streams) can be downloaded in full, **Next N tracks**, or **Selected tracks**.
- **Automatic downloads** (**Settings → Downloads and storage**):
  - **Download new chapters** automatically when library update checks find new releases (up to hourly checks).
  - **Download while reading** to prefetch the next 2–10 chapters ahead.
  - **Auto-delete read chapters** to reclaim storage automatically.
- **Queue & reliability**: manage everything from **Activity → Downloads** or **Catalog → ⋮ → Downloads**. Reorder titles to the top, pause/resume, pack chapters into CBZ, configure parallel page downloads (1–6), enable **Wi-Fi only**, and rely on automatic retries if the connection drops or storage runs low.
- **Storage manager**: inspect space used by books, downloads, covers, and caches in **Settings → Downloads and storage** and clear caches safely.

---

## Audiobooks & podcasts

- **Local audiobooks**: import audio files, ZIP archives, or folders (**Folder as one book** turns tracks into chapters). Reads embedded M4B/MP3 chapters and `cover.jpg`.
- **Audiobookshelf**: connect your **Audiobookshelf** server for two-way listening progress sync, authenticated covers, and direct streaming.
- **Podcasts & YouTube**: subscribe to RSS/Atom podcasts (with optional **new episode notifications**), or paste/share any **YouTube** video, playlist, or channel (YouTube timestamps and playlist items become chapters; supports both audio and in-player video playback).
- **Player controls**: cover-driven player with floating translucent mini-player, speed `0.5×–3.0×`, **Skip silence**, **ReplayGain** loudness leveling, **Adaptive rewind on resume** after long pauses, sleep timer (with fade-out or end-of-chapter), audio output switcher (speaker / headphones / Bluetooth), lock-screen & headset controls, and **Link a text edition** to jump between audio and text versions of a book.

---

## Dictionaries, translation & manga OCR

- **Tap-to-define**: tap any word in a book to view offline dictionary definitions, pronunciation, translation, and save the word with its context sentence.
- **Offline dictionaries** (**Dictionary → Import**): supports **StarDict** (`.ifo/.idx/.dict(.dz)`), **ABBYY Lingvo DSL** (`.dsl`/`.dsl.dz`), **Wiktionary JSON/JSONL** (kaikki.org), and **JMdict XML**. Enable, disable, and reorder multiple dictionaries.
- **Translation engines** (**Settings → Translation**):
  - **Offline**: Google ML Kit (downloadable language packs).
  - **Online**: Google Translate, DeepL (API key), LibreTranslate (custom server), or any **OpenAI-compatible LLM** (custom URL, model, and prompt).
- **Book & chapter translation**: translate an entire book or selected chapters into a translated copy or a **bilingual EPUB**.
- **Manga OCR**: recognize and translate speech bubbles directly on manga pages — either on the fly in the reader or baked into pages inside the built-in editor.
- **Vocabulary & flashcards**: review saved words using **SM-2 spaced repetition** (word → translation, translation → word, cloze), daily goals, and **Anki / CSV** export.

---

## Activity, ratings, tier lists & notes

Open the **Activity** tab for your reading overview:
- **Continue reading**, **Today's goal**, **Last 7 days** chart, streaks, reading heatmap, reading speed, milestones, and full reading **History**.
- **Ratings & Tier Lists**: rate any book, manga, or audiobook using your own rating scale and arrange titles into custom **tier lists**.
- **Notes, highlights & bookmarks**: write Markdown notes with `#tags`, browse highlights across all books, generate shareable **quote image cards**, and export/import via **Markdown (Obsidian)**, **Readwise CSV**, JSON, HTML, or TXT.
- **Trackers**: view and refresh all titles bound to **AniList, MyAnimeList, Shikimori, Kitsu, and MangaUpdates**. See [TRACKING.md](TRACKING.md).

---

## Built-in editor

Open any local book card → **Edit**. All edits happen in an undoable draft until you save (replace original or save a copy).
- **EPUB**: edit metadata, covers, chapter order/splits/merges, table of contents, **visual rich-text chapter editor**, HTML/CSS source with validation, regex find & replace, text/style cleanup, and images.
- **Manga / comics**: page grid with reorder, rotate, delete, insert, cover selection, auto/manual margin crop, color correction, spread split/merge, OCR page translation & typesetting, recompression, and `ComicInfo.xml`.

---

## Backups & cross-device sync

- **Backups** (**Settings → Backup and sync**): create full or selective backups (books & progress, annotations, words, catalog & tracking, sessions, settings, files) with scheduled auto-backups and pre-restore archive verification. Restore in **Merge** or **Replace** mode.
- **Cross-device sync** (**Settings → Sync**): sync progress, statuses, tabs, highlights, notes, bookmarks, saved words, settings, ratings, online library, and optionally book files via:
  - **WebDAV** (Nextcloud, ownCloud, Yandex Disk, Koofr, NAS)
  - **Private GitHub repository** (OAuth device flow or fine-grained token)
  - **Dropbox** & **OneDrive**
  - **Shared folder** (Syncthing, Drive, etc.)
- **Conflict resolution**: if a book file or folder changed on two devices, Yomu pauses safely and lets you pick which version to keep in **Sync conflicts** — nothing is silently overwritten.

---

## Appearance, network & privacy

- **Yomu Glass & themes** (**Settings → Appearance**): translucent frosted Material 3 UI, optional vivid glass tint, cover-tinted accents, light/dark/system themes, **Pure black** AMOLED mode, **Material You** dynamic colors, custom accent sliders, and 7 selectable app icons.
- **Network & data saver** (**Settings → Network and traffic**): **Wi-Fi only**, mobile **Data saver**, cover blocking on mobile data, ask-before-reading prompt, built-in traffic meter, and optional **DNS-over-HTTPS**.
- **Privacy & security** (**Settings → Privacy and security**): PIN / biometric lock, hide content in Recents (blocks screenshots), and strict **Incognito mode** (pauses history, stats, search memory, and quick sharing). See [PRIVACY.md](PRIVACY.md).

---

## Troubleshooting

- **Error log**: **Settings → Advanced → Error log** keeps the last 50 crash reports locally. Share a log in [GitHub Issues](https://github.com/adxptived/yomu/issues/new/choose) if you hit a bug.
- **WebView unavailable**: the EPUB reader, visual editor, DOCX page layout, and Cloudflare checks use Android System WebView — install or update it from your app store and tap **Retry**.
- **Book file moved**: if a linked file was moved on disk, tap **Specify the file** to re-link it while keeping all progress and notes.
- **Offline translation / OCR unavailable**: make sure the language pack is downloaded in **Settings → Translation**. On devices without Google Play Services, ML Kit features are unavailable while offline dictionaries and online translation engines work normally.
