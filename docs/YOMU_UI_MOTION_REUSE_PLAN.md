# Yomu · План развития анимаций, плавных иконок, Liquid Glass и переиспользования UI

23 декабря 2026 · Дополняет и объединяет [YOMU_LIQUID_MOTION.md](YOMU_LIQUID_MOTION.md), [YOMU_UX_MOTION_PLAN.md](YOMU_UX_MOTION_PLAN.md) и [COMPONENTS.md](COMPONENTS.md).

---

## 1. Аудит текущего состояния

В `core:ui` уже реализована зрелая база Liquid Glass и движения (`Motion.kt`, `GlassFinish.kt`, `GlassConnections.kt`, `LiquidActionDock.kt`, `DockIcon.kt`, `ActionIcons.kt`, `YomuControls.kt`, `YomuCard.kt`), но в фича-модулях она используется фрагментарно:

| Категория | Текущее состояние в `feature/*` и `app/` | Проблема |
|---|---|---|
| Сырые кнопки | `IconButton` (316), `Button` (206), `TextButton` (146) | Обходят `GlassControlSurface`, `liquidPull`, контактный блик и единые 48 dp цели |
| Сырые карточки | `Card` (155) против `YomuCard` (75) | Нет `glassCardPress`, единых скруглений и AMOLED-контура `yomuCardBorder()` |
| Сырые контролы | `Switch` (109 vs `YomuSwitch` 15), `ListItem` (53), `CircularProgressIndicator` (51 vs `ExpressiveLoadingIndicator` 9), `Slider` (50 vs `ExpressiveSlider` 7), `LinearProgressIndicator` (44), `PullToRefreshBox` (9), `TabRow` (9), `Checkbox` (8 vs `YomuCheckbox` 31), `TextField` (5), `AlertDialog` (3), `BadgedBox` (3) | Нет единого отклика стекла/сжатия, хаптики и фирменных анимаций |
| Разрозненные переходы | `AnimatedVisibility` (28), `AnimatedContent` (22), `Crossfade` (8), `animateContentSize` (6) в `feature/*` | Дефолтные Material-тайминги, местами игнорируют `LocalReduceMotion` |
| Неиспользуемые в `core:ui` | `PopIcon` (0), `ConnectedActionButtons` (0), `ExpressiveDialog` (0) | Заготовки не внедрены, `ExpressiveDialog` дублирует `YomuDialog` (72 вызова) |
| Иконки | `Icons.*` (2 044) против `ActionIcons` (360) | Процедурная плавная анимация есть только у 5 вкладок в `DockIcon.kt` |

**Распределение сырых Material-вызовов по модулям (1 030 всего):**
1. `feature/catalog` — **369** (кнопки 259, карточки 68, лоадеры 26, контролы 16)
2. `feature/reader` + `feature/reader-manga` — **194** (Switch/Slider 87, кнопки 80, карточки 22, лоадеры 5)
3. `feature/settings` — **103** (кнопки 59, Switch/Slider 28, карточки 10, лоадеры 6)
4. `feature/editor` — **103** (кнопки 75, Switch/Slider 21, карточки 5, лоадеры 2)
5. `app` — **59** (карточки 29, кнопки 25, лоадеры 5)
6. `feature/dictionary` (51), `feature/audio` (49), `feature/library` (49), `feature/downloads` (22), `feature/translator` (17), `feature/annotations` (14).

---

## 2. Интеграция со стилем Liquid Glass

Все новые и дорабатываемые компоненты **строятся поверх существующей системы Liquid Glass** в `core:ui`, а не рядом с ней:

1. **Единые роли поверхности (`GlassFinishRole`):**
   - `Tool` (`18.dp` blur, `upperRim 0.13`, `lowerRim 0.16`) — кнопки, чипы, переключатели, бейджи-капсулы, сегментированные группы.
   - `Search` (`18.dp`) — поля ввода, раскрывающиеся панели фильтров и скорости плеера.
   - `TopBar` (`17.dp`) — закреплённые верхние панели.
   - `Dock` (`28.dp`) — нижняя навигация, `YomuFab`, `LiquidActionDock`, плавающая панель массовых действий.
   - `Menu` (`22.dp`) — `YomuDropdownMenu`, `YomuSnackbar`, `QuickMenu`, `YomuSheet` / `YomuDialog`.
