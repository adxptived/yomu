# Component owners (Q01)

One owner for every cross-cutting decision. A feature may read another owner's state, but it must not create a second
instance of the same responsibility.

| Responsibility | Owner | Lives in | What it must not do |
|---|---|---|---|
| Input (tap zones, keys, swipes) | `ReaderInput`, `TapZoneLayout`, `KeyBus` | `domain/reader`, `core:ui` | know about a page engine or a ViewModel |
| Reading session / chapter window | `ReaderWindow`, `ReaderWindowPages`, `ReaderViewModel`, `SessionPageSource`, `WindowHtmlDocument` | `domain/reader`, `feature:reader*` | keep more than the current ±1 chapter, or reload on an ordinary boundary |
| Progress and anchor | `ReaderViewModel` (`flushProgress`, `onPageChanged`), `CatalogRepository.saveProgress`, `BookRepositoryImpl.saveProgress` | `feature:reader`, `data` | let a page engine write its own row |
| Text selection | `ReaderSelection`, `EvaluationPanel` actions | `feature:reader`, `feature:annotations` | change the document |
| Page actions | `PageActionExecutor` / `PageContext` capabilities (`PageCapabilitiesOf`) | `domain/reader`, `feature:reader` | offer an action the engine cannot run |
| Library query | `LibraryQuerySpec`, `LibraryQuerySpecData`, `SavedQueryShelf` | `domain/library` | be reimplemented in the screen or the SQL builder |
| Library selection and bulk work | `LibrarySelection`, `LibraryBulk`, `BulkExecutor` | `domain/library`, `feature:library` | mutate the selection from a list diff |
| Library open resolution | `LibraryOpenResolver` | `domain/library` | decide from a UI click twice |
| Source connections and capabilities | `SourceManager`, `SourceCalls`, `SourceConnectionProbe`, `SourceHealthTracker` | `data/source` | leak a source's client into a feature |
| Update policy | `UpdatePolicy`, `WorkScheduler`, `UpdateWorker` | `domain/catalog`, `data/work` | schedule a second worker for the same title |
| Downloads | `DownloadRepository`, `DownloadWorker`, `AudiobookDownloader` | `data/download`, `data/audio` | write a file outside the staging/cache directory |
| Backup / restore | `BackupManager`, `BackupOptions`, `MigrationJournal` | `data/backup`, `data/catalog` | mix a foreign library without an explicit replace or remap |
| Sync | `SyncManager`, `SyncMerger`, `SyncCodec`, `SyncBase` | `data/backup` | let an unknown category look like a deletion |
| Audio commands | `AudioPlaybackService` (single `ForwardingPlayer`) | `feature:audio` | let the screen, notification, headset and widget compute seeks separately |
| Long operations | `TaskRegistry` / `LongTask` (planned contract) | `domain/task` | report "done" after a cancel |
| LNReader JS plugins | `LnPluginManager`, `LnPluginRuntime`, `LnJsHost`, `QuickJsLnEvaluator`, `LnHttpBridge` | `data/source/lnreader` | expose app secrets, arbitrary filesystem paths, or cross-plugin storage to JS |
| Kotatsu import/export | `KotatsuBackupCodec`, `KotatsuImporter`, `KotatsuExporter` | `data/backup`, `domain/backup` | bypass `BackupManager` transactions or drop incompatible-entry counts silently |
| Cloud App Folder auth & sync | `AppFolderOAuth`, `DropboxSyncBackend`, `OneDriveSyncBackend` | `data/backup` | write plaintext tokens or silently ignore revoked-session errors |
| Discover & tracker library sync | `DiscoverFilters`, `DiscoverViewModel`, `TrackerLibraryMerger`, `TrackerSynchronizer` | `domain/catalog`, `domain/tracking`, `data/tracking`, `feature:catalog` | bypass per-item error isolation or rate-limit spacing during batch sync |

## Boundaries and tests

- **Domain** is pure JVM: no Android, no Room, no Compose. Tests run without Robolectric.
- **Data** owns Android/IO: Room, SAF, WorkManager, network, PDFium. Its tests use Robolectric or MockWebServer.
- **Feature** owns Compose and ViewModels: state, events, preview and accessibility.
- **Koin** has one binding per owner; `Release*Test` walks the graph and catches duplicate bindings.
- Cancellation tests exist for the chapter open mutex (`ReaderViewModel.openChapter`), sync writes (`SyncWriteTest`,
  `ProgressAtomicityTest`) and downloads (`ChapterDownloadQueueTest`). Rotation and disposal are covered by the
  Robolectric reader/PDF and library screen tests; the new audio widget is not a ViewModel and has no state to lose.

