# Архитектура системы источников контента Yomu

Документ фиксирует целевую архитектуру источников контента в Yomu, поэтапный план реализации (Этапы 1–3), граничные случаи (edge cases) и правила соблюдения дизайн-кода ([DESIGN.md](../DESIGN.md)).

---

## 1. Принципы и ограничения

1. **Фундамент вместо «вшитых сайтов».** Ядро приложения содержит универсальные протоколы и движки загрузки источников; конкретные сайты и каталоги живут в подключаемых репозиториях (как сейчас работает с мангой), а уже встроенные провайдеры со временем выносятся в отдельный внешний репозиторий с сохранением `sourceId`.
2. **Приоритет контента:** книги (`BOOK`) и аудиокниги (`AUDIO`, включая YouTube-аудио и RSS-подкасты) — в первом приоритете; манга (`MANGA`) и ранобэ (`NOVEL`) продолжают работать без регрессий.
3. **Только легальные источники и стандарты.** Никаких пиратских каталогов в подсказках, пресетах и коде.
4. **Без своего сервера и аккаунтов.** Приложение остаётся полностью клиентским (прямой APK, без ограничений Play Store): только локальные файлы, публичные открытые API и пользовательские серверы/репозитории.
5. **Книги и аудиокниги — раздельные сущности.** Они могут связываться через `LinkedEditions`, но приложение не раздувается встроенным генератором аудиокниг; для чтения вслух используется живой `ReaderTts`, для готовых аудиокниг — файлы/папки/M4B, RSS, YouTube, аудио-расширения и (на Этапе 3) Audiobookshelf.
6. **Встроенные источники наравне с пользовательскими.** Пользователь может отключить или удалить встроенный источник и вернуть его позже — **кроме случаев, когда у источника есть сохранённые тайтлы в библиотеке** (тогда ни тайтлы, ни источник не удаляются).
7. **Эволюционная миграция без потерь.** Все существующие таблицы Room (`books`, `catalog_items`, `chapters`, `sources`, `audio_subscriptions`), прогресс и бэкапы сохраняются.

---

## 2. Целевая архитектура

```mermaid
flowchart TD
    AddHub["Единый вход '+ Добавить' (Библиотека и Каталог)"]
    AddHub --> Local["Локальные файлы, папки, автоскан, Share"]
    AddHub --> Direct["Прямое подключение по URL (OPDS · RSS · Audiobookshelf)"]
    AddHub --> Repos["Единое окно 'Репозитории и источники'"]

    Repos --> R1["APK-репозитории (Yomu APK + Mihon)"]
    Repos --> R2["JS-репозитории (LNReader + Yomu JS: книги/аудио/ранобэ)"]
    Repos --> R3["JSON-подборки (OPDS / RSS каталоги в 1 клик)"]

    R1 --> Reg["SourceRegistry (эволюция SourceManager)"]
    R2 --> Reg
    R3 --> Reg
    Direct --> Reg

    Reg --> DB["Room + AppSettings (единый жизненный цикл источников)"]
    Local --> Books["Библиотека: books (книги) и .yaudio (аудиокниги)"]
    Reg --> Books
    Reg --> Catalog["catalog_items + chapters (манга и ранобэ)"]
```

### Слои системы

| Слой | Что входит | Статус в коде |
|---|---|---|
| **1. Локальный контент** | Выбор файлов (вкл. мультивыбор аудио → одна аудиокнига), папка как аудиокнига/комикс, автоскан SAF (`FolderScan`), `ACTION_VIEW` / `ACTION_SEND` / `ACTION_SEND_MULTIPLE` | Реализовано (`ImportService`, `AudiobookStore.addFiles`, `FolderScan`) |
| **2. Стандартные протоколы** | **OPDS 1.2 / 2.0** (`OpdsSource` с API-ключами, автопоиском `/opds`, шаблонами Calibre/Calibre-Web/Komga), **RSS / Подкасты** (`PodcastFeed`, `AudioSubscriptionRepository`, `PodcastSubscriptionsSheet`, opt-in уведомления), **Audiobookshelf REST** (`AudiobookshelfClient`/`Source`/`Sync`) | Реализовано (Этапы 1–3) |
| **3. Платформа подключаемых источников** | **Yomu / Mihon APK** (`ExtensionManager`, поле `content`), **JS-плагины** (`LnPluginManager`/`LnPluginRuntime` для `BOOK`/`AUDIO`/`NOVEL`), **JSON-подборки** (`CatalogPackManager`, `yomu-catalog-pack-v1`) | Реализовано в едином окне `ExtensionsScreen` (Этап 2) |
| **4. Унаследованные встроенные провайдеры** | `Gutenberg` (язык + OPDS fallback), `OpenLibrary` (язык + public), `LibriVox` (язык вкл. RU), `Wikisource` (категории вместо random), `GoogleBooks` (`free-ebooks`), `YouTube`, `RanobeLib`, `NovelBin` | Сделаны удаляемыми/восстанавливаемыми с защитой тайтлов; готовы к выносу во внешний репозиторий с сохранением `sourceId` |