2. **Контракт размытия (`GlassBackdrop`):**
   - На уже размытых панелях (тулбар, док, шторка) использовать только `GlassBackdrop.AlreadyBlurred` — **запрещено двойное размытие**.
   - На строках длинных списков и карточках сеток (`YomuCard`, `SelectionPress`, `SwipeActionsBox`) — **без `Haze` blur** (тональные поверхности + `glassCardPress` + `yomuCardBorder()` на AMOLED).
   - Учитывать `LocalGlassBacking` для светлых/пёстрых обложек, `LocalThemeConfig.current.vividGlassButtons` и `LocalThemeConfig.current.paperPressEnabled`.
3. **Живое слияние (`GlassSurfaceGroup` + `GlassConnections.kt`):**
   - Любая новая кнопка или группа контролов на стекле подключается через `GlassControlSurface` / `glassControlPress` / `glassFinishedPress`, чтобы сохранялись:
     - `liquidPull` (направленная деформация под пальцем: `GLASS_FOLLOW_STIFFNESS = 900f`, `GLASS_RETURN_STIFFNESS = 265f`, `GLASS_RETURN_DAMPING = 0.38f`),
     - контактный блик (`BlendMode.SrcAtop`),
     - перемычка `drawNeck` между близкими элементами одной `GlassSurfaceGroup` (например, в `ConnectedActionButtons`, `LiquidActionDock`, панели массовых действий и раскрытии скорости плеера).
   - На Android < 13 (`!supportsGlassMaterial()`) или при `LocalReduceMotion.current == true` — автоматический аккуратный фолбэк без потери геометрии, ободка (`rim`) и читаемости.
4. **Совместимость с «живым стеклом» при анимации иконок:**
   - Пока стекло активно деформируется под пальцем (`pressure > 0`), амплитуда внутреннего жеста иконки уменьшается вдвое; основная плавная фаза иконки раскрывается на отпускании (как в [YOMU_LIQUID_MOTION.md](YOMU_LIQUID_MOTION.md)).
   - Внешний размер и hit-target (≥ 48 dp) кнопки никогда не скачут; вся трансформация идёт через `graphicsLayer` и `Canvas`.

---

## 3. Шкала темпа в `YomuMotion` (включая плавные иконки «Velvet»)

В [Motion.kt](../core/ui/src/main/kotlin/app/yomu/core/ui/components/Motion.kt) закрепляются 4 уровня темпа. Иконки намеренно **плавные и неспешные** (в едином характере с `DockIcon.kt`), без резких «дёрганых» скачков:

| Уровень | Токены в `YomuMotion` | Кривая / пружина | Назначение |
|---|---|---|---|
| **1. Тактильный отклик (`Press`)** | `PRESS_DOWN_MS = 90`, `PRESS_UP_MS = 180` | `GlassEase`, `pressReturnSpring()`, `liquidPull` | Сжатие кнопок, карточек (`0.975f`), чипов, отклик стекла под пальцем |
| **2. Плавные иконки (`IconVelvet`)** *(новое)* | `ICON_MORPH_MS = 460`, `ICON_GESTURE_MS = 580`, `ICON_SPIN_MS = 680` | `IconEase = CubicBezierEasing(0.22f, 0.08f, 0.18f, 1f)` и S-кривая `velvetGesture(t, overshoot)` | Все анимированные иконки (`AnimatedActionIcons.kt`, `DockIcon.kt`, `YomuStar`) |
| **3. Состояния и виджеты (`State`)** | `COUNTER_MS = 380`, `PROGRESS_MS = 520`, `SNACKBAR_ENTER_MS = 420`, `FAB_MORPH_MS = 440` | `GlassEase`, `spatialSpring()` | `AnimatedCounter`, `YomuProgressBar`, `YomuBadge`, `SelectionPress`, bulk-бар, `YomuSnackbar`, `YomuFab`, `GlassTextField` |
| **4. Слои и раскрытия (`Layout`)** | `SEARCH_OPEN_MS = 400`, `EXPAND_MS = 360..460`, `COLLAPSE_MS = 280` | `ScreenEase`, `IconEase` | `SearchTransition`, `CollapsibleSection`, `ExpandableText`, `motionItem()`, раскрытие капсулы фильтров и скорости плеера |

> **Правило прерываемости:** все анимации на базе `Animatable` / `animate*AsState` должны быть прерываемыми (повторный тап или смена вкладки плавно разворачивает движение из текущей точки, не блокируя навигацию и запись данных). При `LocalReduceMotion.current == true` — мгновенный переход (`snap()`).

