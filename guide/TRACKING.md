<p align="right">
  <b>English</b> · <a href="TRACKING.ru.md">Русский</a>
</p>

# Progress Tracking: AniList, MyAnimeList, Shikimori, Kitsu & MangaUpdates

Yomu can automatically sync your read chapters, statuses, start/finish dates, and scores with **AniList**, **MyAnimeList**, **Shikimori**, **Kitsu**, and **MangaUpdates** — for both online catalog titles and local books or manga.

---

## How to set up and use

1. **Sign in**: open **Settings → Tracking** and tap a service:
   - **AniList, MyAnimeList, Shikimori**: opens your browser to sign in and returns you to Yomu via `yomu://…-auth`.
   - **Kitsu & MangaUpdates**: sign in directly with your username and password over HTTPS (your password is never saved on the device).
2. **Link a title**:
   - On any **online title page**, tap **Tracking**, search for the title in your chosen service, and pick the matching entry.
   - On any **local book or manga card**, tap **Tracking → Link** to bind it and enter chapters, status, and score manually.
3. **Automatic progress updates**: whenever you finish a chapter of a linked online title, Yomu updates your chapter count across all linked services automatically (**Update progress automatically** in tracking settings). Starting chapter 1 sets status to **Reading** and records the start date; finishing the last chapter sets **Completed** and the finish date.
4. **Offline queue**: if you read offline, updates are queued locally and sent automatically once you're back online (or tap **Send changes** in **Activity → Tracking**).
5. **Manage all tracked titles**: open **Activity → Tracking** to view all linked titles, filter by status, edit scores/chapters, or tap **Refresh from services**.

---

## Importing from Mihon / Tachiyomi & backups

- Importing a **Mihon / Tachiyomi** backup (`.tachibk` / `.proto.gz`) automatically carries over your tracker bindings. Sign in to your accounts in **Settings → Tracking** and tap **Refresh from services**.
- **Security**: sign-in tokens are encrypted locally via Android Keystore and are **never** placed in backups or sync files. Sign in separately on each device; your title-to-service bindings travel with backups and sync.

---

## OAuth App Keys (AniList, MyAnimeList, Shikimori)

OAuth services require a registered client ID (and a client secret for Shikimori). Official GitHub releases include built-in keys when configured; if you build from source or prefer to use your own keys, enter them directly in **Settings → Tracking → App keys**.

Register your own app with the **exact** redirect URI below:

| Service | Where to register | Redirect URI | Required |
|---|---|---|---|
| **AniList** | `anilist.co` → Settings → Developer → Create New Client | `yomu://anilist-auth` | Client ID |
| **MyAnimeList** | `myanimelist.net/apiconfig` → Create ID (type *android* or *other*) | `yomu://myanimelist-auth` | Client ID |
| **Shikimori** | `shikimori.io/oauth/applications` → New application (`user_rates` scope) | `yomu://shikimori-auth` | Client ID + Client Secret |

When building from source, you can also pass them as Gradle properties or environment variables:

```bash
./gradlew assembleRelease \
  -PYOMU_ANILIST_CLIENT_ID=12345 \
  -PYOMU_MAL_CLIENT_ID=… \
  -PYOMU_SHIKIMORI_CLIENT_ID=… \
  -PYOMU_SHIKIMORI_CLIENT_SECRET=…
```

---

## Notes

- For local files, chapters are entered manually (Yomu does not derive chapter numbers from page counts or percentages).
- If both release and debug builds of Yomu are installed on the same device, Android will ask which app should receive the `yomu://` sign-in callback — pick the build you started sign-in from.
- Kitsu and MangaUpdates require no OAuth app keys.
- Komga and other Mihon-only trackers are not supported yet.
