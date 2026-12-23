# UX & Feature Improvements Backlog

Аудит UX и удобных фишек проекта Yomu (по результатам обзора исходного кода).

---

## 1. Обложки и полноэкранный просмотр изображений

Сейчас в проекте уже подключена библиотека `me.saket.telephoto.zoomable` (`ZoomableAsyncImage`), но просмотрщики продублированы в двух закрытых местах:
- `feature/audio/src/main/kotlin/app/yomu/feature/audio/AudioPlayerScreen.kt:1079` — `private fun CoverViewerDialog`
- `feature/reader/src/main/kotlin/app/yomu/feature/reader/ReaderDialogs.kt:546` — `internal fun ImageViewerDialog`

| # | Фишка / улучшение | Где в коде | Приоритет |
|---|---|---|---|
| 1.1 | Вынести единый `FullscreenImageViewer` в `core:ui` (pinch-to-zoom, double-tap, pan) вместо дублирования | `core/ui`, `AudioPlayerScreen.kt`, `ReaderDialogs.kt` | Quick win |
| 1.2 | Сделать обложку на экране тайтла кликабельной → открытие в полный экран (с shared transition) | `feature/catalog/.../TitleScreen.kt:1491, 1505` | Quick win |
| 1.3 | Просмотр обложки локальной книги в полный экран (сейчас тап открывает книгу, а в радиальном меню нет просмотра обложки) | `feature/library/.../BookDetailsScreen.kt:428` | Quick win |
| 1.4 | Просмотр обложки на странице трекера (`TrackerHeader`) | `feature/catalog/.../TrackerTitleScreen.kt:389` | Quick win |
| 1.5 | Просмотр портретов персонажей/стаффа и обложек связанных тайтлов по долгому нажатию | `feature/catalog/.../TitleMetadataSections.kt:184` | Средняя |
| 1.6 | Кнопки «Сохранить в галерею» (`MediaStore`) и «Поделиться изображением» прямо внутри просмотрщика | `FullscreenImageViewer` | Quick win |
| 1.7 | Свайп вниз/вверх для закрытия просмотрщика (сейчас только крестик / системный «Назад») | `FullscreenImageViewer` | Quick win |
| 1.8 | Переключатель «Обложка источника / обложка трекера» и показ разрешения изображения в просмотрщике | `TitleScreen.kt`, `FullscreenImageViewer` | Средняя |
| 1.9 | Кнопка сброса обложки к встроенной обложке файла (если пользователь менял её вручную) | `BookDetailsScreen.kt` | Quick win |
| 1.10 | Понятные accessibility-лейблы (`onLongClickLabel`, `contentDescription`) и лёгкий хаптик для интерактивных обложек | `TitleScreen.kt`, `BookDetailsScreen.kt` | Quick win |

---

## 2. Карточка тайтла (`TitleScreen.kt`) — длинные списки (1000+ глав)

| # | Фишка / улучшение | Где в коде | Приоритет |
|---|---|---|---|
| 2.1 | Подключить существующий `FastScroller` к списку глав (сейчас используется только в `LibraryScreen.kt`) | `core/ui/.../FastScroller.kt`, `TitleScreen.kt` | Quick win |
| 2.2 | Поиск по главам (по названию, номеру, переводчику) | `TitleScreen.kt` | Средняя |
| 2.3 | Диалог «Перейти к главе №…» | `TitleScreen.kt` | Quick win |
| 2.4 | Кнопки быстрого перехода «Наверх» / «Вниз» при прокрутке длинного списка глав | `TitleScreen.kt` | Quick win |
| 2.5 | Копирование заголовка, автора и описания (долгое нажатие → `copyText` + снекбар/хаптик) | `TitleScreen.kt:1445, 1453` | Quick win |
| 2.6 | Выделение фрагмента описания (`SelectionContainer`) в раскрытом виде | `TitleScreen.kt:1590` | Quick win |
| 2.7 | Быстрое добавление тега в избранное / копирование тега по долгому нажатию на чип (без открытия списка из 400+ тегов) | `TitleTags.kt:148` | Quick win |
| 2.8 | Проверить и выровнять дублирование кнопки «В библиотеку» (сердечко в топ-баре vs широкая кнопка в теле экрана) | `TitleScreen.kt:468` | Quick win |
| 2.9 | Быстрое переключение между версиями/переводами и трекером рядом с именем источника | `TitleScreen.kt` | Средняя |

---

## 3. Карточка локальной книги (`BookDetailsScreen.kt`)

| # | Фишка / улучшение | Где в коде | Приоритет |
|---|---|---|---|
| 3.1 | Копирование названия, автора и серии по долгому нажатию в `BookHeaderText` | `BookDetailsScreen.kt:794` | Quick win |
| 3.2 | `SelectionContainer` для раскрытого описания книги | `BookDetailsScreen.kt:600` | Quick win |
| 3.3 | Карточка «О файле»: путь/источник импорта, дата добавления, дата последнего чтения, ISBN/идентификатор, копирование имени файла | `BookDetailsScreen.kt` | Средняя |
| 3.4 | Унифицировать оценку с `TitleScreen` — встроенный ряд из 5 звёзд (`RatingStars`) прямо на карточке без обязательного открытия `RatingDialog` | `BookDetailsScreen.kt:653` | Quick win |

