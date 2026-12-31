# Changelog

All notable changes to Yomu are documented in this file. Each version lists what was added, changed and fixed.

## 3.0.9

A major upgrade for everyday reading, Library customization, tracking, and sync — with Google Drive sync, pinned favorites and flexible Library layouts, a redesigned Sources space and Tracking settings, smarter For You recommendations, richer anime and manga title pages, and a wave of new comfort tools for books, web novels, and manga.

### Added

- **Pin favorites in Library ([#79](https://github.com/adxptived/yomu/issues/79))** — Long-press any book, manga, or manhwa (or open its menu) to pin it to the top of your Library, with an optional compact card style for pinned titles.
- **Flexible Library layouts & Focus hub** — Switch between *Grid*, *Cover grid*, *List*, and *Detailed list* views, pick a *Focus hub* or *Separate sections* top block, mix local books with online titles, customize cover badges and tile details (author, progress, unread badge), and view book notes in their own *Notes* tab.
- **Google Drive sync** — Sync your reading progress, bookmarks, notes, vocabulary, and online library with Google Drive in *Settings → Sync*.
- **Eye-rest reminders & chapter peeking** — Set gentle break reminders during long reading sessions, and *Peek* at another chapter without losing your saved place.
- **One-tap highlights, read-aloud from any sentence & custom styling** — Turn on one-tap highlighting to mark sentences with a single tap, pick any sentence to start reading aloud from that spot, and add custom styling tweaks (CSS) for books and web novels.
- **Turn PDFs & web novels into EPUB** — Convert text PDFs into easy-to-read EPUB books that adapt to your screen, or save downloaded web novel chapters as a single EPUB file from the title page.
- **New manga reading options** — Place a clean blank page between chapters instead of a transition card, and adjust how much drag it takes to turn a page.
- **Solve download checks in the app** — If a site asks for a quick verification while downloading, tap *Solve* right in Downloads to finish it and keep going.
- **Hands-free extension & app updates** — Automatically update extensions in the background (with a Wi-Fi-only option), choose how extensions are installed (built-in, system installer, or Shizuku), load Tsundoku extensions with built-in crash protection, and optionally download verified Yomu updates automatically on Wi-Fi.
- **Direct tracker add, rating sync & setup guide** — Add already-read manga or novels directly to your tracker from *Activity → Tracking*, carry over or push your Yomu ratings to linked trackers, bulk-link titles by scope (*Read & rated*, *Favorites*, or *All library*), unlink a service in one step, pull ahead-of-local chapter progress back, choose your preferred tracker title language, and follow the built-in setup guide in *Settings → Tracking*.
- **Richer Shikimori, MyAnimeList & MangaBaka pages** — Title pages now show full descriptions, characters, staff, related works, and recommendations across Shikimori, MyAnimeList, and MangaBaka, with quick link copying and entry editing.
- **New audiobook widget styles & setup look** — Pick a large-cover or playback-speed layout for the Audiobook widget, tint its background with cover colors, and choose your preferred app look right during first-time setup.

### Improved

- **Redesigned Sources & Tracking workspaces** — Sources are organized into clear tabs (*Mine*, *Add*, *Update*, *Manage*) with one-tap setup for popular catalogs and better web novel plugin support; *Settings → Tracking* now groups accounts, sync options, and bulk tools cleanly with one-tap Redirect URI copying.
- **Smarter For You recommendations ([#70](https://github.com/adxptived/yomu/issues/70))** — Recommendations now combine genres across your sources, let you adjust how much each rating tier matters, exclude specific titles or genres, and browse genres much faster.
- **Polished text selection, mini-player & stats ([#77](https://github.com/adxptived/yomu/issues/77))** — Added a floating translucent text selection bar with quick *Translate* that stays out of the way of what you selected, refined the Audiobook player and floating mini-player, and added a swipeable stats row in Reading Stats.
- **Cleaner dialogs, panels & Import Report ([#71](https://github.com/adxptived/yomu/issues/71), [#73](https://github.com/adxptived/yomu/issues/73), [#75](https://github.com/adxptived/yomu/issues/75), [#76](https://github.com/adxptived/yomu/issues/76), [#78](https://github.com/adxptived/yomu/issues/78))** — Added translucent top and bottom bars to the Recommendations guide, pickers, and Update dialog ([#71](https://github.com/adxptived/yomu/issues/71), [#73](https://github.com/adxptived/yomu/issues/73)), reworked error panels and Issue Report into cleaner grouped layouts ([#75](https://github.com/adxptived/yomu/issues/75), [#76](https://github.com/adxptived/yomu/issues/76)), updated Import Report with status icons, an *Open* button, and an accented *Done* button ([#78](https://github.com/adxptived/yomu/issues/78)), and refreshed the Backup Restore preview.
- **Faster browsing & smoother tabs** — Catalog pages, chapter lists, and book info load faster, and switching between main tabs feels smoother.

### Fixed

- **Reliable backups for large libraries ([#81](https://github.com/adxptived/yomu/issues/81))** — Backups now stream data directly during creation, preview, and restore instead of loading your entire library into memory at once, fixing backup failures on large collections.
- **AniList, MyAnimeList & tracker sign-in ([#80](https://github.com/adxptived/yomu/issues/80))** — Fixed browser sign-in failing when returning to Yomu for AniList and MyAnimeList, and improved sign-in and syncing reliability for Kitsu and MangaUpdates.
- **Better access to blocked or flaky catalogs ([#74](https://github.com/adxptived/yomu/issues/74))** — Yomu now automatically tries an alternate DNS path when a network blocks a catalog, adds fallback mirrors for Project Gutenberg, keeps offline links saved, and fixes issues in built-in book catalogs, MangaDex, RanobeLib, and local folders.
- **Duplicate chapter counts & text selection bugs ([#72](https://github.com/adxptived/yomu/issues/72), [#77](https://github.com/adxptived/yomu/issues/77))** — Fixed inflated duplicate chapter counts on title pages ([#72](https://github.com/adxptived/yomu/issues/72)) and highlights getting stuck when selecting text in descriptions ([#77](https://github.com/adxptived/yomu/issues/77)).
- **More reliable YouTube audio & audiobooks** — Smoother YouTube audio playback with better automatic recovery when a connection drops or a server slows down.
- **Catalog, AniList, Library & image viewer fixes** — Fixed covers flickering on pull-to-refresh, endless loading spinners on AniList, the Details tab disappearing after unlinking a tracker, Related anime collapsing awkwardly, and memory spikes when viewing very large images fullscreen.
- **Safer file saving & updates** — Made saving files, importing books, and checking for updates more dependable.

## 3.0.8

A major performance and smoothness update — up to 14% faster cold startup, 43% less graphics memory on tabs, up to 66% faster Activity loading, up to 45% less memory in the background, and faster EPUB, PDF, and manga reading — alongside new Flashcards and Quick Actions home-screen widgets, richer multi-source book metadata, Trash recovery, Safe Mode, and 32-bit Android support.

### Added

- **Flashcard & Quick Actions widgets** — Review saved vocabulary right from your home screen with the new Flashcards widget, or jump straight into Library, Search, or your latest read with the Quick Actions widget. All home-screen widgets now support glass, clear, light, dark, and AMOLED themes with compact and expanded layouts.
- **Interactive character & staff details** — Tap any character or staff member on an AniList title page to open their full detail sheet and save their artwork directly to your gallery.
- **Trash recovery & library health checks** — Recover recently deleted books from Trash, scan your library for missing or damaged files, and repair broken downloaded chapters right inside Yomu.
- **Safe Mode & privacy-first issue reports** — If Yomu ever crashes repeatedly on launch, Safe Mode helps you recover without losing your library. When reporting a bug, you can preview anonymized diagnostic logs before sending.
- **32-bit Android device support** — Added 32-bit ARM release builds so Yomu can be installed on older Android phones and tablets.

### Improved

- **Faster app launch & smoother first run** — Cold startup is up to 14% faster, and moving through onboarding (goals, genres, and library import) into your Library is up to 45% smoother with up to 28–41% fewer frame drops.
- **Smoother tab switching & faster Activity** — Switching between Library, Catalog, Activity, and Settings uses 43% less graphics memory with 22% fewer stutters, and opening the Activity tab for the first time is up to 66% faster.
- **Silky scrolling in large libraries & steady return position** — Browsing libraries with hundreds of book covers stays smooth without sudden hitches, sorting large collections uses 96% less temporary memory, View & Sort animations are 50% smoother, translucent glass surfaces feel much lighter, and returning from Book Details or the Reader keeps your exact scroll position without jumping.
- **Faster EPUB, FB2, PDF & manga reading** — Books and chapters open more quickly, switching fonts or reading modes in EPUB and dark mode in PDF feels snappier, manga and comic archives (including folders and long webtoon strips) load pages faster, and your jump-back reading history stays saved even after closing the reader.
- **Lower memory usage & better battery life** — Yomu now frees 31–45% of its memory when you switch to another app (nearly 100 MB on large libraries), keeps cover memory usage in check for big collections, and uses less battery during background backups and audiobook playback.
- **Smoother tab swipes & refined transitions** — Swipe naturally between tabs across Library, Catalog (including the AniList tab), Title pages, and Ratings, with unified screen transitions, smoother cover animations, and refined context menus.
- **Drag-to-select chapters & swipe-to-download** — Long-press and drag across chapters on a title page to select a range at once, act on them from a new floating translucent action rail above the bottom bar, and enjoy a smoother expanding download pill when swiping individual chapters.
- **Richer, faster book metadata** — Book pages now combine descriptions, covers, and edition details from Google Books, Apple Books, Open Library, and FantLab, with faster file links and smoother animated metadata cards.
- **More reliable sources, trackers & media controls** — Automatic backoff when sources or trackers are temporarily busy, faster AniList loading, and cleaner Android 13+ media notification controls.
- **Easier library import from other readers** — Importing your library from Kotatsu, Mihon, or Tachiyomi during setup or from Library is now more convenient with clearer, localized step-by-step prompts.

### Fixed

- **Backups, sync & offline reliability** — Fixed edge cases in backup restoration, sync merging, offline download readiness, and EPUB/DOCX progress saving, with automatic safety backups before major app updates.

## 3.0.7

Full German, French, and Spanish app localizations, smart dark mode for PDF that preserves color illustrations, customizable translation context and term teaching, built-in offline manga OCR, and smoother update and navigation flows.

### Added

- **German, French & Spanish languages** — Yomu is now fully translated into German, French, and Spanish. Switch languages anytime in Settings → Appearance → App language, with localized search keywords in Settings.
- **Smart dark mode for PDF** — Night mode in the PDF reader now darkens the page and brightens text while keeping photos and color illustrations natural instead of turning them into negatives.
- **Translation context & term teaching** — Add genre, tone, or style notes to guide translations, and teach your preferred translations for character names or terms directly from the Word Lookup and Translation sheets.

### Improved

- **Built-in offline manga text recognition** — Manga OCR now works right out of the box without needing Google Play Services to download recognition models.
- **More reliable in-app updates** — Update checks now retry brief network hiccups and still resolve your device's APK download even when GitHub API rate limits apply.
- **Cleaner navigation & Activity cards** — Long tab labels in the bottom navigation bar and Activity cards automatically fit without awkward truncation or mid-word breaks across all languages.
- **Faster startup & smoother screens** — Expanded app startup optimization for the navigation bar, PDF reader, translator, dictionary, and Activity screens.

### Fixed

- **Reader & catalog polish** — Smoother EPUB and manga reader controls, tidier source link fields without layout jumps, and more consistent translucent buttons in Word Lookup and Translation.

## 3.0.6

Personalized on-device recommendations in Catalog, a major translation, manga OCR, and vocabulary review overhaul, Markdown reading and editing, new formats, Data Saver mode, and a redesigned Audiobook player.

### Added

- **For you recommendations** — A new **For you** tab in Catalog suggests titles based on your Library and reading history, computed entirely on your device. Fine-tune what gets recommended in Settings and read the built-in guide anytime.
- **Manga auto-translate & Vision translation** — Automatically translate manga pages as you read, translate complex pages with a Vision AI model, pick the OCR language, and toggle the translation overlay on or off anytime.
- **Expanded translation tools & settings** — Edit source text right inside the translation sheet, save terms straight to your Glossary, choose built-in AI provider presets, load available models, test your connection, and check DeepL quota usage in Settings.
- **Upgraded Words & spaced-repetition review** — Add custom words with images, export directly to Anki, and study with 4-level grading (*Again*, *Hard*, *Good*, *Easy*), interval previews, undo, and session accuracy summaries.
- **Markdown reading & built-in editor** — Open `.md` files in the reader or edit them directly in Yomu with a formatting toolbar, Find & Replace, draft saving, live HTML preview with interactive checkboxes, and export to Markdown, EPUB, TXT, or PDF.
- **More document & comic formats** — Import and read RTF (`.rtf`), OpenDocument Text (`.odt`), and TAR comic archives (`.cbt`) alongside your existing books and manga.
- **Edit from the radial menu** — Long-press any editable book or comic in Library to jump straight into the editor.
- **Data Saver mode** — Reduce mobile data usage by limiting background cover refreshes and heavy network activity when Data Saver is turned on.

### Improved

- **Easier offline language packs & dictionary search** — Search offline translation packs, see download sizes, select multiple packs to install or remove at once, and look up or translate words from a single search bar in Dictionary.
- **Redesigned Audiobook player** — Refreshed layout with a cleaner centered top bar, streamlined playback controls, and smoother audio output switching.
- **Unified animations & cleaner top bars** — Smoother icon transitions, consistent header alignment, and tidier selection toolbars across Library, Catalog, Reader, and Settings.
- **Clearer reader hints & tap zones** — Redesigned first-run tap-zone overlay and compact one-time hints that stay out of the way while reading.
- **Faster scrolling & snappier startup** — Smoother Library and Catalog scrolling, faster batch edits, quicker EPUB highlight rendering, and faster app launch.
- **Clearer error messages & update notes** — Helpful, plain-language diagnostics when a source or file fails to load, plus cleaner formatting in the in-app Update dialog.

### Fixed

- **More reliable downloads & offline audio** — Improved download queue retries, notification controls, and selective removal of downloaded audiobook tracks.
- **Audiobookshelf, podcasts & sources** — More dependable Audiobookshelf session refresh, podcast feed updates, catalog browsing, and built-in browser layout.

## 3.0.5

A major update bringing custom ratings and tier lists, Audiobookshelf sync, expanded catalog sources, and noticeably faster startup and navigation across the app.

### Added

- **Flexible ratings & custom tier lists** — Rate books, manga, and audiobooks with your own scale and organize titles into custom tier lists.
- **Shared favorites** — Starring a title now stays in sync across both your Library and Catalog.
- **Audiobookshelf support** — Connect your Audiobookshelf server for two-way listening progress sync, authenticated covers, and direct audio streaming.
- **Catalog Packs & expanded sources** — Import curated JSON Catalog Packs, sign in to password-protected OPDS catalogs, add Open Library from a ready-made template, and remove built-in sources you don't use.
- **Podcast episode notifications** — Turn on optional notifications to get alerted when new episodes arrive from your subscribed feeds.
- **In-app Sources Guide** — Added a built-in guide explaining how to add and manage catalogs, feeds, and extensions.
- **Reader panel gestures & control themes** — Swipe to open or dismiss translucent reader panels, and style reader controls independently from the page theme.

### Improved

- **Faster startup & snappier tabs** — Yomu opens faster, and switching between Library, Catalog, and Activity feels much more responsive.
- **Redesigned mini-player & frosted sheets** — The Now Playing mini-player is now a floating translucent pill with live background blur, paired with smoother frosted sheets, radial menus, and crossfade screen transitions.
- **4-way alert dismissal** — Swipe snackbar notifications left, right, up, or down to dismiss them quickly.
- **Smarter metadata matching** — Your manual metadata picks are now protected so delayed automatic matches never overwrite them.
- **Better source browsing & chapter swipes** — Source lists show chapter counts at a glance, chapter swipe gestures feel more natural, and extension details and the Sync Wizard each open in a single streamlined sheet.
- **Simpler tracker sign-in & refreshed Settings** — Connecting tracking accounts takes fewer steps, Settings cards and dropdown pickers are easier to scan, the built-in browser bar collapses while scrolling, and off-screen animations pause automatically to save battery.

### Fixed

- **Cleaner reader scrolling & layout** — Removed stray scroll shadows in the reader, smoothed out EPUB scrolling, improved Word (DOCX) layout, and fixed number formatting for your device language.
- **Cleaner metadata & Library lists** — Fixed duplicate metadata headers, duplicate Chinese language labels, garbled text and broken ellipses, short reading sessions displaying as `<1m`, and duplicate book entries in Library.
- **Chapter editor, offline reading & downloads** — Fixed editor state saving and toolbar glitches, offline scrolling issues, download timestamps, and misaligned source link fields.

## 3.0.4

Refinements to the translucent interface, more flexible catalog search and language picking, and important fixes for reading progress and navigation.

### Added

- **Searchable language picker** — Quickly search and pick languages in multi-language catalog sources instead of scrolling through long lists.
- **Clear search history & 18+ badges** — Clear your catalog search history in one tap, and easily spot adult titles with 18+ badges in search results.
- **Hourly update checks & vivid glass option** — Check for new chapters every hour with clear update badges, and optionally enable a more vivid translucent tint in Appearance settings.

### Improved

- **Smoother translucent controls** — Toolbars, joined Library tabs, the bottom resume button, Discover tabs, section icons, and menus now blend cleanly and respond smoothly to pull gestures.
- **Crisper cards & Settings** — Removed overlapping shadows and double borders across Settings and shared controls.
- **More comfortable tapping & clearer wording** — Standardized dialogs, arrow indicators, tap target sizes, and English interface copy across the app.

### Fixed

- **Reading progress after Incognito mode** — Fixed an issue where reading progress could stop saving after turning Incognito mode off.
- **No more duplicate entries** — Removed duplicate titles in Recently read, removed duplicate schedule icons in Catalog, and hid empty annotation filters.
- **Radial menu & Sources filter** — The long-press radial menu no longer gets clipped near screen edges, book covers no longer wrap awkwardly, and the Sources filter sheet now includes a Cancel button.
- **Reader overlays & accessibility** — Improved tap-zone labels and hint colors to match your theme, filled in blank table-of-contents rows, and prevented screen-reader focus from getting trapped behind the keyboard.

## 3.0.3

Faster catalog browsing with on-device caching, a unified search experience, storage breakdown tools, and a restored Activity tab layout.

### Added

- **Cached catalog feeds** — Catalog feeds are now cached on your device so the Catalog tab opens quickly and scrolls smoothly without reloading everything each time.
- **Storage breakdown & safe cache clearing** — See how much space books, downloads, covers, and caches use in Settings, and clear cached data safely.
- **Collapsible search in Settings & Dictionary** — A compact search bar that expands when you need it and stays out of the way while scrolling.
- **Pinned source filters & unified search** — Pin your favorite source filters and enjoy a consistent search layout across individual sources and global search.

### Improved

- **Restored Activity tab layout** — Continue reading sits at the top above your analytics, with separate Today and Last 7 days cards and a clear daily goal bar.
- **Streamlined Catalog & top bars** — The Catalog header collapses smoothly as you scroll, the Sources tab is more compact, and the reader, audiobook player, and built-in browser share a consistent top bar.
- **Calmer Incognito palette** — Softened the crimson tint and border when Incognito mode is active.
- **Metadata matching & navigation** — Smoothed out the metadata matching flow and screen navigation across the app.

### Fixed

- **Stability & built-in browser fixes** — Fixed crashes and glitches across source management, translucent WebView pages, and general navigation.

## 3.0.2

Focused stability and readability update for the reader, audiobooks, read-aloud, and catalog tag search.

### Improved

- **Smarter catalog tag search** — Adult tags are now separated from regular tags, and you can exclude specific tags from search results.
- **Cleaner Library & Catalog navigation** — Simplified Library controls, made top bar tinting optional, and smoothed out swiping between Catalog tabs.
- **Tidier Library & Dictionary details** — Compact unread chapter counters in Library and cleaner alignment for the Import dictionary button.

### Fixed

- **Reader readability & controls** — The bottom status line no longer overlaps book text, overlay bars are easier to read over bright or dark pages, duplicate chapter titles no longer appear in the top bar, and the Global chip in reader settings now responds to taps.
- **No more audio & read-aloud freezes** — Fixed pauses and unresponsiveness when starting or controlling audiobooks and Text-to-Speech.
- **More reliable files, backups & sources** — Improved handling of unusual source data, file sharing, chapter editor exports, backup restoration, audiobook chapter caching, and canceling full-text search indexing.

## 3.0.1

Flexible genre and tag browsing, YouTube video playback, gentler double-tap zoom, and tidier book cards.

### Added

- **Browse genres & tags in four layouts** — Catalog search now includes each source's genres and tags, with a quick switch between grouped, grid, chip, and list views.
- **YouTube video playback** — Watch YouTube videos directly inside the player.

### Improved

- **Gentler double-tap zoom** — Double-tapping in the reader (including webtoons) zooms in comfortably, and you can pinch anytime to adjust the scale.
- **Clearer source browsing & tidier book cards** — Titles and authors line up cleanly across cards, wide covers crop more nicely, and browsing sources shows more useful details while scrolling.
- **Safer Incognito mode** — Quick sharing actions are hidden while Incognito mode is active to prevent accidental sharing.

### Fixed

- **More reliable cover loading** — Covers load and retry more reliably across Library and Catalog cards.
- **Balanced title spacing** — Reduced awkward gaps caused by very short or very long book titles.

## 3.0.0

Introducing **Yomu Glass** — a redesigned translucent interface across the entire app, a long-press radial menu for catalog browsing, Google Books support, and major reliability and security upgrades for sync, backups, and offline reading.

### Added

- **Yomu Glass visual design** — A unified translucent interface with frosted bars, adaptive motion, and optional cover-tinted accent colors across Library, Catalog, Activity, and the reader.
- **Long-press radial menu in Catalog** — Press and hold on titles in catalog feeds, search results, and source lists to preview details and run quick actions right from the wheel; choose your preferred label style in Appearance settings.
- **Built-in Google Books catalog** — Browse and search Google Books directly from the Catalog tab.
- **Audiobook output switcher** — Switch playback between your phone speaker, headphones, or Bluetooth devices right from the player.

### Improved

- **Reorganized Activity tab** — Sections open cleanly from the Activity overview instead of a horizontal tab strip, each with its own title and Back button.
- **Full-screen metadata search with preview** — Matching external book details now opens full screen and lets you preview changes before applying them.
- **Cleaner title cards & compact search** — Title pages show up to two rows of tags with a searchable list for the rest; search fields include a separate close button and take up less space.
- **Smarter Catalog spotlight** — Spotlight titles rotate automatically, avoid repeating recently shown titles outside Incognito, include a manual Shuffle button, and separate fresh releases into their own shelf.
- **Adaptive headers** — Library and Activity titles shrink smoothly as you scroll, and Search stays within easy reach in Settings.

### Fixed

- **Readable glass bars on any page** — Translucent toolbars, bottom navigation, and the Continue button stay legible over bright covers and white pages.
- **Smooth mini-player dismissal** — Swiping down the audio or read-aloud mini-player closes it smoothly without clipping or bouncing back.
- **Safer cross-device sync** — Updated book files finish uploading before other devices are notified, and accepting a book from another device never overwrites or truncates a file picked from your phone's storage.
- **Safer backup previews & restores** — Backups are verified before the restore dialog opens, modified archives are rejected, you can cancel while preparing, and restore reports separate results for books, settings, and sync with a retry option if a step fails.
- **Stronger protection for keys, tokens & app lock** — Translation keys, sync tokens, and your PIN are only saved when device encryption is available; if the PIN cannot be read, the lock screen explains why and lets you retry or reset the lock without losing your books or notes.
- **More reliable trackers** — Queued updates stay tied to the account that linked the title, and a failed sign-in never wipes your previously saved account.
- **Protected dictionary, archive & document imports** — Corrupted or oversized dictionary archives, compressed FB2/audiobook ZIPs, DOCX, and EPUB files are caught early with clear errors instead of filling storage or crashing; a damaged dictionary no longer stops other dictionaries in the same batch from importing.
- **Accurate duplicate detection on import** — Books that share the same opening bytes and file size are compared in full so two different books are never mistaken for duplicates.
- **Safer chapter editor & clearer offline translation** — The visual chapter editor isolates the open book's working copy, and offline translation clearly separates missing language packs from failed downloads without leaving half-translated books behind.
- **Clearer sync notifications & stricter Incognito** — Canceling a sync, import, or download no longer posts an error notification; sync errors explain the cause without exposing server addresses or credentials; Incognito drops previously queued stats and hides widget content while locked.
- **Readable Journal at large text sizes** — Saved chapter names in the Reading Journal stay legible instead of being cut off when using large system fonts.

## 2.21.0

### Added

- The language of a catalog source sits on a compact chip that keeps its size at any font scale, with ML for multilingual sources.
- A downloaded chapter whose file is missing or damaged says so in the reader and offers to download it again.

### Changed

- The download queue recovers after a restart, checks every saved chapter before it counts as offline, and applies pause, resume and cancel without leaving half-written files.
- OPDS passwords are encrypted with a key from the Android Keystore and ones saved in plain text by older versions are migrated on the next start; credentials in the feed address are refused with a hint.
- System backup and device transfer no longer copy Yomu data, because an older database may still hold OPDS passwords in plain text; the in-app backup remains the way to move a library.
- Backup restore leaves the categories you did not select untouched.
- "All" in the library holds every online title even when the catalog shelf is hidden or a selection is running.

### Fixed

- A downloaded manga chapter opens without waiting for an online neighbour, and a local copy that vanished is reported instead of breaking the reader.
- Chapter totals stay the same while the chapter list filter changes.
- Editor saves are atomic, so an interrupted write cannot truncate the book.

## 2.20.0

### Added

- Reading journal: resume the last book or audiobook in one tap with the saved chapter or page, the daily goal and the streak.
- Journal shortcuts to history, statistics, downloads, notes and trackers, with section visibility in Settings.
- Empty library offers both file import and catalog search.
- Language label on source tiles.

### Changed

- Updated the Continue Reading, New Chapters, Shelf, Reading Streak and Audio widgets.
- Journal transitions and list menus follow the system reduced-motion setting.

### Fixed

- Saved position labels in the journal resolve correctly at composition.
- DOCX respects per-book scrolling settings, and switching from page layout to text works when page layout is the default.
- TTS voice preview no longer moves the reading position and stops cleanly at the end.
- Backup restore requires at least one selected category.
- Catalog labels multilingual sources as ML on the language chip.

## 2.19.0

### Added

- Catalog switch between a source grid and a list; the add-source button and filters wrap on small screens with large text.
- Reorganized settings home with theme previews, readable accent labels and search shortcuts.
- AniList, MangaBaka and MyAnimeList as metadata providers, with separate defaults for manga and novels and a match preview before applying.
- AniList and MyAnimeList title pages open from a tracked title, including linked local books; AniList shows characters, staff and recommendations.
- Tracker suggestions built from confirmed metadata, with snooze and dismiss.
- Catalog banner for a newer release; the update check keeps the last known result through network errors and selects an APK for the device architecture.
- Chapter-check reports with totals and skip reasons; automatic checks can use unread and publication-status filters.
- Continue Reading and New Chapters adapt to their available space; New Chapters has a compact count tile and opens the updates feed from its header.

### Changed

- Press feedback is quicker and stays within the tapped control; reduced motion removes scaling and settings transitions.
- Progress alignment verifies live tracker records and keeps progress recorded further ahead.
- Restored frosted reading controls and refined the reader quick settings.

## 2.18.0

### Added

- First-start wizard with theme, accent and OLED choices and a backup restore step that previews the archive before writing.
- Profile continues the last book or chapter, offers library and catalog actions on a fresh install and charts the last seven days.
- "View the chapter" opens a chapter without moving saved progress; "Continue from here" resumes normal reading.
- Seek preview for the bottom slider and the side navigator, sourced from the local or cached copy.
- Multi-select in the manga and PDF page grid with save to a system folder.
- Configurable bottom reading bar with chapters, search, display, bookmark and auto-scroll; the More sheet keeps every command.
- Duplicate check when adding a manga or novel, comparing source, chapters, progress, shelves and the last chapter.
- "Find a replacement" for failing sources and 404/410 answers, leading to the same migration preview.
- Saved filter templates per source: save, apply by chip and delete, with a warning when a template no longer fits.
- AniList search without an account; a confirmed match shows the external cover and description with change and restore actions.
- Explicit AniList relations with covers: sequel, prequel, side story, spin-off and others.
- Save a downloaded chapter as a single CBZ from the Downloads screen.
- Export the online library to a Mihon/Tachiyomi `.tachibk` file.
- Storage shows and clears converted files and downloaded chapters separately.
- Reading streak and Shelf widgets.

### Changed

- Adjacent and continuous reading can skip fractional chapters.
- Discord Rich Presence stays off by default as a beta experiment.

## 2.17.0

### Added

- Transparent top and bottom reading bars across EPUB, DOCX, PDF and manga, on by default and switchable in the reader or reading settings.
- Shared tint and translucency for the top and bottom app bars, including the no-blur fallback.
- Catalog shortcut to reveal installed 18+ sources hidden by Safe mode.
- Themed launcher icon with the Yomu symbol; updating restores the launcher entry if an older icon choice disabled it.

### Fixed

- Settings migration preserves a saved 18+ choice and uses the current default when none was saved.

## 2.16.0

### Added

- Installed extension packages are listed with built-in sources again; packages installed by another app or from a removed store are trusted once on the first scan.
- Extensions downloaded from a store record their signer, so removing the repository no longer makes them untrusted.

### Changed

- Removed the "Installed extensions not in the list" card; sources are ordinary catalog rows with language, kind and 18+ badge.
- Top and bottom bars are transparent on every screen with one frosted backdrop and a translucent no-blur fallback.
- The new Yomu icon replaces the four colour variants, their drawables and launcher aliases.

## 2.15.0

### Added

- Installed extension packages whose sources are filtered out or not loaded stay visible with the reason and a working action.
- Extension details explain every unavailable source: untrusted package, load failure, duplicate source ID or the safe-content setting.

### Changed

- Library All keeps online manga and novels when the catalog shelf is hidden and counts them on the All tab.
- The manga and comics filter matches online manga by content type; Select all includes visible online entries.
- Manga title pages use the book card layout with a poster cover, one Start/Continue action and saved progress in the header.
- Chapter badges show the source's own numbers, including split chapters; long gaps state how many numbers are hidden.

## 2.14.0

### Added

- Source availability check from the long-press menu, with WebView verification when the site needs it.
- Installed extensions refresh when a package is added, replaced or removed.
- Global search keeps ready results while another source times out and retries the failed source on its own.

### Changed

- Source rows wrap their secondary line instead of cutting it; the update plan keeps the day header visible with a boundary between days.
- A source search keeps loaded pages when the next page fails.
- On wide windows the details pane marks the book it shows and the list stays beside it.
- Returning from a book or another tab restores the shelf scroll position; the last row scrolls above the floating bar and still takes taps.
- The floating navigation pill and top bars use a real glass backdrop with a specular edge and a dense fill without blur.

## 2.13.0

### Added

- Catalog opens from first launch; sources can be found by name or language, hidden sources revealed and filtered search matches opened without resetting saved filters.
- Sources open from extension details, including sources without a settings page.
- Catalog titles open from a linked download in the queue.
- Saved chapter or page and progress appear next to the reading button in book details.
- Text size and line spacing change together in reader settings, and the preview follows the Android font scale.
- Skip backward and forward beside the play button; the mini-player shows the sleep timer.
- Clear search or filters from an empty library, history or annotation view.

### Fixed

- Failed sources stay visible in global search for individual retry.
- File loading errors have their own retry state.
- The catalog check plan labels today and tomorrow.
- Choice tiles wrap at larger system text sizes; the backup preview shows the selected file name before restore.
- The crop preview in PDF settings sits above the margin controls.

## 2.12.0

### Added

- Browse and search installed sources with separate controls for language, sorting and filters; active filters clear individually and the result count stays visible.
- Connection wizard that explains HTTP errors, timeouts, DNS failures, certificate problems and invalid redirects.
- Name a custom OPDS catalog before saving; download links survive opening a book and saved credentials work for downloads from the same server.
- RSS and Atom previews show the number of playable episodes; subscribed episodes appear as audiobook chapters, including relative URLs.
- Removing a book by swiping asks for confirmation, and undo restores the book and the library count.
- Incognito hides app previews in Recents and blocks screenshots.

### Changed

- Bottom navigation stays available while browsing a source or adding one; the search action sits above the navigation bar.
- Library toolbar and import button take less space; book details put the reading action first.
- Reader quick settings dismiss with Back or a tap outside, and the floating More button opens the reader menu.
- Refined the profile, history, downloads, dictionary and settings screens.

## 2.11.1

### Fixed

- Library tabs stay visible: the edge fade that erased overflowing pills is gone and the selected tab scrolls into view.
- The sort control has a 48 dp touch target and no longer captures the gap to the grid toggle; the grid/list button switches the view.
- The overflow menu is grouped into add and sources, selection, downloads, collections and rescan, incognito and settings.
- The sleep timer shows a live countdown next to speed and bookmarks and opens the timer on tap.
- Reader search hides old hits and progress on a new query and gains a search button.
- Downloads put the queue first, with storage usage below it.
- Continue reading is a single card that resumes the book.
- Settings open with the update card and the incognito switch before the app card.

### Changed

- The catalog Sources tab opens with one "Add a source" row instead of an OPDS-only row at the bottom.

## 2.11.0

### Added

- Compact library top bar with counts on the tabs and every action kept in the overflow menu.
- Grid/list button that switches the view; the sort name flips direction with an arrow.
- Tabs scroll into view when returning from the reader, and overflow fades softly at the edge.
- Add-repository card with paste, live check, name, extension count, signing key and a single Check/Add button; popular repositories prefill and check in one tap.
- Sources entry in the library overflow menu.
- Update card reports "ready to install" for a downloaded and verified APK.
- Reader bottom row reads Contents, Search and Settings.
- Grouped reader overflow sheet with a floating button above the bottom bar.
- Radial wheel selection by sliding: press the scrim and slide, the highlighted sector runs on release and sliding back cancels.

### Fixed

- The update card and Settings dot no longer stick after an update installs, and an older stored version is never announced.

## 2.10.0

### Added

- Contents, Search and View stay in the reader bottom row and share one line on a 320 dp screen.
- Back closes the match bar, the continuation note, the back-to-page offer and the reading controls in order before leaving the book.
- Compact search bar with previous, next, all results and close after opening a result.
- Recent jumps list with chapter, page and percentage for every remembered place.
- A one-time "Continued from page N" note.
- Contents mark the current chapter and bookmarked chapters and offer a title search in long books.
- PDF and local manga page grid opens on the current page, marks bookmarked pages and can show only them.
- Fit the page in one tap in PDF, local manga and the webtoon strip; a locked zoom restarts at fit scale.
- The View panel previews font, spacing and theme on a fragment of the open page.
- Per-book scope shown in the quick panel, with "Apply as the default" for new books.
- Continue reading shows chapter or page and remaining chapters; a long press opens the details without starting the book.
- Settings search understands everyday words in Russian and English.
- Add screen starts with a link field and runs the check without choosing a type first.
- Share to Yomu opens the same screen and keeps only the URL.
- OPDS, RSS/Atom and audio are recognised from the response; a web page is offered only through the feeds it advertises.
- The result opens the saved catalogue, player or created book, and a repeated tap cannot save the same source twice.
- Distinct errors for a bad address, no network, timeout, login, browser check, rate limit and unsupported answers, each with one action; a replaced address ignores late answers and a check can be cancelled.

### Fixed

- The connection probe recognises feeds declared by a page and treats 408 and 429 as temporary failures.
- A redirect to another host no longer receives the credentials of the typed server.

## 2.9.4

### Added

- Per-host site data clear expires every known cookie name and path and reports what it found.
- Repaired download index re-attaches only real downloads and reports ambiguous or damaged files.
- Incognito replaces audiobook metadata and artwork and rewrites the loaded playlist when toggled during playback.

### Fixed

- Manga page turns follow the current slot layout after switching single pages, split and spreads.
- Split pages cut only wide scans; portrait pages are left whole.
- The E-ink flash overlay is always removed and is cancelled by a page turn.
- The per-book scope no longer claims shared settings are local; the E-ink preset writes only the open book's engine and one Undo reverts it.
- Each chapter's CSS is scoped to its own section in the whole-book document.
- The update worker runs at the shortest title interval and reschedules when a title's schedule changes.

## 2.9.1

### Added

- Update check with its own schedule: on or off, an interval per title and shelves excluded from checking.
- Updates screen reports the last check time, checked titles and new, failed or queued chapters, plus a Check now button.
- Update plan filter by shelf with an "N of M" counter.
- Updates and history feeds grouped by date or title, with long-press selection for mark read, download and remove.
- New chapters widget with covers that requests nothing from the network and hides in incognito.
- Download retry honours Retry-After across restarts without shortening the normal backoff.
- Retention preview names chapters, bytes and reasons before deleting; shelves can be protected and chosen for auto-download.
- Download index repair by stable chapter IDs, with missing files marked instead of vanishing.
- Vertical page navigator with TalkBack support and animation speed for page turns.
- Scan display: quarter turn for wide pages, smart fit up to three times, start zoom and a decode budget that never upscales.
- Split pages render, and a page opened from a spread keeps its place.
- PDF tap zones use viewport fractions; a long press on a margin opens the page menu; saving or sharing a page writes a PNG.
- Tap zones per reading mode, hardware page keys and a zone diagram in "How to control".
- E-ink preset applied as one undoable change: larger text, no animation, a contrast lift and an optional software flash.
- Chapter navigation policy: start from the saved chapter, skip read and excluded chapters and avoid duplicate releases.
- One connection wizard for adding a source, with a real check, a preview and one save.
- Podcast and RSS feeds as subscriptions with ETag, stable bindings, kept downloads and deletion reports.
- Optional DNS-over-HTTPS for Cloudflare, Google and AdGuard, with the system resolver as a fallback.
- Clear site data states its scope; adult content is a three-way choice; the User-Agent is a setting.
- Extension updates run as a batch and report "updated N of M"; trust can be revoked without deleting.
- Import report lists every file, separates damage from permission loss and retries only the failed files.
- One incognito contract across every entry point; notifications can hide their content on the lock screen.
- Error journal records a stage code and masks secrets before writing.
- Reader settings scope as "All books" and "This book" chips with the consequence written under them.
- Bulk operations preview and report the applied count; deleting owned files stays local.
- Library sorts ADDED, LAST_READ and PROGRESS read an index, and online titles are ordered off the main thread.
- The long-press wheel caps at eight sectors and offers More instead of unhittable slivers.

### Fixed

- The details card puts the description under progress and shows the real audiobook length and track count.
- One ComicInfo parser and writer serves the download and import paths.
- A library folder that cannot be read reports "temporarily unavailable" with the reason instead of deleting anything.

## 2.8.0

### Changed

- EPUB, Word, TXT, HTML and MOBI open as one paginated document, so pages cross chapters; the book is built once and cached.
- The slider, page chip and go-to-page dialog use the real laid-out pages, and chapter ticks are the measured first page of every chapter.
- Word documents are no longer cut into chapters; Heading 1 paragraphs stay in the contents as anchors.
- Reading position, contents, bookmarks, highlights, selection, dictionary, translation and read-aloud work across the page stack.
- Two-column landscape pages advance exactly one window width per turn.
- Right-to-left books render their pages through a dedicated scroller.
- The floating bar really floats over every screen with no scrim and no reserved strip.

## 2.7.0

### Changed

- Covers are cached in the app's own folder instead of the system cache and stay available offline.
- Pull to refresh also refreshes covers of the reloaded titles.
- Covers are prefetched after the first screen settles and for every loaded source page.
- Clear cache includes the picture cache.
- Covers tint pages from the new picture after a refresh.
- The long-press wheel opens exactly under the finger and covers the whole window.
- The bottom bar stays on every screen except the reader and the editor, with its own strip on non-tab screens.
- Two-pane layouts measure the real window width in split-screen and free-form windows.
- YouTube audiobooks prefer audio-only streams and keep the video track disabled.

## 2.6.0

### Changed

- Long strip reads the whole book: neighbouring chapters are fetched and inserted in both directions without reloads.
- The slider holds its place after a drag and shows chapter boundaries, reading time left and the current chapter and page.
- "Back to page N" appears only when there is something to return to and hides after a few seconds.
- The audiobook player keeps clear of the system bars and offers a full-screen zoomable cover.
- A long press on the cover opens the radial menu.
- The mini player sits above the navigation bar.
- One radial wheel is shared by the library, manga pages, text selection and the audiobook cover.

## 2.5.0

### Added

- Long-press wheel that opens under the finger, highlights the sector, runs it on release and stays fully on screen.
- One bottom bar for books, PDFs and comics with the same buttons in the same order.
- App icon choice is stored on the device and repairs a stale state with two aliases enabled.
- YouTube playback works while signed in: session cookies and signatures are sent only to the web player, while other clients run anonymously.

### Changed

- Long strip takes precedence over the Word printed-page layout, and the page layout screen gains a Text mode button.
- Calmer defaults: no brightness takeover, edge gestures and volume page turns off, navigation bar without labels.

### Fixed

- A crash when returning to the library from an empty paging snapshot.
- YouTube errors list what each client answered, and the sign-in hint appears only without a session.

## 2.4.0

### Added

- Selection mode with checkboxes on every cover and row; the selection bar rates and deletes directly.
- Five-star ratings in book details, the bulk menu and the long-press wheel.
- Circular long-press menu with read, details, rate, favourite, status, select and delete.
- The "From the catalog" row can be hidden or moved and restored from Settings.
- Long strip as a third reading mode, also for converted DOCX, FB2, TXT, HTML and MOBI.
- Reading settings apply as they change, with undo of the last change.
- Brightness is opt-in through a "Control brightness" switch.
- The lock freezes the view: fixed zoom, no swipes, tap zones or pinch.
- Audiobook player built around the cover with a chapter list, seek bar and a compact control row.
- About card on top of the settings root.

### Fixed

- YouTube metadata tries the client list, then the web client, then repeats without a session and reports YouTube's own reason.

## 2.3.0

### Added

- Task-first onboarding: read books, read manga, listen to audiobooks or learn a language.
- Navigation labels on by default, and the Words tab is renamed.
- Compact bulk-action bar with labelled actions and a menu for the rest.
- Continue target named in the chapter list.
- Notes and quotes from every book collected in the Profile.
- First dictionary guide with import in the empty state.
- Compact View panel with text size, font, themes, reading mode, brightness and warm filter.
- One text size control and signed choices for weight, line spacing and margins.
- Live preview using the book's own type and colours.
- Undo the last change, and revert on close.
- Reading mode as visual choices; PDF separates original pages from text reflow.
- "How to control" zone diagram in the reader menu.
- Settings search across all tabs.
- Font list with samples, search, import and delete.
- Note drafts stored per book and anchor and kept across restarts.
- Audiobook bookmarks capture the tap moment and support editing notes.
- Jump journal with a reason and time for the last 30 moves.
- Audio recovery that retries at the same position.
- Backup restore previews date, counts, files and size before writing.
- YouTube sign-in with shared cookies and signed InnerTube requests, plus a sign-in hint in the player.
- Chapter buttons off by default.
- Word documents as printed pages, with a Pages button in the DOCX reader.
- Source kind and type badges that double as filters, and a bulk source editor.
- Library cover and title taps open the book or its details; a long press opens Read, Details, Status and Select.
- Dictionary card opens only on a double tap in the middle of the page.
- Profile compacts tracking, downloads, statistics and sharing into tiles and collapsible groups.
- Settings, YouTube shows the account and retries a blocked audiobook after sign-in.

## 2.2.0

### Fixed

- The editor never truncates a SAF document in place, and backup restore rolls files back with the transaction.
- A cancelled download cannot return as DONE, and pending deletions are cancelled with the screen.
- Editor history is capped from the first step and reserves its ids atomically.
- Extension trust uses the current APK signers, and OAuth redirects verify a one-time state, with PKCE S256 for Shikimori.
- Cleartext traffic is off except localhost and `.local`, and datastore secrets are excluded from Android backups.
- Tracker tokens, client secrets, the PIN hash, translation keys, the WebDAV password and the GitHub token are encrypted with Android Keystore keys.
- PIN hashing uses 600 000 PBKDF2 iterations with a versioned format and throttled retries.
- Releases require a real keystore, and APK updates require `SHA256SUMS.txt`.
- Sync writes happen outside the SQLite transaction, and an open image-folder reader defers the sync.
- Reader progress is attributed to the loaded chapter, chapter opens are serialised and auto-scroll stops in `onPause`.
- PDF chapter buttons and tap zones work, brightness no longer flickers and TTS resets after an error.
- PDF pages are capped at 6 MP, and empty books report a corrupt file.
- No duplicate downloads, a free-space preflight, a restored queue after restart and a cancel with undo.
- FTS queries are escaped, filters save as they change and one failing source no longer freezes the catalog.
- Sliders write once per gesture, touch targets are larger and error states are retryable.
- Detekt is blocking, `assembleRelease` refuses to build without a keystore and CI builds `assembleFast`.
- CodeQL and dependency review run in a separate security workflow.

## 2.1.1

### Added

- New app icon with a reader over an open book in four colour variants, violet by default.
- Audiobook player with a cover-tinted layout, chapter seek bar, bookmarks with notes, configurable skips, sleep timer presets and chapter durations.
- Profile with Overview and History sections.
- Download button with progress and a counter in the library top bar, per-item states and offline audiobooks.

### Fixed

- Forward and backward skips stay within the known track duration, and chapter and track changes reset the seek slider.
- Continue on the Continue reading card opens the next chapter instead of the title page.
- YouTube videos and playlists offer "Listen online" again.
- Downloads wait out network loss and VPN switches instead of failing.

## 2.1.0

### Added

- Offline listening for online audiobooks, with background downloads and refreshed YouTube addresses.
- YouTube source in the catalog with videos, channels and full playlists.
- YouTube search in "Audiobook by link" with stream refresh before expiry.
- Audiobooks from local files, folders, ZIPs, LibriVox, YouTube, podcasts and audio links.
- Chapter support for M4B, M4A and MP3 metadata and for YouTube chapters, with skip silence per book.
- Detailed sync settings per category and Wi-Fi only automatic sync.
- Notifications settings with per-kind switches, quiet hours and recent notifications.
- Hide covers setting.
- Popular extension repositories.
- GitHub sync through a private repository with compare-and-swap on the blob SHA.
- Incognito for local books, visible above every screen except the reader.
- Hide extensions and sources, with a "Show hidden" filter.
- Anki deck export plus text, CSV, Quizlet/Memrise, JSON and Markdown exports.
- Reader display panel, a manga page thumbnail while dragging and double-tap zoom in webtoon.
- Edge swipes for brightness and the warm filter, page-turn animation, an automatic night theme and tap-zone layouts.
- Swipe actions on lists, cover-tinted pages and two-pane details on wide screens.
- Predictive back, haptics and one-time hints.
- Settings search, fast scroll and side-pane settings and source grids on tablets.
- Accessibility: merged TalkBack descriptions, exposed switches, 48 dp targets and font-aware heights.

### Fixed

- Playback recovers after connection loss with growing pauses and keeps buffered audio.
- Chapter reading loads only the needed boxes and frames, and the player polls only while playing and visible.

## 2.0.6

### Added

- MangaUpdates tracker with sign-in, search, binding, statuses, chapters and rating; Mihon bindings are imported.
- The sync conflicts screen and tracker strings are localised in English and Russian.

### Changed

- PDF reflow uses geometric page analysis for multi-column pages, headers, footers, paragraphs, headings and bullets.

### Fixed

- Kitsu keeps the privacy flag and sends start and finish dates.

## 2.0.5

### Added

- Sync conflicts screen listing what stopped the last sync, with actions and no silent deletion.
- Explicit adoption of changed book files: keep the local version or take the other one.
- Image folders migrate to stable identities with page order, positions, annotations and bindings preserved.
- Book deletions propagate between devices when "Sync deletions" and file sync are enabled.
- First release from the repository with a permanent signing key and in-app update checks.

### Fixed

- Ambiguous image folders land in conflicts instead of blocking other books.

## 2.0.4

### Added

- Tracking button on local books and manga with AniList, MyAnimeList and Shikimori binding, manual chapters, status and score.
- Queued tracker changes while signed out or offline.

### Fixed

- Database migration 5 to 6 keeps existing bindings.
- Backups with files include books downloaded over WebDAV.

## 2.0.3

### Added

- Optional WebDAV book file sync, off by default.

### Fixed

- Files are verified with SHA-256, damaged copies are not imported and conflicts are never overwritten.

## 2.0.2

### Fixed

- APK download resumes when a checksum is available, and the package name and certificate are checked before installing.
- A damaged or unknown sync file format is no longer overwritten.
- EPUB files with encrypted content are rejected with a clear error.

## 2.0.1

### Added

- Profile, Tracking lists every linked title with status, chapters, score and unsent changes, with refresh from services.
- Profile, Downloads exposes the download queue with pause, resume, retry and disk space.

### Fixed

- Shikimori moved to `shikimori.io`, and Yomu now talks to the new address directly.
- One token refresh for simultaneous requests; a refresh error no longer signs out, and queued changes are sent after sign-in.
- Tracking updates on a title page no longer stop at the first error.
- WebDAV reads the sync file uncompressed and no longer sends weak ETags in `If-Match`.
- Bulk metadata editing keeps the book language when the field was untouched.

## 2.0.0

### Added

- Import from Mihon and Tachiyomi backups (`.tachibk` and `.proto.gz`) with titles, chapters, read marks, bookmarks, history, categories and tracker bindings.
- Tracking for Shikimori, AniList and MyAnimeList with OAuth sign-in, automatic progress, status transitions and offline queueing.
- Built-in novel sources RanobeLib and NovelBin.
- Continue reading home-screen widget.
- Manga page translation with OCR, editable text blocks and automatic page translation.
- Visual EPUB chapter editing.
- Selected-chapter translation.
- Bulk metadata editing for several books.
- PDF highlights stored in the file as standard annotations.
- Sync 2.0 over a shared folder or WebDAV with ETag compare-and-swap, deletion marks, the online library and a three-way merge.
- Configurable long-press menus for manga pages and text selection.

### Fixed

- Tracker tokens are stored only in the app's private settings.

## 1.9.0

### Added

- Crash report dialog with the first error line and Send, Copy and Close actions, plus the screen and the last transitions.
- Language switcher in a source's top bar, with search and filters carried over.
- Shared debug-build key so CI and local debug APKs install over each other.
- Fast build variant (`assembleFast`) that mirrors release performance.

### Changed

- Tabs stay composed when switching and load on touch, with a short fade and zoom animation.
- Hidden tabs are not drawn, receive no taps and stop at `STARTED`.
- Settings writes apply on a background thread instead of waiting for a free main-thread frame.

### Fixed

- A crash on an unloaded catalog title page.
- `Release170LogicTest` no longer hangs on a settings write stuck behind a previous test.

## 1.8.0

### Changed

- Profile tab replaces History with Overview, Statistics and History.
- Overview shows the name and avatar, today's time and goal, totals, streaks, counts, achievements, most-read and recently finished titles.
- Share exports a profile card PNG, a short text, the history as CSV and a backup without files.
- The navigation bar floats above the content and no longer reserves a strip.
- Source list filtering and sorting run off the main thread with cached language names and icons.
- Source list filters, chips, the language list and result counts are saved across restarts.
- Source tags load themselves, Reset always works and filters build in the background.
- Filter chips redraw only themselves, and long groups show 60 tags with Show all.
- Selected filter values are saved by name and re-matched by type and name.
- Catalog, statistics, history and profile computations run on `Dispatchers.Default`.

### Fixed

- Tap zones no longer appear on every title open.

## 1.7.0

### Added

- Seven launcher icons with adaptive and themed variants, stored as activity aliases.
- In-app update check with the release description, an ABI-matched APK, SHA-256 verification and the system installer.
- Daily automatic update check, off by default, with a Settings card and a tab dot.
- What's new dialog after an update.

### Changed

- The main activity is `YomuActivity`; the old name stays with the Classic icon.
- Update check state is per installation and excluded from backups and sync.

### Fixed

- The 1.6.0 source archive missed two Cyrillic-named documents.

## 1.6.0

### Added

- Animated navigation bar with a flowing capsule and reduced-motion support.
- Settings, Navigation bar with tab order, hiding, the first tab and labels.
- Popular, Latest and Search tabs on the source screen, each with its own loader and scroll position.
- About card with the version, author and links.
- Check for updates from About.
- GitHub Actions release pipeline with ABI APKs, `SHA256SUMS.txt` and mapping files.

### Fixed

- The Latest tab no longer reuses the Popular list or hides its error.
- "Nothing found" appears only for an empty result.

## 1.5.0

### Added

- Custom library tabs shared by books and online titles, with rename, reorder and delete.
- Add to tabs from the selection and title menus.
- Filter panel with type, status, tags, language, sorting, view and column count.
- Continue reading card and row.
- Dark-toned design with a graphite background, lavender accent and a floating navigation bar.
- Appearance settings with theme, OLED, dynamic colors, accents and a custom colour.
- Grouped settings root with icons.

### Fixed

- An empty library with favorited online titles now shows them plus an import card.

## 1.4.0

### Added

- Chapter numbers, read progress and download counters in chapter rows.
- Chapter row icons for the release date, the scanlation group and the saved page.
- Title header icons for author, status, type and source.
- Online tab in the library with the same grid, categories, sorting and filters as the catalog.
- From the catalog shelf with an All button.
- Network and traffic settings: Wi-Fi only, mobile data saver, cover loading, ask before online reading and a traffic counter.
- Parallel page downloads, one to six per chapter.
- Ten connections per site and a separate MangaDex image queue.
- Filter groups as cards with selection counts, clear buttons and chip options.
- Active filter chips above the results and a filter count on the button.
- Search history with the last ten queries, not stored in incognito.
- Icons on settings items and animations for lists and filters.

### Fixed

- The manga reader preloads next pages in parallel and never downloads a page twice.

## 1.3.1

### Fixed

- Unhandled errors close only the action and report to the error log.
- Incompatible extensions no longer crash the catalog; an outdated source explains the update.
- A missing or disabled WebView shows a clear message instead of crashing.
- A full disk pauses downloads and the queue with a notification and a Continue button.
- A corrupted settings file resets to defaults instead of blocking launch.
- Catalog loading no longer gets stuck when one provider fails.
- A failed webtoon page shows an error with retry.
- Exiting the PDF reader during a page render cannot crash the app.
- The EPUB editor survives a duplicated chapter in the reading order.
- Share and Open link report a missing app instead of crashing.
- The error log keeps the last 50 reports.

### Changed

- A title whose extension is missing shows "Source not installed" and a migrate action.
- Download notifications open the Downloads screen, with pause, retry and continue actions.

## 1.3.0

### Added

- Sort and filter for a title's chapters, stored per title or as the default.
- Chapter selection helpers: select unread, select range and invert.
- Catalog library sorting and filters.
- Source sorting, search above six sources and a source-state hint.
- Download menu on a title card and Download unread chapters from the catalog library.
- Automatic download of new chapters and pre-download while reading.
- Downloads screen with a grouped queue, per-item actions and clear failure reasons.
- Notifications for download progress and completion.
- Request deadlines and retries with growing pauses.
- Global search progress and a With results filter.
- CBZ written to a temp file before renaming.

### Fixed

- One reading order for the chapter list, the reader, Continue, Download next and auto-downloads.
- An empty source response no longer wipes the chapter list.
- Chapter marks move with changed addresses, and duplicates are skipped.
- Manga pages are validated by their first bytes and reject web pages with a clear error.
- A 429 from extensions is retried with a pause instead of opening WebView.
- A source feed no longer repeats titles.

## 1.2.0

### Added

- New manga settings: reading mode picker, scale, background, animation, page number, preload, margin crop, dual pages and image filters.
- Tap zone layouts with diagrams, swapping and a first-open hint.
- Source logos and cleaner subtitles.
- Untrusted extension block with trust and removal actions.
- Yomu palette for light, dark and AMOLED themes with serif headings.

### Changed

- Manga defaults to left to right; a saved 1.1.0 right-to-left choice is migrated once.

### Fixed

- R8 no longer renames the Tachiyomi compatibility layer, so extensions start.
- MangaDex localized fields parse in any shape.
- Source errors show an explanation, details and retry actions.
- Adding a repository no longer doubles the `https` scheme and accepts Mihon links.
- OPDS addresses work without a scheme, with `http` assumed for local hosts.
- Volume keys follow the manga settings.

## 1.1.0

### Added

- Mihon and Tachiyomi extension support with repositories, install, update, removal, source settings, filters, language selection and signature checks.
- Built-in extensions: MangaDex, MANGA Plus, Webtoons, GlobalComix and AComics.
- DOCX page layout mode.
- Page position, go to page, drag preview, back to page and a status line.
- Reader settings with presets, spacing, a custom theme and a per-book scope.
- History tab with reading time, search and clearing.
- Reading statistics with periods, charts, sessions, speed, streaks and a heatmap.
- Extensions screen with Installed, Available and Repositories tabs.
- Default catalog languages from the device language and English.

### Changed

- Release builds use a permanent signing key.

### Fixed

- A downloaded book no longer loses its file on a repeated download.
- MangaDex requests use the app User-Agent and open a WebView check for HTML answers.
- 1.0.0 backups restore into 1.1.0.

## 1.0.0

- First version: EPUB, PDF, FB2, MOBI, DOCX, TXT and HTML readers, CBZ, CBR and CB7 comics, dictionaries and translation, words and repetition, notes, the EPUB and manga editor, the catalog with OPDS, Gutendex, Open Library, MangaDex and a local folder, downloads, backups and sync.