---

## 3. Модель данных и миграции

### Этап 1 (без ломки схемы Room и бэкапов)
- **`AppSettings.removedBuiltInSources`** (`stringSet("removed_builtin_sources")`) — зеркалит существующий `removedBundledExtensions`. Хранит строковые ID встроенных источников, удалённых пользователем. Позволяет безопасно восстанавливать бэкапы старых версий и не ломать `SourceEntity`.
- **`AppSettings.preferredContentTypes`** (`stringSet("preferred_content_types")`) — предпочтения контента из онбординга (`BOOK`, `AUDIO`, `MANGA`, `NOVEL`), влияющие на порядок витрины Discover для новых пользователей без закреплённых/недавних источников.
- **`AppSettings.notifyAudioEpisodes`** (`bool("notify_audio_episodes", false)`) + `NotifyKind.PODCAST_EPISODES(defaultEnabled = false)` — уведомления о новых выпусках RSS-подписок (**выключены по умолчанию**).
- **`CatalogDao.countFavoritesBySource(sourceId: Long)`** — запрос проверки, есть ли у источника сохранённые в библиотеку тайтлы (`favorite = 1`), чтобы гарантировать запрет удаления источника вместе с тайтлами.

### Этап 2 (миграция Room `22 → 23`)
- Расширение `ExtensionRepoEntity.kind` значениями `YOMU_JS` и `CATALOG_PACK` (колонка `kind` уже существует со схемы 21, дефолт `'MIHON'`, миграция строк не требуется).
- Добавление в `sources` (схема 23, `ALTER TABLE` с `DEFAULT`, без пересборки таблицы):
  - `originRepoUrl TEXT` — из какого репозитория/пакета установлен источник (`CATALOG_PACK` / пресет);
  - `sortOrder INTEGER NOT NULL DEFAULT 0` — пользовательский порядок источников.
- Обновление `BackupManager` и `YomuDatabaseMigrationTest` для схемы 23.

### Этап 3 (миграция Room `23 → 24`)
- Таблица `remote_book_bindings(bookId PRIMARY KEY, sourceId, remoteItemId, lastSyncedPosMs, lastSyncedAt)` с `FOREIGN KEY(bookId) REFERENCES books(id) ON DELETE CASCADE` для двусторонней синхронизации позиции с Audiobookshelf.

---

## 4. Детальный план по этапам и Edge Cases

### Этап 1 — MVP фундамента, багфиксы и UX-основа

#### 1.1. Исправление багов и очистка легальных текстов
- **`SourceConnectionFlow.detected()`** ([SourceConnectionFlow.kt](../feature/catalog/src/main/kotlin/app/yomu/feature/catalog/SourceConnectionFlow.kt)):
  - *Проблема:* при выборе карточки «YouTube / Подкаст / Аудио» `state.method = AUDIO_LINK`; когда проба распознаёт `ConnectionKind.RSS`, `method` не переключался на `ConnectionMethod.RSS`, из-за чего кнопка «Подписаться» сохраняла разовый снимок через `audiobooks.addLink()` вместо `subscriptions.subscribe()`.
  - *Решение:* обновлять `method = result.kind.method()` как при `state.method == null`, так и при `state.method == ConnectionMethod.AUDIO_LINK && result.kind == ConnectionKind.RSS`.
  - *Edge cases:*
    - Нажатие `Back` с превью RSS, начатого через карточку `AUDIO_LINK`, возвращает на шаг ввода адреса (а не теряет ввод и не оставляет «битый» `method`).
    - Повторная проверка другой ссылки после превью RSS сбрасывает `method` обратно в `AUDIO_LINK`, если новый URL — прямая аудиоссылка или YouTube.
    - Вставка OPDS-ссылки при выбранном `OPDS` никогда не перетирает `loginEnabled` без смены адреса (проверяется существующим тестом `leaving OPDS or changing its endpoint discards both login fields`).
