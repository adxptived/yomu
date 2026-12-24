# Changelog

All notable changes to Yomu are documented in this file. Each version lists what was added, changed and fixed.

## 3.0.5

### Added

- Flexible ratings and custom tier lists, plus shared favorites across Library and Catalog.
- Audiobookshelf support with two-way listening progress sync and authenticated cover and stream playback.
- Unified content sources with JSON Catalog Packs, OPDS 1.2/2.0 authentication, an Open Library template, removable built-in sources, opt-in podcast episode notifications, and an in-app Sources Guide.
- Liquid panel swipe gestures and independent control themes in the reader.

### Changed

- Faster startup and snappier home tabs with preloaded local tab data, lighter paging and sorting, improved hub caching, WOFF2 fonts, and an updated baseline profile.
- Redesigned the Now Playing mini-player as a floating Liquid Glass pill with live backdrop blur, alongside Liquid Glass sheets, crossfade screen transitions, 4-way snackbar dismissal, and radial menu blur.
- Redesigned metadata matching (keeping manual picks safe from delayed matches), chapter swipe gestures, source browsing with chapter counts, and single-sheet Sync Wizard and extension details.
- Simplified tracking sign-in, refreshed Settings cards and dropdown pickers, added a collapsible WebView glass bar, and paused off-screen looping animations to save battery.

### Fixed

- Removed scroll ghost shadows in the reader, improved EPUB scrolling and DOCX layout, and fixed locale-aware number formatting.
- Fixed duplicate metadata headers, duplicate Chinese script names, text encoding/ellipsis glitches, `<1m` reading durations, and library deduplication.
- Fixed chapter editor state saving and toolbar behavior, offline scrolling, download timestamps, and source link field alignment.

## 3.0.4

### Added

- Searchable sheet picker for multi-language catalog sources.
- Clear history action and 18+ badge in catalog search.
- Hourly update checks with update badges and a vivid glass tint preference.

### Changed

- Refined liquid glass across toolbars, joined tabs, dock resume button, section icons, Discover tabs, and menus with fluid pull gestures.
- Unified glass contacts and removed redundant shadows, rims, and double gradients across Settings and shared controls.
- Standardized dialogs, chevron arrows, minimum touch targets, and US English copy across the app.

### Fixed

- Re-queued online and local reader progress after initial incognito emission and guarded empty progress counts.
- Deduplicated Recently read in Activity and schedule icons in Catalog, and hid empty annotation filters.
- Added Cancel to the Sources filter sheet, clamped RadialWheel, fixed cover wrap, and improved Activity and Book Details parity.
- Improved reader tap zone pills, hint theme matching, blank TOC row labels, and accessibility behind the IME.

## 3.0.3

### Added

- Persistent catalog feed cache (`HubFeedCache`, Room schema v22) for faster catalog startup and smoother browsing.
- Safe cache clearing and detailed storage usage breakdown in Settings.
- Shared Telegram-style collapsible search header in Settings and Dictionary.
- Pinned source filters and unified source/global search UI.

### Changed

- Restored the Activity tab layout to match the Yomu design code (Continue reading above analytics, separate Today and Last 7 days cards with linear goal progress).
- Restored catalog header collapse, compacted the Sources tab, and refined the sources rail, tags sheet, and reader overlays.
- Aligned reader, player, and browser controls with the standard top bar.
- Refined metadata matching, navigation, and shared controls across the app.
- Softened the crimson rim and palette for incognito glass.

### Fixed

- Completed stability, UX, WebView transparency, and source management audit fixes.
- Bypassed stale Gradle cache on the Release APK workflow step.

## 3.0.2

### Fixed

- Fixed reader status footer overlap with book text and improved readability of reader overlay bars.
- Prevented duplicate chapter titles in the reader top bar and made the Global chip in reader settings clickable.
- Removed blocking main-thread calls in TTS and audio playback services to prevent ANRs.
- Hardened JSON/XML parsing, file sharing, editor export cleanup, backup restore, QuickJS initialization, and full-text indexing cancellation.
- Improved compact unread chapter labels in Library, aligned the Import dictionary button, and bounded the audiobook chapter cache.

### Changed

- Catalog search now separates adult tags and supports tag exclusions.
- Simplified library controls, made top bar tint optional, and improved catalog tab swipe gestures.

## 3.0.1

### Added