---

## 4. Полная карта компонентов и анимаций

### 4.1. Кнопки, чипы и базовые контролы (`YomuControls.kt`, `GlassFinish.kt`, `ConnectedActionButtons.kt`)
- **`GlassButton` (улучшение):** добавить опциональные состояния `loading: Boolean` и `done: Boolean` с плавным переходом содержимого (`MotionContent` + `ExpressiveLoadingIndicator` / `ActionIcons.Check`) при стабильной ширине кнопки.
- **`YomuTextButton` (новый):** замена 146 сырых `TextButton`. Подключает `GlassControlSurface` / `pressPulse` с мягким pill-контуром и откликом стекла.
- **`GlassIconButton` (единый стандарт):** замена 316 сырых `IconButton`, поддержка `GlassBackdrop.AlreadyBlurred` для баров и `Solid` для карточек.
- **`ConnectedActionButtons` (доработка и внедрение):** анимированный морфинг скруглений активного сегмента (`6.dp → 24.dp` за `320 ms`) + общая `GlassSurfaceGroup` (живая перемычка между соседними кнопками). Внедрить на экране тайтла (`В библиотеке · Скачать · Трекер`) и в читалке.
- **`YomuFilterChip` / `YomuInputChip`:** морфинг формы `12.dp → 24.dp` (`rememberMorphingShape`), плавное выдвижение галочки / минуса исключения, фиксированная стабильность соседних чипов.
- **`YomuSwitch`:** упругое растяжение ползунка (thumb stretch `18.dp → 22.dp`) во время удержания/перехода + мягкое свечение на траектории + `glassControlPress`. Заменить 109 сырых `Switch`.
- **`YomuCheckbox` и `YomuTriStateCheckbox` ([ChoiceControls.kt](../core/ui/src/main/kotlin/app/yomu/core/ui/components/ChoiceControls.kt)):**
  - Плавная прорисовка штриха галочки (`PathMeasure` / `trimPathEnd`, `380–420 ms`, `IconEase`) вместо простого `scale + alpha`.
  - Лёгкое сжатие рамки при нажатии (`90 ms → pressReturnSpring()`) и мягкое заполнение заливки.
  - Для три-стейт (`Off ↔ On (✓) ↔ Indeterminate / Exclude (−)`, включая `TabChoiceMark` и фильтры каталога): плавный морфинг между галочкой и минусом без резкого переключения иконки.
  - Заменить оставшиеся 8 сырых `Checkbox`.
- **`YomuRadioButton` ([ChoiceControls.kt](../core/ui/src/main/kotlin/app/yomu/core/ui/components/ChoiceControls.kt)):** плавное нарастание внутреннего круга (`360 ms`, `IconEase`) + мягкое утолщение внешнего кольца и тактильное сжатие при нажатии.
- **`OptionTiles` ([OptionTiles.kt](../core/ui/src/main/kotlin/app/yomu/core/ui/components/OptionTiles.kt)):** плавный перелив контура и подложки при ведении пальцем (scrub) + деликатное сжатие активной плитки.
- **`YomuSegmentedTabs` / `PillTabRow`:** мигрировать 9 сырых `TabRow` / `ScrollableTabRow` на общую скользящую стеклянную капсулу.
- **`YomuProgressBar`:** заменить 44 сырых `LinearProgressIndicator` на единую плавную шкалу (`520 ms`, `IconEase`).
- **`YomuListItem` (новый):** замена 53 сырых `ListItem` (в 21 файле) — единая строка с `pressPulse` / `PaperPressIndication`, встроенным `YomuSwitch`/`YomuCheckbox`/`ExpandChevronIcon` и единой геометрией.
- **`YomuPullToRefresh` (новый):** замена 9 сырых `PullToRefreshBox` — стеклянная капсула `GlassFinishRole.Tool` с `RefreshSpinIcon` / `ExpressiveLoadingIndicator` и мягким haptic на пороге срабатывания.
- **Встроенная хаптика в `core:ui`:** `rememberHaptic()` (tick при переключении `YomuSwitch` / `YomuCheckbox` / `YomuRadioButton` / `YomuFilterChip` / `ConnectedActionButtons` / `YomuRatingBar`, confirm при завершении действия) вшивается в сами компоненты `core:ui`, чтобы отклик работал одинаково на всех экранах автоматически.
- **Унификация сырых переходов (`feature/*`):** перевести 28 `AnimatedVisibility`, 22 `AnimatedContent`, 8 `Crossfade` и 6 `animateContentSize` на общие хелперы `core:ui` (`ExpandVisibility`, `MotionContent`, `yomuAnimateContentSize()`) с едиными кривыми `YomuMotion` и обязательным `LocalReduceMotion`.
- **`EmptyState` / `ErrorState` ([States.kt](../core/ui/src/main/kotlin/app/yomu/core/ui/components/States.kt)):** мягкое появление иконки и текста (`fade + translateY 8.dp`), замена внутреннего `TextButton` на `YomuTextButton`.
- **Очистка дублей:** удалить неиспользуемый `ExpressiveDialog.kt` (0 вызовов), оставив `YomuDialog` единственным владельцем диалогов.

