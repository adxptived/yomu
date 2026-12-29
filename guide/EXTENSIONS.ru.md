<p align="right">
  <a href="EXTENSIONS.md">English</a> · <b>Русский</b>
</p>

# Источники, расширения и плагины

Yomu поддерживает несколько способов добавлять онлайн-мангу, комиксы, ранобэ, книги и аудиокниги:

1. **Репозитории расширений Mihon / Tachiyomi** — готовые расширения для манги и комиксов (lib 1.4 и 1.6).
2. **Репозитории JS-плагинов LNReader и Yomu** — лёгкие `.js`-плагины для ранобэ, книг и аудио в изолированной песочнице QuickJS.
3. **OPDS-каталоги и JSON Catalog Packs** — личные серверы **Calibre, Kavita, Komga**, открытые библиотеки и готовые подборки каталогов и RSS-подкастов.
4. **Свои APK-расширения на Yomu API (`source-api`)** — для разработчиков, желающих написать собственный источник на Kotlin.

---

## Встроенные источники

Сразу после установки доступны открытые каталоги и 5 встроенных расширений для манги и комиксов (сборки Apache-2.0 из [Keiyoushi](https://github.com/keiyoushi/extensions)):

| Тип | Встроенные источники |
|---|---|
| **Манга и комиксы** | MangaDex, MANGA Plus by SHUEISHA, Webtoons.com, GlobalComix, AComics |
| **Ранобэ** | RanobeLib (RU), NovelBin (EN) |
| **Книги** | Project Gutenberg, Standard Ebooks, Feedbooks, ManyBooks, Google Books, Open Library / Internet Archive |
| **Аудиокниги** | LibriVox, YouTube, Audiobookshelf (ваш сервер), RSS-подкасты |

Любой встроенный источник, которым вы не пользуетесь, можно скрыть или удалить — при следующих запусках он не вернётся.

---

## Подключение репозиториев Mihon / Tachiyomi

Откройте **Каталог → ⋮ → Расширения → Репозитории → Добавить репозиторий**. Поддерживается любой способ:

- Вставьте ссылку на `index.min.json`, `repo.json` или страницу репозитория на GitHub (`https://github.com/owner/repo/tree/branch`) — Yomu сам найдёт индекс.
- Нажмите кнопку **«Добавить в Mihon»** / **«Добавить в Tachiyomi»** на сайте репозитория (`mihon://extension-store?url=…` или `tachiyomi://add-repo?url=…`) — Yomu откроется сам с окном подтверждения.

Поддерживаются форматы `index.min.json` + `repo.json` и index v2 (protobuf и JSON, включая gzip). Как и Mihon, Yomu не содержит встроенного списка сторонних репозиториев — добавляйте только те, которым доверяете.

- **Доступные**: поиск расширений, фильтр по языку (по умолчанию язык устройства и английский), метки 18+ и кнопка **Установить**.
- **Установленные**: обновления по одному или **Обновить все**, настройки источника, удаление и **Установить из файла**.

### Доверие, подписи и 18+

- При добавлении репозитория Yomu запоминает отпечаток его ключа подписи и автоматически доверяет расширениям с этим ключом. Если ключ репозитория внезапно сменился, обновления блокируются до повторного добавления.
- Расширения, установленные из файла APK или стороннего пакета, не запускаются, пока вы явно не нажмёте **Доверять** (запоминается связка `package:SHA-256`).
- **Расширения 18+** скрыты, пока вы не включите **Показывать расширения 18+** в настройках.

### Совместимость

Yomu реализует публичное API расширений Mihon/Tachiyomi (**lib 1.4 и 1.6**), включая `HttpSource`, `ParsedHttpSource`, `ConfigurableSource`, `SourceFactory`, фильтры, общий OkHttp и cookies, обход Cloudflare через встроенный WebView, QuickJS и индивидуальные настройки источников. Расширения, использующие закрытые внутренние классы Mihon, безопасно помечаются как несовместимые и не мешают работе остальных.

---

## Репозитории JS-плагинов LNReader и Yomu (`plugins.min.json`)

Добавьте репозиторий JS-плагинов в **Каталог → ⋮ → Расширения → Репозитории**. Однофайловые `.js`-плагины выполняются в изолированной среде QuickJS с проверкой SHA-256 и подтверждением пользователя.

Для книжных и аудио-плагинов Yomu JS укажите `"content": "BOOK"` или `"content": "AUDIO"` в манифесте и возвращайте ссылки на скачивание или аудиопоток из `parseNovel(path)`:

```json
{
  "path": "/books/42",
  "name": "Example Book",
  "author": "Author Name",
  "links": [
    { "url": "https://example.org/files/42.epub", "mimeType": "application/epub+zip", "title": "EPUB" }
  ],
  "audioFeed": "https://example.org/audiobooks/42/feed.xml",
  "audioStream": "https://example.org/audiobooks/42/stream.mp3"
}
```

---

## OPDS-каталоги и JSON Catalog Packs

- **OPDS**: откройте **Каталог → ⋮ → Добавить источник** и вставьте адрес OPDS-каталога (Calibre, Kavita, Komga или публичный каталог). Поддерживаются каталоги с авторизацией — пароли шифруются через Android Keystore.
- **JSON Catalog Pack (`catalog-pack.json`)**: лёгкий HTTPS JSON-файл (до 256 КБ) с подборкой OPDS-каталогов и RSS-подкастов, которые устанавливаются в один тап:

```json
{
  "schema": "yomu-catalog-pack-v1",
  "name": "Open Legal Catalogs",
  "website": "https://example.org",
  "entries": [
    {
      "id": "gutenberg",
      "name": "Project Gutenberg",
      "lang": "all",
      "content": "BOOK",
      "protocol": "OPDS",
      "url": "https://www.gutenberg.org/ebooks/search.opds/",
      "description": "Free public-domain ebooks"
    }
  ]
}
```

---

## Создание своих расширений на Yomu API (`source-api`)

Разработчики могут написать собственный источник на Kotlin для книг, ранобэ, аудио или манги, реализовав `app.yomu.source.CatalogSource` или унаследовавшись от `HttpSource` (`EXTENSION_API_VERSION = 1`).

1. Подключите `source-api` (`./gradlew :source-api:jar`), Kotlin stdlib, coroutines, OkHttp, Okio и Jsoup как **`compileOnly`** (классы предоставляются самим Yomu во время работы).
2. Укажите класс источника в `AndroidManifest.xml`:

```xml
<application android:label="Yomu: Example" android:icon="@mipmap/ic_launcher" android:hasCode="true">
    <meta-data android:name="yomu.extension.class" android:value=".ExampleSource" />
    <meta-data android:name="yomu.extension.api" android:value="1" />
    <meta-data android:name="yomu.extension.nsfw" android:value="0" />
</application>
```

3. Класс должен иметь публичный конструктор без аргументов и не должен обфусцироваться R8.
4. Для APK-репозитория (`index.min.json`) положите APK рядом в папку `apk/` и при желании укажите `"content": "BOOK" | "AUDIO" | "NOVEL" | "MANGA"`. Полный пример кода на Kotlin приведён в [EXTENSIONS.md](EXTENSIONS.md), а рабочие реализации — в `modules/sources/opds/OpdsSource.kt` и `modules/sources/mangadex/MangaDexSource.kt`.
