# План развития Yomu: восстановленная версия

> Файл восстановлен 2026-12-06 в основном проекте `D:/Coding/apps/mobile/yomu` по сохраненному содержимому исходного плана и актуальному `FEATURES_REMAINING.md`. Это реконструкция утраченного файла, а не побитная копия.

## Правила реализации

1. Clean-room реализация на Apache-2.0 базе Yomu.
2. Не добавлять ссылки, названия и код сторонних проектов-референсов.
3. `:domain` не зависит от Android SDK, Room и Compose; бизнес-логика покрывается JVM-тестами.
4. Один владелец на каждую ответственность; архитектурные решения фиксируются в `docs/COMPONENTS.md` и `docs/DECISIONS.md`.
5. Koin не содержит дублей биндингов; это проверяется smoke-тестами.
6. Room использует явные миграции и `exportSchema = true`.
7. Секреты только через Keystore/SecretPref; OAuth client ID через Gradle properties; consent перевода не экспортируется.
8. Новые UI-анимации уважают reduce motion; палитры проходят WCAG AA; snapshots записываются на Linux CI.

## Фаза 0 — общий фундамент

### Room 20 → 21

- [x] `GlossaryEntryEntity.translation`.
- [x] `CatalogItemEntity.savedChapterCount` с default `0`.
- [x] `ExtensionRepoEntity.kind` с default `MIHON`.
- [x] `MIGRATION_20_21`, database version 21 и `schemas/.../21.json`.
- [x] Migration test и проверка schema export в CI.

### Domain

- [x] `GlossaryKind.HONORIFIC`, `translation` в glossary models.
- [x] `TextReaderSettings.bionicReading`.
- [x] `overscrollChapterPull`.
- [x] `removeHeaderRedundancy`.
- [x] `backgroundImageUri` и `backgroundImageBlur`.
- [x] per-book `retainHonorifics`.

### DataStore

- [x] TTS rules, skip rules и language voices settings.
- [x] Paper press, navigation companion, tab transition settings.
- [x] Discover banner/carousel settings.
- [x] `alwaysOpenInBrowser`.
- [x] auto-track and LNReader concurrency/delay settings.
- [x] device-local cloud translation consent storage.

## Фаза 1 — перевод, glossary, honorifics и cloud consent

### Domain/data

- [x] `TextShield` с PII-redaction, glossary terms, CJK/Latin boundaries и marker restore.
- [x] Honorific combinations and fingerprint-based cache invalidation.
- [x] `CloudConsentRequest`, `TranslationPrivacy`, `CloudConsentRequired`.
- [x] Local `TranslationConsentStore`.
- [x] Glossary repository mapping, shield rules, translation field.
- [x] TranslationService consent guard, endpoint validation and shielded cache.
- [x] BookTranslator integration.
- [x] Backup/merge translation field and honorific kind support.

### UI

- [x] Cloud translation consent dialog with endpoints, language pair, counts and redacted sample.
- [x] Privacy toggles and consent-specific samples.
- [x] Settings revoke-consent section.

### Remaining

- [ ] Full glossary editor: translation field, honorific category, per-book retain toggle and bulk import/export.
- [ ] Connect glossary rules to every translation scenario, including EPUB and selected chapters end-to-end.
- [ ] Full MockWebServer coverage for online endpoints and redirects.
- [ ] Final consent-dialog UI tests.

## Фаза 2 — TTS

- [x] `TtsRules` domain engine with regex validation and skip behavior.
- [x] ReaderTts rules, sample playback and non-mutating sample mode.
- [x] TTS rules editor and mini-player.
- [x] Speed presets in mini-player.
- [x] Voice preparation and voice picker.
- [x] System TTS installation action.

### Remaining

- [ ] Persist and select `Map<language, voices>`.
- [ ] Connect TTS sheet/mini-player in every EPUB, PDF and other reader scenario.
- [ ] Full TTS UI tests and real-device verification.

## Фаза 3 — reader QoL

- [x] Progress protection through `savedChapterCount`.
- [x] `ChapterHeaderCleaner` and online-window integration.
- [x] SAF background image selection, copy to `files/reader-bg/`, blur and transparent EPUB WebView.
- [x] Text preset preservation for background fields.
- [x] External browser action and automatic `alwaysOpenInBrowser` route.
- [x] Basic chapter edge pill.

### Remaining

- [ ] Offset-safe Bionic Reading runtime for EPUB text nodes; preserve selection, dictionary, annotation and TTS offsets.
- [ ] Full `HeaderRedundancy` UI and HTML behavior for number/name/BOTH modes.
- [ ] Implement continuous overscroll pull gesture with progress, threshold-on-release, neighbor title and preference guard. Current pill only reports edge event.
- [ ] Bound imported background size, isolate per-book files, delete stale files and verify device rendering/blur.
- [ ] Title screen browser action, long-press WebView action and embedded-browser fallback.
- [ ] Full `TextPresetsTest`, `ProgressCountGuardTest` and `ChapterHeaderCleanerTest` in CI.

## Фаза 4 — design system and UI/UX

### Existing/base work

- [x] Base design-system components and Paper press settings.
- [x] Navigation interaction primitives.
- [x] Theme/Yomu reveal primitives.
- [x] Reader mini-player, chapter pill and selected reader components.