### 4.2. Плавные иконки (`ActionIcons.kt` + новый `AnimatedActionIcons.kt`)
Вынести из `DockIcon.kt` общую функцию `velvetGesture(t, overshoot)` в `Motion.kt` и реализовать 12 переиспользуемых иконок в единой сетке `24 dp`, обводке `1.9f`, `StrokeCap.Round` (чистый Compose `Canvas` / `graphicsLayer`, кешируемые `Path`, без Lottie):

| Компонент | Анимация (темп `IconVelvet`) | Где переиспользуется |
|---|---|---|
| `BookmarkAnimatedIcon` | Плавное опускание ленты + наполнение снизу вверх (`580 ms`) | Карточка тайтла, читалка, аннотации, библиотека |
| `DownloadStateIcon` | 3 фазы: стрелка в лоток → плавная дуга реального прогресса → прорисовка ✓ (`460–580 ms`) | Список глав, карточка тайтла, каталог, `feature:downloads` |
| `RefreshSpinIcon` | Мягкий оборот 360° с плавным доездом (`680 ms`) + непрерывное вращение при `refreshing` | Каталог, библиотека, источники, обновления, трекеры |
| `PlayPauseMorphIcon` | Плавный морфинг треугольника в две полосы и обратно (`460 ms`) | `feature:audio`, TTS в читалке, мини-плеер |
| `AudioWaveIcon` | 4 мягко дышащих столбика (`750–1000 ms`, не мигают резко) | Индикатор активного воспроизведения TTS / аудиокниги |
| `SearchCloseMorphIcon` | Поворот 90° + перетекание лупы в крестик (`460 ms`) | `CollapsibleSearchHeader`, поиск в библиотеке, каталоге и настройках |
| `FilterAdjustIcon` | Два бегунка плавно разъезжаются по направляющим (`480 ms`) | Каталог, глобальный поиск, библиотека |
| `SortDirectionIcon` | Плавный разворот стрелки `0° ↔ 180°` (`460 ms`) | Сортировка в библиотеке, каталоге, главах |
| `VisibilitySlashIcon` | Прорисовка диагональной черты + приглушение зрачка (`460 ms`) | Инкогнито, скрытие обложек, пароли/токены |
| `BellSwingIcon` | Мягкое затухающее качание от верхней точки (`680 ms`) | Новые главы, уведомления об обновлениях |
| `CopyCheckIcon` | Исчезновение листов + прорисовка галочки (`460 ms`) | `CopyActionButton` и `CopyIconButton` в `States.kt` |
| `DeleteLidIcon` | Приподнятие и наклон крышки корзины при нажатии/арминге свайпа (`460 ms`) | `SwipeActionsBox`, удаление глав/книг/закладок |
| `ExpandChevronIcon` | Плавный поворот `0° ↔ 180°` (`460 ms`, `IconEase`) | `CollapsibleSection`, `ExpandableText`, группы глав |
| `YomuRatingBar` | Каскадная волна `YomuStar` (`65 ms` задержка на звезду, `480 ms`) | `RatingDialog`, карточка трекера |