- **`CatalogRepository.sourceCall()`** ([CatalogRepository.kt](../data/src/main/kotlin/app/yomu/data/catalog/CatalogRepository.kt)):
  - *Проблема:* `if (!isOnline()) throw AppError.NoNetwork(...)` блокирует `LocalSource` в авиарежиме и без сети.
  - *Решение:* для `sourceId == LocalSource.ID` обходить проверку `isOnline()`, сетевые ретраи и запись ошибок в `healthTracker`.
  - *Edge case:* если `LocalSource` бросит `SourceException` (нет прав на папку / папка удалена), ошибка пробрасывается напрямую без пометки «Нет интернета».
- **Строки и пресеты:**
  - Убрать упоминание пиратской Flibusta из `connection_help_opds` (EN + RU), заменить на легальные примеры (`Calibre, Kavita, ImWerden`).
  - Исправить `connection_help_audio` и `connection_handoff_rss` (EN + RU) — убрать ложное сообщение о том, что подписки на подкасты не готовы.
  - Очистить `OpdsSource.presets` ([OpdsSource.kt](../sources/opds/src/main/kotlin/app/yomu/sources/opds/OpdsSource.kt)): убрать неработающие Feedbooks и ManyBooks, оставить только живые легальные анонимные OPDS (`Project Gutenberg`, `ImWerden`).

#### 1.2. Равноправные удаляемые встроенные источники и защита тайтлов
- **`SourceManager`** ([SourceManager.kt](../data/src/main/kotlin/app/yomu/data/source/SourceManager.kt)):
  - Добавить `RemoveSourceResult` (`Removed`, `BlockedByLibraryTitles(count: Int)`, `NotRemovable`).
  - Добавить `removeSource(id: Long): RemoveSourceResult`:
    1. Запросить `db.catalog().countFavoritesBySource(id)`.
    2. Если `count > 0` → вернуть `BlockedByLibraryTitles(count)` и **не трогать ни `catalog_items`, ни источник**.
    3. Если источник `OPDS` → удалить из `db.sources()` и перезагрузить `opds`.
    4. Если источник встроенный (`builtIn`, кроме `LocalSource`) → добавить `id.toString()` в `settings.removedBuiltInSources`, убрать из `settings.hiddenSources`, удалить строку настроек из `db.sources()`.
    5. Если источник `LocalSource` → вернуть `NotRemovable` (для локальной папки действует очистка/скрытие, а не удаление движка).
  - Добавить `restoreBuiltInSource(id: Long)` — удаляет ID из `settings.removedBuiltInSources` и `settings.hiddenSources`, включает `enabled = true`.
  - Добавить `removedBuiltIns: StateFlow<List<BuiltInSourceDescriptor>>` — список удалённых встроенных источников, чтобы пользователь мог вернуть любой из них в 1 касание.
  - Добавить в `SourceInfo` поле `removable: Boolean` (`kind == Kind.OPDS || kind == Kind.BUILT_IN`).
  - *Edge cases:*
    - **Кэшированные, но НЕ добавленные в библиотеку тайтлы (`favorite = 0`):** не должны блокировать удаление источника (пользователь просто открывал карточку на просмотр). Блокировка срабатывает только при `favorite = 1`.
    - **Расширение подменило встроенный источник (например, внешний APK MangaDex):** `SourceManager` не должен принимать его за встроенный при удалении; `kind == Kind.EXTENSION` удаляется через `ExtensionManager`, а не через `removedBuiltInSources`.
    - **Повторное восстановление ранее скрытого источника:** очистка `hiddenSources` при удалении и восстановлении гарантирует, что восстановленный источник сразу появится в каталоге.
    - **Асинхронная гонка при старте:** `registry` комбинирует `settings.removedBuiltInSources.flow`, поэтому удалённые источники сразу исключаются и из витрины, и из глобального поиска.
    - **Существующие пользователи после обновления:** `removedBuiltInSources` по умолчанию пуст → никто не теряет ни одного источника.

#### 1.3. Приоритет книг и аудиокниг в витрине Discover
- **`CatalogSmartFeedViewModel`** ([CatalogSmartFeedViewModel.kt](../feature/catalog/src/main/kotlin/app/yomu/feature/catalog/CatalogSmartFeedViewModel.kt)):
  - *Проблема:* при первом запуске (`pinned = false`, `lastUsedAt = 0`) сортировка по алфавиту + лимит `HUB_MAX_SECTIONS = 8` вытесняют книги и аудиокниги за пределы витрины (вперёд вылезают `AComics`, `GlobalComix`, `MANGA Plus`, `MangaDex`).
  - *Решение:* при равных `pinned` и `lastUsedAt` учитывать `settings.preferredContentTypes` (выбранный тип контента в онбординге; по умолчанию для новых установок — `BOOK` и `AUDIO` в приоритете), затем `NaturalOrder`.
  - *Edge cases:*
    - Если пользователь уже закреплял источники (`pinned = true`) или пользовался ими (`lastUsedAt > 0`), его порядок **не меняется**.
    - Если в онбординге выбран `StartGoal.MANGA`, в `preferredContentTypes` записывается `MANGA, NOVEL` → манга идёт первой.
    - `YouTubeSource` имеет `SourceContent.AUDIO` → автоматически получает приоритет при выборе аудиокниг.