### Remaining

- [ ] Connect `PaperPressIndication` to every interactive element.
- [ ] Replace key legacy menus/dialogs with `ExpressiveMenu`/`ExpressiveDialog`.
- [ ] Complete `ExpressiveSlider`, `ConnectedActionButtons` and `AnimatedCoverPlaceholder`.
- [ ] Kinetic navigation scrub, radial companion button and morphing corners.
- [ ] Connect `YomuRevealOverlay` to root startup and `ThemeReveal` to theme switcher.
- [ ] Header halo, split CTA, reader 2×2 settings grid and detached progress pill.
- [ ] Dictionary 3D flashcards, audio breathing/equalizer and bookmark ribbon in real layouts.
- [ ] Reader shared-transition cover lift/opening transition.
- [ ] Stats odometer/bar animations and full journal motion.
- [ ] Roborazzi snapshots, Palette/WCAG tests and Linux CI verification.

## Фаза 5 — Discover and Sync Library

### Existing/base work

- [x] Discover filter primitives and synonym expansion.
- [x] Track matching and disambiguation primitives.
- [x] `TrackerLibraryMerger` and genre stats primitives.
- [x] Basic Discover UI and tracker client foundations.

### Remaining

- [ ] Connect real Discover results in loading/empty/error states.
- [ ] Complete `Surprise me` source/title flow.
- [ ] Complete Discover/Sources mode in global search.
- [ ] Hero/banner preview and configurable carousel visibility.
- [ ] Connect `TrackerLibraryMerger` to `ProfileTracking`.
- [ ] Out-of-sync/missingOn badges and manual synchronization.
- [ ] `TrackerSynchronizer`, batch sync, 250ms rate-limit pause and tracker `fetchUserLibrary()`.
- [ ] Complete status/progress sync with per-item error isolation.
- [ ] Connect `GenreStats` to ReadingStatsScreen.
- [ ] Recommended extensions block.
- [ ] MockWebServer tracker sync tests.

## Фаза 6 — LNReader JavaScript plugins

### Existing/base work

- [x] `LnJsHost` single-thread/timeout boundary.
- [x] QuickJS evaluator adapter.
- [x] Restricted `LnHttpBridge` with fetchText/fetchApi.
- [x] Repository index parser.
- [x] Plugin settings and filesystem path isolation.
- [x] Atomic plugin revisions, rollback and settings persistence tests.
- [x] Plugin runtime adapter for search/popular/details/chapters/content.
- [x] `LnCatalogSource` source-level flow and tests.
- [x] Installed plugins card and security notice in Extensions UI.

### Remaining

- [ ] Repository-add UI and `plugins.min.json` loading/preview.
- [ ] Installation confirmation, security warning and atomic install progress UI.
- [ ] Plugin settings editor and concurrency/delay controls.
- [ ] Wire `LnPluginRuntime` to production QuickJS + HTTP bridge DI.
- [ ] Register complete `LnCatalogSource` lifecycle in `SourceManager`/Koin without breaking smoke tests.
- [ ] Real installed-plugin search/details/chapter tests using MockWebServer and Android/native QuickJS target.
- [ ] Jsoup DOM bridge.
- [ ] Shared Yomu OkHttp/proxy/cookie/rate-limit pipeline.
- [ ] Strict filesystem, secret and network capability isolation end-to-end.

## Фаза 7 — cloud sync and imports

### Existing/base work

- [x] GitHub device auth and token validation.
- [x] Dropbox/OneDrive PKCE App Folder OAuth.
- [x] Refresh-token rotation and backend selection primitives.
- [x] Dropbox/OneDrive backends, conflict handling and chunked upload.
- [x] Replica store and legacy sync compatibility.
- [x] Kotatsu codec, nested `.bk.zip` metadata and bounded archive checks.
- [x] BackupManager codec facade and pure Kotatsu merge.
- [x] MockWebServer backend tests and OAuth rotation test.

### Remaining

- [ ] Apply Kotatsu merge to Catalog/History/Bookmark/Category/Tracker DAOs.
- [ ] Tracker ID remapping and skipped/incompatible entry report.
- [ ] Connect Kotatsu import/export to BackupManager UI and onboarding with actual DAO application.
- [ ] Cloud account profile card in Settings.
- [ ] Persist provider selection and show revoked-account/re-login status.
- [ ] End-to-end redirect handling through TrackLoginActivity on device.
- [ ] Real-provider sandbox/device chunk upload/download tests.

## Сквозная проверка

### Confirmed

- [x] Plan QA: 43 classes, 221 tests, 0 failures.
- [x] Release smoke tests.
- [x] `detekt`.
- [x] Android `lint`.
- [x] `assembleFast`.
- [x] Dropbox/OneDrive MockWebServer tests.
- [x] OAuth refresh rotation test.
- [x] Kotatsu codec and merge tests.

### Remaining

- [ ] Full `./gradlew test --no-parallel` after the latest main integration fixes.
- [ ] Linux Roborazzi record/verify and commit/update reference PNGs.
- [ ] Real device checks: reader background, TTS, OAuth callbacks, browser handoff and LN plugin install/search/chapter loading.
- [ ] Final Java 17/21 CI pipeline verification.
