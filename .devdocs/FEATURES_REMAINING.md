# Что осталось по FEATURES_PLAN.md

Актуализировано: 2026-12-06

Этот файл фиксирует фактический остаток работ. Пункты, которые уже реализованы и проверены в коде, сюда не включаются как незавершённые.

## Фаза 0 — фундамент

- [x] Room 20 → 21, `MIGRATION_20_21`, версия БД 21 и экспорт schema 21.
- [x] `savedChapterCount` подключён к сохранению прогресса и переносу прогресса при смене URL глав.
- [x] Базовые domain-модели, настройки DataStore и локальное translation-consent хранилище.
- [x] Полный `Release*Test`: 71 тест, 0 failures.
- [x] Plan QA: 43 класса, 221 тест, 0 failures.
- [x] `detekt`, `lint`, `assembleFast` проходили успешно.

Осталось:

- [ ] Повторить полный `./gradlew test` после всех последних изменений и устранить возможные environment/Robolectric regressions.
- [ ] Финально проверить Koin-граф после полного подключения LN source; сейчас неполный LN source намеренно не зарегистрирован глобально.

## Фаза 1 — перевод и глоссарий

Готово: `TextShield`, honorific rules, glossary translation field, consent store/service, cache fingerprint, consent dialog и настройки отзыва consent.

Осталось:

- [ ] Полный UI редактора glossary: поле перевода, honorific category, переключатель per-book и массовый import/export.
- [ ] Подключить glossary rules ко всем translation сценариям и backup/merge маршрутам end-to-end.
- [ ] Проверить все online-engine redirect/endpoint сценарии через MockWebServer.
- [ ] Финальные UI-тесты consent dialog.

## Фаза 2 — TTS

Готово: rules engine, rule editor, sample playback, TTS mini-player, speed presets, voice picker и системный voice preparation.

Осталось:

- [ ] Полноценные voice slots `Map<language, voices>` и сохранение/выбор голоса по языку.
- [ ] Подключить `TtsRulesSheet` и mini-player во все reader EPUB/PDF/other flows.
- [ ] Полные UI-тесты TTS и device verification.

## Фаза 3 — reader QoL

Есть базовые реализации: перенос прогресса через `savedChapterCount`, выбор и отображение фона, открытие главы в браузере, очистка первого блока онлайн-главы и индикатор достижения края. Они не закрывают все сценарии из плана.

Осталось:

- [ ] Проверить сохранение offset’ов при включении и выключении Bionic Reading, в том числе для выделений, словаря и TTS.
- [ ] Довести `HeaderRedundancy`: настройка в UI, корректная обработка номеров/заголовков в поглавном режиме и тесты сохранения остального HTML и позиций.
- [ ] Реализовать именно pull-жест: непрерывный прогресс, порог при отпускании, название соседней главы и учёт `overscrollChapterPull`. Текущий pill показывает событие достижения края, но не измеряет жест.
- [ ] Фон: ограничить размер импортируемого изображения, не перезаписывать фон другой книги и очищать неиспользуемые файлы. Проверить отображение и blur на устройстве.
- [ ] Браузер: действие на экране тайтла, долгое нажатие в WebView и fallback к встроенному ридеру, если внешний переход не состоялся.
- [ ] Прогнать `TextPresetsTest`, `ProgressCountGuardTest`, `ChapterHeaderCleanerTest` в полном CI.

## Фаза 4 — UI/UX и design system

Частично готово: base components, Paper press settings, navigation interactions, Theme/Yomu reveal primitives, reader mini-player/pill и отдельные новые UI-компоненты.

Осталось:

- [ ] Реально подключить `PaperPressIndication` ко всем интерактивным элементам.
- [ ] Заменить ключевые старые `DropdownMenu`/диалоги на `ExpressiveMenu`/`ExpressiveDialog`.
- [ ] Довести `ExpressiveSlider`, `ConnectedActionButtons`, `AnimatedCoverPlaceholder`.
- [ ] Kinetic nav scrub, radial companion button, полноценные morphing-углы.
- [ ] Подключить `YomuRevealOverlay` и `ThemeReveal` к root/navigation/theme switcher.
- [ ] Реализовать header halo, split CTA, reader 2×2 settings grid, detached progress pill.
- [ ] Реализовать dictionary 3D flashcards, audio breathing/equalizer, bookmark ribbon в реальном layout.
- [ ] Roborazzi snapshots и Palette/WCAG tests на Linux CI.