## Yomu Glass

The [shared Compose components](../core/ui/src/main/kotlin/app/yomu/core/ui/components/) own the material, hit targets
and motion. Feature screens own action placement, scroll state and navigation. Use the selected theme for accents
and keep the strongest emphasis on the primary action. A selected option also needs a visible mark or indicator.

| Area | Owner and interaction contract |
|---|---|
| Toolbar | `GlassTopBarBackground` and `glassTopBarColors()` share one backdrop. Keep actions pinned and the container colour stable on scroll. A compact title uses `HeaderMotion.title(translate = false)`. Immersive reader controls retain their tap and timer behaviour. |
| Reader | The title and chapter align to the start between two glass buttons in the library’s 48 dp toolbar row. Use `FloatingNavBarDefaults` for the reader dock and the separate More button, including the 64/68 dp height from the navigation label preference. Page navigation sits above the dock. Hide the slider for a single page. |
| Library | `LibraryScreen` keeps the title and actions in one row, with collections and display options below. The two rows start 48 dp centre to centre at normal text size. The title scales in place. Import belongs in the toolbar. The plus in the collections row adds a tab. |
| Search | `SearchTransition` reveals the background of a fixed-width `CancelableSearchField`. Keep the input level with the search action and place Close where More was. Clear edits the query. Close exits search. Preserve focus and the position of the tabs. Respect `LocalReduceMotion`. |
| Catalog | `CatalogSmartFeedScreen` keeps search and source controls pinned. A fresh tab visit in Discover and an explicit All selection start at the top. Preserve position when returning from a title. `SourceHubFeed` keeps a stable first key as the carousel loads. |
| Settings | `SettingsScreen` keeps the root title and search visible. Personalisation previews reflect the active palette and visible navigation order. Use full rows at large font scales. Reselecting the root tab scrolls to the beginning. |
| Controls | Use `YomuSwitch`, `YomuRadioButton` and `YomuCheckbox` for immediate toggles, single and multiple choice respectively. Give each action one accessible handler and at least 48 dp of touch space. Use `YomuDropdownMenu` for anchored commands, `YomuDialog` or `YomuSheet` for short tasks and a full screen for complex matching. |
| Navigation | `FloatingNavBar` and the round resume shortcut share one height. Reserve the bottom inset with `navBarBottomPadding` so the last item stays reachable. |
| Floating docks | Any floating tool dock (reader, Markdown editor, etc.) MUST use `LiquidActionDock` (which owns `GlassSurfaceGroup`, `joinedGlass`, `glassDockPull` and `dockActionPull`) with `GlassBackdrop.Capture(backdrop)` + `.navEdgeBackdrop(backdrop)` — never a plain `Surface` or bare `glassFinish` without the liquid group. See [DESIGN.md](../DESIGN.md). |
| Editor | `MarkdownEditor` uses `GlassTopBarBackground(backdrop)` with content scrolling behind it (`.hazeSource(backdrop)`), `LiquidActionDock` for the floating formatting strip + Preview action, and `SearchField` directly (never wrapped in an extra card) with search closed by default. |

Regression tests live in [BookPaneScreensTest](../app/src/test/kotlin/app/yomu/BookPaneScreensTest.kt),
[CatalogSmartFeedScreensTest](../app/src/test/kotlin/app/yomu/CatalogSmartFeedScreensTest.kt),
[TitleGlassScreensTest](../app/src/test/kotlin/app/yomu/TitleGlassScreensTest.kt) and
[NavigationUxScreensTest](../app/src/test/kotlin/app/yomu/NavigationUxScreensTest.kt).

## Still open

- Extract `ReaderInputRouter`, `ReaderSession` and `PageActionExecutor` from `ReaderViewModel` where the file still
  mixes the three; the chapter window (M03) is already a separate owner.
- A `SourceConnection/CapabilityResolver` facade over `SourceManager` for features.
- The long-operation contract (`LongTask`: progress, cancel, partial errors, output, recovery journal) for the editor
  and import.