#### 1.4. Настраиваемые уведомления о новых выпусках RSS/подкастов (по умолчанию выкл.)
- **`NotifyKind`** ([NotificationRules.kt](../data/src/main/kotlin/app/yomu/data/work/NotificationRules.kt)):
  - Добавить `defaultEnabled: Boolean = true` и значение `PODCAST_EPISODES(defaultEnabled = false)`.
  - `NotificationPrefs` получает `optInEnabled: Set<NotifyKind> = emptySet()`; `allows(kind)` возвращает `if (kind.defaultEnabled) kind !in disabled else kind in optInEnabled`.
- **`AudioSubscriptionWorker`** ([Workers.kt](../data/src/main/kotlin/app/yomu/data/work/Workers.kt)):
  - После `subscriptions.refreshAll()` суммировать новые эпизоды (`RefreshResult.Updated` с `added > 0`).
  - Если `addedTotal > 0`, формировать уведомление через `Notifications.notify(..., kind = NotifyKind.PODCAST_EPISODES)` на канале `Notifications.UPDATES` с ID `Notifications.ID_AUDIO_SUBSCRIPTIONS`.
  - *Edge cases:*
    - По умолчанию `notifyAudioEpisodes = false` → `allows(PODCAST_EPISODES) == false` → системное уведомление **не показывается** (и при `false` не спамит даже в тихий час).
    - Режим инкогнито и «Скрывать на экране блокировки» автоматически применяются через `Notifications.applyPrivacy`.
    - Android 13+ без `POST_NOTIFICATIONS` не падает (проверяется внутри `Notifications.notify`).
    - Один и тот же выпуск не триггерит повторное уведомление, потому что `AudioSubscriptionReconciler` помечает `added > 0` только для реально новых GUID.
- **`SettingsNotifications.kt`** ([SettingsNotifications.kt](../feature/settings/src/main/kotlin/app/yomu/feature/settings/SettingsNotifications.kt)):
  - Отображать `PODCAST_EPISODES` в общем списке «Типы уведомлений» (в той же `SettingsCard`, без создания лишних контейнеров), переключатель читает/пишет `settings.notifyAudioEpisodes`.

#### 1.5. Обновление UX (строго по [DESIGN.md](../DESIGN.md))
- **Управление источниками (`CatalogSmartFeedSheets.kt` / `SourcesManagerSheet`):**
  - Разрешить действие «Удалить» для встроенных источников наравне с OPDS (через `ConfirmDialog` с `destructive = true` и явным описанием последствий: скачанные книги останутся, источник можно вернуть позже).
  - При попытке удалить источник, у которого есть сохранённые тайтлы (`BlockedByLibraryTitles`), показывать понятный `snackbar` / сообщение с количеством тайтлов и предложением скрыть источник вместо удаления.
  - Если `removedBuiltIns` не пуст, показывать компактную секцию / действие «Вернуть встроенные источники» внутри существующего листа управления источниками (`SettingsGroup`, без лишних вложенных карточек).
- **Пустая библиотека и лист «Добавить» (`LibraryScreen.kt`):**
  - В `EmptyState` пустой библиотеки сделать тексты максимально ясными для новичка (файлы книг/аудио, каталоги и серверы/подкасты), сохранив существующий компонент `EmptyState` и все отступы/скролл.
  - В `YomuSheet` «Добавить» в `LibraryScreen` разложить действия в две логичные `SettingsGroup` (как уже сделано в строках 1109–1136) с уточнёнными понятными подписями для книг, аудиокниг, серверов и репозиториев — **не ломая** `LocalInsideSheet`, `glassSheetFinish` и `SheetAction`.
- **Онбординг (`Onboarding.kt`):**
  - Сохранять `preferredContentTypes` при завершении онбординга в соответствии с выбранным `StartGoal`.
  - Сохранить без изменений `GlassButton`, `GlassIconButton`, `PagerDots`, `YomuSecondaryButton`, анимации `LocalReduceMotion` и `safeDrawingPadding`.