- Catalog search now includes source genres and tags with selectable group, grid, chip and list layouts.
- Watch videos from YouTube in the player.

### Changed

- Source browsing offers clearer layouts and more useful metadata while scrolling.
- Double-tap for a gentler zoom in the reader, including webtoons, or pinch to adjust the scale.
- Incognito mode hides quick sharing actions to prevent accidental sharing.
- Wide covers use a better crop and fallback presentation across catalog sources.
- Book cards keep titles and authors aligned in a compact, consistent metadata block.

### Fixed

- Improved cover loading and retry behavior for catalog and library cards.
- Reduced awkward spacing caused by short or long book titles.

## 3.0.0

### Added

- Yomu Glass visual language unifies navigation, catalogs, library views and reader controls with frosted surfaces and adaptive motion.
- Radial long-press menu across catalog feeds, search results and source management, with quick preview inside the wheel.
- Built-in Google Books catalog source and audiobook output route switcher.
- Appearance options for cover-derived accent tinting and radial wheel label styles.

### Changed

- Activity opens its sections from the overview instead of a horizontal tab strip, and each section has its own title and back button.
- External details open in a full-screen search with a separate preview before applying a match.
- Title cards show up to two rows of tags above the chapters, with a searchable list for the rest.
- Toolbars, icon buttons, menus and search fields share a softer glass finish across Yomu, and the active tab now has a neutral highlight.
- Library and Activity titles shrink as you scroll, Settings keeps search within reach, and menus and search open from their buttons.
- Search has a separate close button, and single-line fields and filters take up less space.
- Catalog spotlight rotates automatically over time, remembers recently shown titles outside incognito, adds a manual shuffle action and separates fresh releases into their own shelf.

### Fixed

- Glass toolbars, bottom navigation and the Continue button stay readable over bright covers and white pages.
- Swiping down the audio or TTS mini player dismisses it smoothly without clipping or bouncing back.
- A changed book version is uploaded before the replacement marker that points to it, so another device never follows a link to a version that is not on the sync target yet.
- Taking another device's version of a book saved through the system file picker leaves the picked document untouched and stores the new version as a private copy inside Yomu, instead of truncating the only copy of the book.
- A picked backup is previewed through the ZIP central directory, with the same format, version and manifest rules as the restore, and a repeated manifest is refused before the dialog appears.
- Restoring refuses an archive that changed after its preview, can be cancelled while it prepares, and shows a separate result for the books, the settings and the sync state, with a retry of the stage that failed.
- Translation keys, sync tokens and the app-lock PIN are saved only after the Android Keystore encrypted them; when the key store is unavailable the save reports the reason and keeps the previous value instead of storing it in plain text.
- Queued tracking changes stay with the account that linked the title and resume when that account signs in again.
- A failed tracker sign-in preserves the previous account and its saved credentials.
- A PIN that cannot be read no longer turns the app lock off: the lock screen says why and offers a retry, or a reset of the app lock that keeps books, notes and settings.
- Dictionary archives are unpacked against byte and file-count budgets, keep their folders so two dictionaries with the same file names both survive, and report a clear error instead of filling the disk.
- A dictzip dictionary, an FB2 inside a ZIP and an audiobook ZIP are read with explicit size limits; a larger file is refused before memory or the disk is exhausted.
- The visual chapter editor serves the chapter and its styles, images and fonts from one local https page with file access switched off; only the book's working copy is readable, and the editor bridge is removed when the screen closes.
- Importing a book whose first megabyte and size match a book already in the library compares the complete content, so two different files with the same beginning both stay in the library.
- A dictionary batch reports the number of entries or the error of every dictionary it recognised; a damaged one no longer stops its neighbours, and an unfinished one is left out of search and suggestions.
- DOCX and EPUB documents are converted against the bytes actually read, so one oversized part fails with a clear message instead of exhausting memory.
- Offline translation tells the difference between a missing language pack and a model check that failed, and a failed pack download inside a book translation removes the unfinished book instead of keeping it half translated.
- Cancelling a sync, an import or a download no longer posts a failure notification, and a lost permission fails at once instead of retrying.
- Background sync names the reason in a notification (connection, sign-in, full server or lost access) without the address, and saved sync errors hide credentials.
- Incognito also drops progress, statistics and audiobook history that were queued before it was turned on, and the reading widgets stay empty until the app is unlocked.
- The journal keeps the saved chapter readable at large font sizes instead of truncating it to fit the author.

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