### 4.3. Счётчики, бейджи и прогресс *(новые переиспользуемые компоненты в `core:ui`)*
- **`AnimatedCounter`:** «барабанная» прокрутка отдельных цифр вверх/вниз (`380 ms`, `IconEase`) с `tabular-nums` и резервированием ширины (чтобы `9 → 10` не дёргало соседние элементы). Применение: непрочитанные главы, счётчик выбранных книг в bulk-баре, страницы в читалке, стрик и метрики в `ProfileScreen` / `ActivityBentoCards`.
- **`YomuProgressBar`:** плавное заполнение (`520 ms`, `IconEase`) для прогресса чтения на карточках/обложках и прогресса загрузки.
- **`YomuBadge`:** плавное появление/исчезновение (`scale + alpha`) и лёгкий импульс при изменении значения (капсула числа фильтров, бейдж непрочитанных глав).

### 4.4. Выделение, списки, обложки и свайпы
- **`SelectionPress` v2 ([SelectionPress.kt](../core/ui/src/main/kotlin/app/yomu/core/ui/components/SelectionPress.kt)):**
  - Анимировать толщину акцентной рамки `0.dp → 2.dp` (`animateDpAsState`).
  - Заменить резкий `if (selected) Icon(...)` на плавное появление круглой стеклянной/акцентной отметки (`scale 0→1 + alpha`, `380 ms`).
  - **Bulk Action Bar (`LiquidActionDock` / стеклянная капсула):** при первом выборе из отметки вырастает `AnimatedCounter`, затем проявляются команды; при снятии последнего — обратный ход.
- **`SwipeActionsBox` ([SwipeActions.kt](../core/ui/src/main/kotlin/app/yomu/core/ui/components/SwipeActions.kt)):**
  - Непрерывный рост масштаба иконки (`0.75f → 1.15f`) и насыщенности фона по прогрессу свайпа вместо резкого переключения `1f → 1.25f`.
  - Для деструктивного свайпа подключить `DeleteLidIcon`.
- **Списки, сетки и обложки:**
  - Единый `motionItem()` на всех `LazyColumn` / `LazyVerticalGrid` (библиотека, каталог, главы, загрузки, история).
  - Мягкий `Crossfade` обложек при загрузке из Coil и плавная смена `Skeleton → Data` через `StateContent`.

### 4.5. Поля ввода, раскрытие, шторки, FAB, снекбары и HUD читалки
- **`GlassTextField`:** плавное появление/скрытие кнопки очистки `×` (`scale + rotate 90°`, `360 ms`), мягкая подсветка контура при фокусе. Сохранить `SearchTransition` (`400 ms` / `300 ms`, порог текста 58%, фокус 90%).
- **`ExpandableText` (новый):** переиспользуемый блок с `animateContentSize(tween(460, IconEase))` + `ExpandChevronIcon` для аннотации тайтла, заметок и деталей ошибок.
- **`YomuSnackbarHost` ([YomuSnackbar.kt](../core/ui/src/main/kotlin/app/yomu/core/ui/components/YomuSnackbar.kt)):**
  - Плавный выезд снизу + `scale 0.94 → 1.0` (`420 ms`), тонкая полоска оставшегося времени (опционально).
  - Заменить внутренние сырые `IconButton` / `TextButton` на `GlassIconButton` / `YomuTextButton`.
- **`YomuFab` ([YomuFab.kt](../core/ui/src/main/kotlin/app/yomu/core/ui/components/YomuFab.kt)):** плавное сворачивание/разворачивание текста при скролле (`440 ms`, сохраняя `GlassFinishRole.Dock` и `liquidPull`).
- **`FastScroller`:** плавное появление/затухание бегунка и всплывающего стеклянного пузыря буквы/главы.
- **Читалка и аудио:**
  - Синхронный выезд верхнего/нижнего HUD читалки (`translateY + alpha`) без сдвига текста/WebView.
  - Раскрытие капсулы скорости плеера вдоль `PlayerUtilityBar` (`360–400 ms`, `GlassFinishRole.Search`) по образцу `SearchTransition`.
  - Замена 50 сырых `Slider` на `ExpressiveSlider` (с пузырём значения) и 51 `CircularProgressIndicator` на `ExpressiveLoadingIndicator`.

---

## 5. Поэтапная дорожная карта

### Этап 1 · Ядро `core:ui` (Motion + Liquid Glass контролы)
- [ ] Добавить токены `IconVelvet` (`ICON_MORPH_MS`, `ICON_GESTURE_MS`, `ICON_SPIN_MS`, `IconEase`, `velvetGesture`) в `Motion.kt`.
- [ ] Добавить `YomuTextButton` и состояния `loading`/`done` в `GlassButton`.
- [ ] Обновить `YomuFilterChip`, `YomuSwitch`, `ConnectedActionButtons`, `SelectionPress`, `SwipeActionsBox`, `YomuSnackbarHost`, `YomuFab`, `GlassTextField`.
- [ ] Удалить неиспользуемый `ExpressiveDialog.kt`.