## Фаза 5 — Discover и Sync Library

Готово частично: discover filters, matcher/merger primitives, genre stats primitives, tracker clients и базовые Discover UI pieces.

Осталось:

- [ ] Подключить реальные Discover results во всех loading/empty/error states.
- [ ] Исправить полный `Surprise me` title/source flow.
- [ ] Полный `Discover / Sources` режим глобального поиска.
- [ ] Hero/banner preview, скрытие и настройка отдельных carousel-блоков.
- [ ] Подключить `TrackerLibraryMerger` к `ProfileTracking`.
- [ ] Out-of-sync/missingOn badges и ручная синхронизация.
- [ ] `TrackerSynchronizer`, batch sync, rate-limit pause и tracker `fetchUserLibrary()` end-to-end.
- [ ] `GenreStats` в `ReadingStatsScreen` и recommended extensions block.
- [ ] MockWebServer tracker sync tests.

## Фаза 6 — LNReader JS

Готово:

- QuickJS evaluator adapter.
- Single-thread/timeout boundary через `LnJsHost`.
- Restricted `LnHttpBridge` с `fetchText`/`fetchApi` capability.
- Repository index parser.
- Plugin settings/filesystem path isolation.
- Atomic revision installation и rollback test.
- Plugin runtime adapter для search/popular/details/chapters/content.
- `LnCatalogSource` и source-level tests.
- Installed plugins card в Extensions UI и security notice.

Осталось:

- [ ] UI добавления LNReader repository и загрузки `plugins.min.json`.
- [ ] UI preview/confirmation/security warning перед установкой JS plugin.
- [ ] UI plugin settings editor, concurrency/delay controls.
- [ ] Подключить `LnPluginRuntime` к реальному `QuickJsLnEvaluator + LnHttpBridge` через production DI.
- [ ] Production lifecycle registration `LnCatalogSource` в `SourceManager`/Koin без регрессии тестового графа.
- [ ] Реальные installed-plugin search/details/chapter loading tests с MockWebServer и Android/native QuickJS test target.
- [ ] Jsoup DOM bridge, cookies/proxy/rate-limit pipeline и strict filesystem/secret isolation end-to-end.

## Фаза 7 — cloud sync и импорт

Готово: GitHub device auth, PKCE App Folder OAuth, Dropbox/OneDrive backends, refresh rotation, replica store, Kotatsu codec, nested `.bk.zip` reading, BackupManager codec methods и pure Kotatsu merge.

Осталось:

- [ ] Применить Kotatsu merge к существующим Catalog/History/Bookmark/Category/Tracker DAO.
- [ ] Реальный remapping tracker IDs и отчёт skipped/incompatible records.
- [ ] Подключить Kotatsu import/export к BackupManager UI и onboarding с фактической записью в DAO.
- [ ] Cloud account profile card в Settings, provider selection persistence и revoked-account status.
- [ ] End-to-end Dropbox/OneDrive OAuth callback через TrackLoginActivity на устройстве.
- [ ] Chunk upload/download device tests и refresh-token rotation на реальных provider sandbox/stubs.

## Сквозная верификация

Уже подтверждено:

- [x] Plan QA: 221/221.
- [x] `detekt`.
- [x] Android `lint`.
- [x] `assembleFast`.
- [x] Release smoke tests.
- [x] Dropbox/OneDrive MockWebServer tests.
- [x] OAuth rotation test.
- [x] Kotatsu codec/merge tests.

Осталось:

- [ ] Повторный полный `./gradlew test --no-parallel` после последних изменений.
- [ ] Linux Roborazzi record/verify и публикация эталонных PNG.
- [ ] Реальное устройство: reader background, TTS, OAuth callbacks, browser handoff, LN plugin install/search/chapter loading.
- [ ] Финальный полный CI pipeline на Java 17/21.