---

### Этап 2 — Платформа подключаемых источников (APK + JS + JSON-подборки) и OPDS v2
1. **Единые репозитории для всех типов контента:**
   - Поддержка поля `content` (`BOOK`, `AUDIO`, `MANGA`, `NOVEL`) в индексах Yomu APK-репозиториев и фильтрах `ExtensionsScreen` (добавить фильтры «Книги» и «Аудиокниги» рядом с «Манга» и «Ранобэ»).
   - Расширение `LnPluginManager` → `YOMU_JS` (единый JS-контракт для книг и аудиокниг с возвратом `SBookLink` / `MIME_AUDIO_FEED` / `MIME_AUDIO_STREAM`, проверка SHA-256 и лимитов размера).
   - Поддержка `CATALOG_PACK` (JSON-подборки легальных OPDS/RSS-источников, устанавливаемых в 1 клик с автоудалением при снятии).
2. **Протокол OPDS v2:**
   - Автоподстановка `/opds` при вводе корня сервера (`http://host:8080` → пробуем URL, затем `/opds`).
   - Поддержка API-ключей/заголовков (`X-API-Key` для Komga, URL-ключей для Kavita) помимо Basic Auth.
   - Карточки-подсказки Calibre / Calibre-Web / Kavita / Komga в мастере подключения.
3. **Улучшение и вынос открытых каталогов во внешний репозиторий:**
   - LibriVox (фильтр по языку, вкл. RU), Викитека (подборки вместо `list=random`), Open Library (строгий фильтр без DRM), Gutenberg (OPDS fallback), ImWerden (OPDS).
   - Публикация внешнего репозитория с сохранением `sourceId` для бесшовной подмены встроенных модулей.
4. **Очистка мёртвого кода:** аудит и удаление неиспользуемого `RuleCatalogSource` (если заменён `YOMU_JS` + `CATALOG_PACK`) и устаревших `CatalogScreen.kt` / `DiscoverTab.kt`.

---

### Этап 3 — Audiobookshelf и полировка аудиоэкосистемы
1. **Нативный адаптер Audiobookshelf (REST API):**
   - Подключение по URL + логин/пароль или API Token (JWT в `SecretCipher`).
   - Выбор библиотек, просмотр аудиокниг/подкастов, стриминг, скачивание офлайн с главами, двусторонняя синхронизация прогресса через `remote_book_bindings`.
2. **Аудио-UX:**
   - Экран управления RSS-подписками (список, ручное обновление, статус последней проверки, включение/отключение, отписка).
   - Улучшение выбора системных голосов в `ReaderTts` и справка по переносу M4B/папок с ПК.
   - *(Опционально)* Поддержка EPUB 3 Media Overlays (SMIL) для read-along книг.

---

## 5. Проверка дизайн-кода и матрица верификации

Опираемся на [DESIGN.md](../DESIGN.md) и [CONTRIBUTING.md](../CONTRIBUTING.md):

- **Компоненты:** использовать только существующие `core:ui` (`YomuSheet`, `SettingsGroup`, `SheetAction`, `EmptyState`, `ConfirmDialog`, `GlassButton`, `PreferenceSwitch`, `YomuSectionHeader`). Не создавать новые визуальные варианты без причины и не оборачивать каждую строку в отдельную карточку.
- **Liquid Glass:** не добавлять двойное стекло, рамки, градиенты или тени поверх готовых стеклянных поверхностей; сохранять `LocalInsideSheet` внутри `YomuSheet` и `LocalReduceMotion` в переходах.
- **Касания и доступность:** минимум `48 × 48 dp` для интерактивных элементов, локализованный `contentDescription` для самостоятельных иконок, `null` для декоративных, строки строго в `values/` (EN) и `values-ru/` (RU), количества через `<plurals>`.
- **Матрица проверок (без подключённого физического устройства):**
  - *Проверяется автоматически:* компиляция модулей, JUnit 5 тесты логики (`SourceConnectionFlowTest`, `SourceManagerTest`, `NotificationRulesTest`, `CatalogRepositoryTest`), Robolectric smoke/UI тесты (`:app:testDebugUnitTest`, `:feature:catalog:testDebugUnitTest`).
  - *Требует ручной проверки на устройстве (указывать в отчёте как пробел):* живой рендер Liquid Glass (размытие фона Android 12+, AMOLED, динамический акцент), узкий экран 320–360 dp и шрифт 200% на реальном устройстве, тактильный отклик жестов и TalkBack.