---

## 4. Читалка (`feature/reader`, `reader-manga`, `reader-pdf`)

| # | Фишка / улучшение | Где в коде | Приоритет |
|---|---|---|---|
| 4.1 | В сетке страниц (`PagesSheet`): быстрый переход к номеру страницы (для PDF/манги на 300+ страниц) | `feature/reader/.../ReaderPagesSheet.kt` | Quick win |
| 4.2 | В мини-плеере TTS (`TtsMiniPlayerOverlay`): чип/индикатор таймера сна (добавить +5 мин или выключить, не открывая настройки) | `feature/reader/.../TtsMiniPlayerOverlay.kt` | Quick win |
| 4.3 | В `ReaderPagesSheet` добавить быстрый фильтр «Непрочитанные / Закладки / Все» (сейчас есть только `onlyMarked`) и подсчёт выбранных страниц | `feature/reader/.../ReaderPagesSheet.kt` | Quick win |
| 4.4 | Единый жест закрытия (свайп вниз) и кнопки «Сохранить / Поделиться» в просмотре иллюстраций внутри EPUB/манги | `feature/reader/.../ReaderDialogs.kt:546` | Quick win |

---

## 5. Библиотека (`LibraryScreen.kt`) и каталог (`GlobalSearchScreen.kt`)

| # | Фишка / улучшение | Где в коде | Приоритет |
|---|---|---|---|
| 5.1 | История недавних поисковых запросов с быстрым очищением | `LibraryScreen.kt`, `GlobalSearchScreen.kt` | Средняя |
| 5.2 | Фильтр «Скрыть уже добавленные в библиотеку» в глобальном поиске | `feature/catalog/.../GlobalSearchScreen.kt` | Средняя |

---

## 6. История, аннотации, загрузки, профиль и настройки

| # | Фишка / улучшение | Где в коде | Приоритет |
|---|---|---|---|
| 6.1 | Подключить `FastScroller` к `HistoryScreen` и `AnnotationsScreen` | `HistoryScreen.kt`, `AnnotationsScreen.kt` | Quick win |
| 6.2 | Быстрый фильтр по типу контента (книги / манга / ранобэ / аудио) в истории чтения | `feature/library/.../HistoryScreen.kt` | Средняя |
| 6.3 | Кнопка «Случайная цитата / заметка» в `AnnotationsScreen` для повторения сохранённых выдержек | `feature/annotations/.../AnnotationsScreen.kt` | Quick win |
| 6.4 | В `Downloads`: фильтр по статусу (Активные / Ошибки / Завершённые) и кнопка «Повторить все ошибки» | `feature/downloads/.../Downloads.kt` | Quick win |
| 6.5 | В `SettingsSearch`: расширить `SEARCH_ALIASES` (RU + EN) для бэкапа, синхронизации, TTS/озвучки, словарей, переводчика, обрезки/полей манги, обложки | `feature/settings/.../SettingsSearch.kt:65` | Quick win |
| 6.6 | В `ProfileScreen`: разрешить установку собственной картинки из галереи в качестве аватара (сейчас только 16 эмодзи или буква) | `app/.../profile/ProfileScreen.kt:118` | Средняя |

---

## 7. Ночное чтение, PDF и старт приложения

| # | Фишка / улучшение | Где в коде | Приоритет |
|---|---|---|---|
| 7.1 | Умная тёмная тема для PDF — перекраска фона/текста без превращения встроенных фото и графиков в негатив | `feature/reader-pdf/.../PdfReaderView.kt` | Средняя |
| 7.2 | Опция «Открывать последнюю книгу при запуске» (**по умолчанию выключена**) | `feature/settings`, `app` | Quick win |
| 7.3 | Регулировка яркости ниже системного минимума (dim overlay) через свайп по левому краю (расширение `EdgeGestures`) | `feature/reader/.../EdgeGestures.kt`, `ReaderScreen.kt` | Quick win |
| 7.4 | Контроль яркости шрифта в тёмной/AMOLED теме — пресеты с мягким серым текстом на чёрном фоне вместо слепящего `#FFFFFF` | `feature/reader-epub/.../ReaderCss.kt`, `feature/reader/.../ReaderSettingsSheet.kt` | Quick win |

---

## Рекомендуемый порядок внедрения

1. **Пакет 1 (Обложки):** 1.1–1.4, 1.6, 1.7, 1.9, 1.10
2. **Пакет 2 (Навигация по длинным спискам):** 2.1, 2.3, 2.4, 6.1
3. **Пакет 3 (Копирование и мелочи карточек):** 2.5–2.7, 3.1, 3.2, 3.4
4. **Пакет 4 (Читалка, ночной режим и загрузки):** 4.1, 4.2, 4.4, 6.4, 6.5, 7.2, 7.3, 7.4
5. **Пакет 5 (Поиск, библиотека и PDF):** 2.2, 5.1, 5.2, 6.2, 6.3, 7.1