### Этап 2 · Плавные иконки и новые виджеты `core:ui`
- [ ] Расширить `ActionIcons.kt` недостающими глифами в сетке `24 dp` / `1.9f`.
- [ ] Создать `AnimatedActionIcons.kt` (12+ плавных иконок с поддержкой `LocalReduceMotion`).
- [ ] Создать `AnimatedCounter.kt`, `YomuProgressBar.kt`, `YomuBadge.kt`, `ExpandableText.kt`, `YomuRatingBar.kt`.
- [ ] Обновить `CopyActionButton` / `CopyIconButton` и `CollapsibleSection` на новые плавные иконки.

### Этап 3 · Полная миграция ВСЕХ модулей программы (политика 0 остатков)
Изменения применяются **по всей программе целиком** (все 13 UI-модулей), а не выборочно на 1–2 экранах. Критерий завершения каждого модуля — **0 сырых Material-контролов** из запрещённого списка (кроме явно задокументированных технических исключений):

1. **`feature:catalog`** (369 сырых базовых вызовов + `PullToRefreshBox`, `ListItem`, `LinearProgressIndicator`) — карточки, кнопки, фильтры, теги, загрузки, экран тайтла (`ConnectedActionButtons` + `BookmarkAnimatedIcon` + `ExpandableText`).
2. **`feature:reader` + `feature:reader-manga` + `feature:reader-epub` + `feature:reader-pdf`** — 54 `Switch` → `YomuSwitch`, 33 `Slider` → `ExpressiveSlider`, панели HUD → `GlassIconButton` + `BookmarkAnimatedIcon` + `PlayPauseMorphIcon` + `AudioWaveIcon`.
3. **`feature:settings` + `feature:editor`** — 32 `Switch` → `YomuSwitch`, 17 `Slider` → `ExpressiveSlider`, строки → `YomuListItem`, карточки/кнопки → `YomuCard` / `GlassButton` / `YomuSecondaryButton`.
4. **`feature:library` + `feature:downloads` + `feature:audio`** — `SelectionPress` v2 + bulk-бар, `DownloadStateIcon`, `YomuProgressBar`, `PlayPauseMorphIcon`, капсула скорости плеера, `YomuPullToRefresh`.
5. **`app` + `feature:dictionary` + `feature:translator` + `feature:annotations`** — профиль (`AnimatedCounter` в `ActivityBentoCards`), онбординг, словарь/флешкарты, переводчик, аннотации, оставшиеся `AlertDialog` (3), `Checkbox` (8), `TabRow` (9), `ListItem`, `LinearProgressIndicator`.

### Этап 4 · Защита от регрессий и финальный сквозной аудит
- [ ] Добавить правило в Detekt (`ForbiddenImport`) для `feature/*` и `app`: запретить прямые импорты `material3.Switch`, `Slider`, `AlertDialog`, `Checkbox`, `TriStateCheckbox`, `RadioButton`, `LinearProgressIndicator`, `CircularProgressIndicator`, `TabRow`, `ScrollableTabRow`, `PullToRefreshBox`, `ListItem`, `Button`, `IconButton`, `TextButton`, `Card` (разрешить только внутри `core:ui`).
- [ ] Прогнать финальный скрипт аудита по всем 13 модулям — подтвердить **0 несанкционированных сырых виджетов** и замену повторяющихся `Icons.*` на `ActionIcons` / `AnimatedActionIcons`.
- [ ] Расширить Compose/Roborazzi тесты (`ExpressiveUiScreensTest`, `MotionTransitionsScreensTest`, `GlassInteractionsTest`, `DockScreensTest`):
  - Проверка контрольных кадров (0%, 50%, 100%) и прерываний (повторный тап на 30% и 70%).
  - Проверка `LocalReduceMotion = true` (мгновенное конечное состояние).
  - Проверка доступности: touch target ≥ 48 dp, корректные `contentDescription` / `stateDescription`, светлая / тёмная / AMOLED темы.
  - Проверка производительности на 60/120 Гц: отсутствие новых слоёв `Haze` blur внутри списков и отсутствие лишних рекомпозиций при анимации.
