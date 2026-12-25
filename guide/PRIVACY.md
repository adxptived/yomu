<p align="right">
  <b>English</b> · <a href="PRIVACY.ru.md">Русский</a>
</p>

# Yomu Privacy Policy

**Yomu collects nothing and sends nothing anywhere without your action.** The app has no ads, no analytics, no telemetry SDKs, no Yomu accounts, and no servers of its own.

## What is stored on your device

Your library, book files, reading progress, ratings, tier lists, notes, saved words, dictionaries, settings, cover cache, and local error log stay exclusively on your device (in app storage or folders you explicitly choose). Backups and sync files are written only to the folder or cloud service you configure. When enabled, PDF highlights are written directly into the PDF files as standard annotations (**Settings → Manga and PDF**).

## When the app connects to the internet

Only when triggered by your action or a schedule you enabled:

| Action | Destination & data sent |
|---|---|
| Browsing catalogs, searching, downloading books/chapters/audio | The source you chose (OPDS server, Gutenberg, Standard Ebooks, Google Books, Open Library, LibriVox, YouTube, Audiobookshelf, RSS podcasts, or extensions/plugins you installed) |
| Chapter & podcast update checks (if enabled) | Only the sources or feeds of titles in your library |
| Discover spotlight (when opened) | Public catalog previews — never your reading history or tracker account |
| Online translation (if chosen) | Your selected provider (Google Translate, DeepL, LibreTranslate, or OpenAI-compatible LLM) receives only the text to translate and target language; URLs and emails are masked by default |
| Online dictionary (if enabled) | `dictionaryapi.dev` or Wiktionary — only the looked-up word |
| Downloading offline translation / OCR models | Google ML Kit servers (one-time language pack download) |
| Extension & plugin repositories | Only the repository URLs you added |
| Trackers (if signed in to AniList, MyAnimeList, Shikimori, Kitsu, or MangaUpdates) | That service — OAuth or direct sign-in, title search, and progress/status/score updates for titles you linked |
| Cross-device sync (if configured) | Your chosen backend (**WebDAV**, **private GitHub repo**, **Dropbox**, **OneDrive**, or **shared folder**) — sync JSON indexes and, if enabled, book files. Use HTTPS and keep your sync repo/folder private, as Yomu does not apply separate end-to-end encryption to sync blobs |
| App update check (manual or optional daily check; off by default) | `api.github.com` / `github.com` — fetches the public release list only; sends nothing about you or your library |

## Encryption of credentials

API keys (DeepL, LibreTranslate, LLM), OPDS passwords, Audiobookshelf/WebDAV credentials, cloud sync tokens (GitHub, Dropbox, OneDrive), tracker sign-in tokens, and your app PIN hash are stored locally and encrypted with keys backed by the **Android Keystore**. If device encryption is unavailable, Yomu refuses to fall back to plain-text storage. Auth tokens are never included in backups or sync files.

## Permissions

- **Internet & network state** — for the online actions above and **Wi-Fi only** / **Data saver** controls.
- **Notifications, foreground service, run after reboot** — background downloads, scheduled chapter/episode checks, auto-backups, audiobook playback, and review reminders.
- **Biometrics** — optional app lock (biometric data never leaves Android).
- **Installed packages (`QUERY_ALL_PACKAGES`)** — used solely to discover installed Mihon/Tachiyomi/Yomu extension APKs on your device; this list is never transmitted.
- **Install packages (`REQUEST_INSTALL_PACKAGES`)** — opens the system installer for downloaded Yomu updates after verifying the APK against the release `SHA256SUMS.txt`. You always confirm the installation.
- **Files & folders** — accessed strictly via Android's Storage Access Framework (SAF) for files and folders you explicitly pick.

## Error log & Incognito

- Crash reports are saved only locally (last 50 entries) and leave your device only if you manually tap **Share**.
- **Incognito mode** pauses reading history, statistics, search history, and quick-share actions while active.

## Children

Yomu collects no user data of any kind. 18+ content and adult extensions are hidden by default.

## Contact

Privacy questions or reports can be opened in [GitHub Issues](https://github.com/adxptived/yomu/issues/new/choose).
