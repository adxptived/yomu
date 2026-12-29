<p align="right">
  <a href="README.md">English</a> · <b>Русский</b>
</p>

<p align="center">
  <img src="branding/app-icons/yomu-mark.png" width="104" alt="Yomu">
</p>

<h1 align="center">Yomu · 読む</h1>

<p align="center">
  <b>Книги, манга, ранобэ и аудиокниги — в одном Android-приложении.</b><br>
  Бесплатно, открытый код, без рекламы и аккаунтов. Библиотека хранится у вас на устройстве.
</p>

<p align="center">
  <a href="https://github.com/adxptived/yomu/releases/latest">
    <img src="https://img.shields.io/badge/Скачать_APK-Последний_релиз-8f7bd6?style=for-the-badge&logo=android&logoColor=white" alt="Скачать APK">
  </a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/adxptived/yomu">
    <img src="https://img.shields.io/badge/Открыть_в-Obtainium-6e56cf?style=for-the-badge&logo=github&logoColor=white" alt="Открыть в Obtainium">
  </a>
</p>

<p align="center">
  <a href="https://github.com/adxptived/yomu/releases/latest"><img src="https://img.shields.io/github/v/release/adxptived/yomu?label=version&color=8f7bd6&style=flat-square" alt="Последний релиз"></a>
  <a href="https://github.com/adxptived/yomu/releases"><img src="https://img.shields.io/github/downloads/adxptived/yomu/total?color=8f7bd6&style=flat-square" alt="Скачивания"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+">
  <a href="https://github.com/adxptived/yomu/releases/tag/nightly"><img src="https://img.shields.io/badge/nightly-APK-2b2738?style=flat-square" alt="Nightly"></a>
</p>

---

## Скриншоты

| Библиотека | Каталог | Карточка тайтла |
|:---:|:---:|:---:|
| [![](guide/screenshots/library.png)](guide/screenshots/library.png) | [![](guide/screenshots/catalog.png)](guide/screenshots/catalog.png) | [![](guide/screenshots/details.png)](guide/screenshots/details.png) |

| Ридер и словарь | Манга-ридер | Активность |
|:---:|:---:|:---:|
| [![](guide/screenshots/reader.png)](guide/screenshots/reader.png) | [![](guide/screenshots/manga.png)](guide/screenshots/manga.png) | [![](guide/screenshots/journal.png)](guide/screenshots/journal.png) |

## Что умеет Yomu

- **Книги и документы** — EPUB, PDF (обрезка полей, перекомпоновка текста, выделения прямо в файле), FB2, MOBI/AZW3, DOCX (режим страниц A4), TXT, HTML, озвучка (TTS) и пресет для E-ink.
- **Манга, комиксы и ранобэ** — CBZ/CBR/CB7 и папки с картинками, RTL / вебтун / развороты, авторезка широких страниц и бесшовный переход между онлайн-главами без экранов загрузки.
- **Источники и расширения** — встроенные **MangaDex, MANGA Plus, Webtoons, GlobalComix, AComics, RanobeLib, NovelBin, Gutenberg, Standard Ebooks, LibriVox и YouTube**. Подключайте любые **репозитории расширений Mihon/Tachiyomi** (по ссылкам `mihon://` и `tachiyomi://`), **JS-плагины LNReader**, **OPDS-каталоги** (**Calibre, Kavita, Komga**) и JSON Catalog Packs. Есть глобальный поиск, миграция тайтлов между источниками с переносом прогресса, обход Cloudflare через встроенный браузер и импорт бэкапов **Mihon (`.tachibk`) и Kotatsu**.
- **Офлайн-загрузка** — скачивание глав манги и ранобэ (1/5/10/25 следующих, все непрочитанные или весь тайтл), книг из OPDS, подкастов и аудио с YouTube. **Автоскачивание новых глав** при проверке обновлений, **подгрузка следующих глав во время чтения**, очередь с приоритетами и автоповторами, параллельная загрузка страниц, упаковка в CBZ, режим «только по Wi-Fi» и автоудаление прочитанного.
- **Трекеры** — автоматическая синхронизация прочитанных глав, статусов, дат и оценок с **Shikimori, AniList, MyAnimeList, Kitsu и MangaUpdates** (как для онлайн-тайтлов, так и для локальных книг и манги). Работает с офлайн-очередью и переносит привязки из бэкапов Mihon.
- **Аудиокниги и подкасты** — полноэкранный плеер с двусторонней синхронизацией **Audiobookshelf**, RSS-подкастами, видео и плейлистами YouTube как главами, ReplayGain, пропуском тишины, таймером сна и офлайн-скачиванием.
- **Словари, перевод и OCR** — офлайн-словари **StarDict / DSL / JMdict / Wiktionary** по тапу на слово, перевод страниц и целых книг (ML Kit, DeepL, LibreTranslate, OpenAI-совместимые LLM), **OCR-перевод облачков в манге**, карточки SM-2 и экспорт в Anki.
- **Синхронизация и редактор** — **WebDAV, приватный GitHub-репозиторий, Dropbox, OneDrive или общая папка** (с экраном конфликтов), плюс встроенный редактор EPUB и манги.
- **Комфорт и приватность** — полупрозрачный Material 3 (**Yomu Glass**), AMOLED и Material You, радиальное меню по долгому тапу, умные полки, оценки и тир-листы, статистика и серии чтения, 5 виджетов, PIN/биометрия, строгий режим инкогнито.

<details>
<summary><b>Дополнительные возможности</b></summary>

- **Библиотека и заметки:** умные полки (автообновляемые фильтры), отслеживаемые папки, массовое редактирование метаданных, экспорт цитат в картинки, заметки в Markdown для **Obsidian** и импорт/экспорт **Readwise CSV**.
- **Ридер:** сквозная пагинация по всей книге, свои шрифты и пресеты, генератор билингвальных EPUB, опциональный DNS-over-HTTPS.
- **Встроенный редактор:** метаданные EPUB, обложки, структура глав, визуальная и HTML/CSS-правка, поиск и замена по regex; порядок/поворот/обрезка страниц манги, пересжатие и `ComicInfo.xml`.

</details>

## Скачать

Требуется **Android 8.0+**.

- Скачайте `yomu-vX.Y.Z-arm64-v8a.apk` для 64-битного ARM, `armeabi-v7a` для 32-битного Android на ARM или `x86_64` для эмуляторов на странице [последнего релиза](https://github.com/adxptived/yomu/releases/latest) — контрольные суммы в `SHA256SUMS.txt`.
- Обновления работают через [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/adxptived/yomu) или внутри приложения (**Настройки → О приложении → Проверить обновления**).
- Свежие сборки из `main` — в разделе [`nightly`](https://github.com/adxptived/yomu/releases/tag/nightly).

## Руководства и лицензия

[Руководство пользователя](guide/USER_GUIDE.ru.md) · [Расширения](guide/EXTENSIONS.ru.md) · [Трекеры](guide/TRACKING.ru.md) · [Приватность](guide/PRIVACY.ru.md) · [История изменений](CHANGELOG.md) · [Сборка из исходников](README.md#download)

Лицензия [Apache-2.0](LICENSE) · Автор: **Shinoame** ([github.com/adxptived](https://github.com/adxptived)) · Баги и идеи — в [Issues](https://github.com/adxptived/yomu/issues/new/choose).
