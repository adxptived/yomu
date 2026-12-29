package app.yomu.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookEntity::class, BookFts::class, AuthorEntity::class, BookAuthorCrossRef::class, SeriesEntity::class,
        CollectionEntity::class, BookCollectionCrossRef::class, CatalogCollectionCrossRef::class, TagEntity::class, BookTagCrossRef::class,
        ReadingProgressEntity::class, ChapterProgressEntity::class, BookmarkEntity::class, HighlightEntity::class, NoteEntity::class,
        WordEntity::class, DictionaryEntity::class, DictionaryEntryEntity::class, LookupHistoryEntity::class,
        TranslationCacheEntity::class, SourceEntity::class, CatalogItemEntity::class, ChapterEntity::class,
        DownloadTaskEntity::class, ReadingSessionEntity::class, ExtensionRepoEntity::class, OcrCacheEntity::class, TrackEntity::class,
        FolderSyncBaseEntity::class, AudioSubscriptionEntity::class,
        GlossaryEntryEntity::class, IndexedTextEntity::class, IndexedTextFts::class,
        HubFeedCacheEntity::class, RemoteBookBindingEntity::class,
        RatingTierEntity::class, WorkRatingEntity::class,
        CatalogExternalMetadataEntity::class,
        RecProfileStateEntity::class, RecTagPreferenceEntity::class, RecTierWeightEntity::class,
        RecHiddenWorkEntity::class, RecAnchorEntity::class, RecExcludedWorkEntity::class,
        RecSourceSelectionEntity::class, RecManualEditionEntity::class, RecDisabledIntervalEntity::class,
        RecSignalSnapshotEntity::class, RecImpressionEntity::class, RecCandidatePoolEntity::class,
        RecSemanticVectorEntity::class,
    ],
    version = 27,
    exportSchema = true,
)
abstract class YomuDatabase : RoomDatabase() {
    abstract fun books(): BookDao
    abstract fun collections(): CollectionDao
    abstract fun tags(): TagDao
    abstract fun authors(): AuthorDao
    abstract fun progress(): ProgressDao
    abstract fun chapterProgress(): ChapterProgressDao
    abstract fun annotations(): AnnotationDao
    abstract fun words(): WordDao
    abstract fun dictionaries(): DictionaryDao
    abstract fun translationCache(): TranslationCacheDao
    abstract fun sources(): SourceDao
    abstract fun catalog(): CatalogDao
    abstract fun downloads(): DownloadDao
    abstract fun sessions(): SessionDao
    abstract fun ocrCache(): OcrCacheDao
    abstract fun tracks(): TrackDao
    abstract fun folderSyncBases(): FolderSyncBaseDao
    abstract fun audioSubscriptions(): AudioSubscriptionDao
    abstract fun glossary(): GlossaryDao
    abstract fun indexedText(): IndexedTextDao
    abstract fun hubFeedCache(): HubFeedCacheDao
    abstract fun remoteBookBindings(): RemoteBookBindingDao
    abstract fun ratings(): RatingDao
    abstract fun catalogExternalMetadata(): CatalogExternalMetadataDao
    abstract fun recommendations(): RecommendationsDao

    companion object {
        const val NAME = "yomu.db"
        const val CURRENT_VERSION = 27
        private const val MAX_MIGRATION_BACKUPS = 3

        @Suppress("SpreadOperator") // addMigrations takes a vararg; the array is the single source of the list.
        fun build(context: Context, inMemory: Boolean = false): YomuDatabase {
            if (!inMemory) {
                backupBeforeMigration(context)
            }
            val builder = if (inMemory) {
                Room.inMemoryDatabaseBuilder(context, YomuDatabase::class.java)
            } else {
                Room.databaseBuilder(context, YomuDatabase::class.java, NAME)
            }
            // Schema changes ship explicit Migration objects (never destructive); see docs/DECISIONS.md.
            return builder.addMigrations(*MIGRATIONS).build()
        }

        /**
         * Copies the existing SQLite database into `filesDir/db_migration_backups/` whenever an older schema
         * version is about to be upgraded, keeping the latest 3 snapshots as a safety net against migration issues.
         */
        internal fun backupBeforeMigration(context: Context, targetVersion: Int = CURRENT_VERSION): java.io.File? = runCatching {
            val dbFile = context.getDatabasePath(NAME)
            if (!dbFile.isFile || dbFile.length() < 64L) return null
            // Read SQLite user_version (big-endian int32 at header offset 60) directly without opening SQLite twice.
            val existingVersion = java.io.RandomAccessFile(dbFile, "r").use { raf ->
                raf.seek(60L)
                raf.readInt()
            }
            if (existingVersion <= 0 || existingVersion >= targetVersion) return null
            val dir = java.io.File(context.filesDir, "db_migration_backups").apply { mkdirs() }
            val stamp = System.currentTimeMillis()
            val backup = java.io.File(dir, "yomu_v${existingVersion}_$stamp.db")
            dbFile.copyTo(backup, overwrite = true)
            for (suffix in listOf("-wal", "-shm")) {
                val sidecar = java.io.File(dbFile.path + suffix)
                if (sidecar.isFile) sidecar.copyTo(java.io.File(backup.path + suffix), overwrite = true)
            }
            // Keep only the newest migration backups so storage never grows unbounded.
            dir.listFiles { f -> f.isFile && f.name.endsWith(".db") }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(MAX_MIGRATION_BACKUPS)
                ?.forEach { old ->
                    old.delete()
                    java.io.File(old.path + "-wal").delete()
                    java.io.File(old.path + "-shm").delete()
                }
            backup
        }.getOrNull()

        /** 1 → 2: extension data (memo), online reading sessions and pinned store signing keys. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE catalog_items ADD COLUMN memo TEXT")
                db.execSQL("ALTER TABLE chapters ADD COLUMN memo TEXT")
                db.execSQL("ALTER TABLE reading_sessions ADD COLUMN catalogItemId INTEGER")
                db.execSQL("ALTER TABLE reading_sessions ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE extension_repos ADD COLUMN signingKey TEXT")
                db.execSQL("ALTER TABLE extension_repos ADD COLUMN website TEXT")
                db.execSQL("ALTER TABLE extension_repos ADD COLUMN badge TEXT")
            }
        }

        /** 2 → 3: per-title chapter sort/filters, automatic download retries and queue priority. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE catalog_items ADD COLUMN chapterFlags TEXT")
                db.execSQL("ALTER TABLE downloads ADD COLUMN attempts INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE downloads ADD COLUMN priority INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * 3 → 4 (1.5.0): online titles can be put in the library tabs. The categories of the online library become tabs
         * (merged into a book tab of the same name), and their titles stay in them.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `catalog_collections` (`itemId` INTEGER NOT NULL, `collectionId` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`itemId`, `collectionId`), " +
                        "FOREIGN KEY(`itemId`) REFERENCES `catalog_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`collectionId`) REFERENCES `collections`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalog_collections_collectionId` ON `catalog_collections` (`collectionId`)")
                categoriesToTabs(db)
            }
        }

        /** Turns online library categories (kind = CATALOG, up to 1.4) into tabs; also run after restoring an older backup. */
        fun categoriesToTabs(db: SupportSQLiteDatabase) {
            db.execSQL(
                "INSERT OR IGNORE INTO catalog_collections (itemId, collectionId) " +
                    "SELECT i.id, COALESCE((SELECT b.id FROM collections b WHERE b.kind = 'BOOK' AND b.name = c.name ORDER BY b.id LIMIT 1), c.id) " +
                    "FROM catalog_items i JOIN collections c ON c.id = i.categoryId WHERE c.kind = 'CATALOG'",
            )
            db.execSQL("DELETE FROM collections WHERE kind = 'CATALOG' AND name IN (SELECT name FROM collections WHERE kind = 'BOOK')")
            db.execSQL("UPDATE collections SET kind = 'BOOK' WHERE kind = 'CATALOG'")
            db.execSQL("UPDATE catalog_items SET categoryId = NULL WHERE categoryId IS NOT NULL")
        }

        /** 4 → 5 (2.0.0): entries on tracking services (MyAnimeList, AniList, Shikimori). */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tracks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `itemId` INTEGER NOT NULL, " +
                        "`service` INTEGER NOT NULL, `remoteId` INTEGER NOT NULL, `libraryId` INTEGER NOT NULL, `title` TEXT NOT NULL, " +
                        "`url` TEXT NOT NULL, `status` INTEGER NOT NULL, `score` REAL NOT NULL, `lastChapterRead` REAL NOT NULL, " +
                        "`totalChapters` INTEGER NOT NULL, `startedAt` INTEGER NOT NULL, `finishedAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`pending` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`itemId`) REFERENCES `catalog_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tracks_itemId_service` ON `tracks` (`itemId`, `service`)")
            }
        }

        /** 5 → 6: tracking can also belong to a local book. Existing online entries retain their ids. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks RENAME TO tracks_old")
                db.execSQL("DROP INDEX IF EXISTS index_tracks_itemId_service")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tracks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `itemId` INTEGER, " +
                        "`service` INTEGER NOT NULL, `remoteId` INTEGER NOT NULL, `libraryId` INTEGER NOT NULL, `title` TEXT NOT NULL, " +
                        "`url` TEXT NOT NULL, `status` INTEGER NOT NULL, `score` REAL NOT NULL, `lastChapterRead` REAL NOT NULL, " +
                        "`totalChapters` INTEGER NOT NULL, `startedAt` INTEGER NOT NULL, `finishedAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`pending` INTEGER NOT NULL, `bookId` INTEGER, " +
                        "FOREIGN KEY(`itemId`) REFERENCES `catalog_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL("INSERT INTO tracks (id,itemId,service,remoteId,libraryId,title,url,status,score,lastChapterRead,totalChapters,startedAt,finishedAt,updatedAt,pending) SELECT id,itemId,service,remoteId,libraryId,title,url,status,score,lastChapterRead,totalChapters,startedAt,finishedAt,updatedAt,pending FROM tracks_old")
                db.execSQL("DROP TABLE tracks_old")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tracks_itemId_service` ON `tracks` (`itemId`, `service`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tracks_bookId_service` ON `tracks` (`bookId`, `service`)")
            }
        }

        /** 6 → 7: folder revision bases must commit with page-position updates. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `folder_sync_bases` (`targetId` TEXT NOT NULL, `folderId` TEXT NOT NULL, `revisionJson` TEXT NOT NULL, PRIMARY KEY(`targetId`, `folderId`))")
            }
        }

        /** 7 → 8: indexes for queries that scan the whole table (scan folders, downloaded chapters, queued downloads). */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_books_scanFolder` ON `books` (`scanFolder`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chapters_downloaded` ON `chapters` (`downloaded`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_url` ON `downloads` (`url`)")
            }
        }

        /** 8 → 9: local books can be starred, independently of the reading status. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_books_favorite` ON `books` (`favorite`)")
            }
        }

        /** 9 → 10: a reading position for every chapter of a text book, so returning to a chapter restores it. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chapter_progress` (`bookId` INTEGER NOT NULL, `chapter` INTEGER NOT NULL, " +
                        "`locatorJson` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`bookId`, `chapter`), " +
                        "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chapter_progress_bookId` ON `chapter_progress` (`bookId`)")
            }
        }

        /** 10 → 11: the reader's own score of a book, 0 (not rated) to 5. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN rating INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * 11 → 12: the indices the library's own order needs (see the `books` entity).
         *
         * The title and author orders use `COLLATE NOCASE`; SQLite can only serve those from an index whose column
         * was declared with that collation, and changing a column's collation means rebuilding `books` and all of its
         * foreign keys. That rebuild is deliberately not part of a package that only adds indices: those two orders
         * keep sorting the matched rows until a migration can carry the whole table safely.
         */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_books_lastReadAt_addedAt` ON `books` (`lastReadAt`, `addedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_books_progress` ON `books` (`progress`)")
            }
        }

        /** 12 → 13: a feed the user subscribed to, with what makes it updatable after a restart (S03). */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `audio_subscriptions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`feedUrl` TEXT NOT NULL, `title` TEXT NOT NULL, `bookId` INTEGER NOT NULL, `etag` TEXT, " +
                        "`lastModified` TEXT, `lastCheckedAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`enabled` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_audio_subscriptions_feedUrl` ON `audio_subscriptions` (`feedUrl`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_subscriptions_bookId` ON `audio_subscriptions` (`bookId`)")
            }
        }

        /**
         * 13 → 14: when each title was last asked for new chapters (U01). The attempt is recorded separately from a
         * successful answer: a failed check does not look like a successful one, and both are kept for the decision.
         */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE catalog_items ADD COLUMN lastCheckAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE catalog_items ADD COLUMN lastCheckSuccessAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * 14 → 15: a title's own update schedule (U01). Null keeps the app-wide interval for every existing row;
         * the exclusion defaults to false, so no title stops being checked by upgrading.
         */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE catalog_items ADD COLUMN updateIntervalHours INTEGER")
                db.execSQL("ALTER TABLE catalog_items ADD COLUMN updateExcluded INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * 15 → 16: the earliest retry of a queued download (DL01). A server's Retry-After survives a restart; every
         * existing task is ready immediately.
         */
        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN retryAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * 16 → 17: the upload date carried by ComicInfo (DL03). Existing books have none; the import path fills it when
         * the file says it.
         */
        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN uploadDate INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * 17 → 18: when the per-book settings, rating and favourite changed (B02). Existing books are 0: the first
         * sync treats their values as local until the reader changes them.
         */
        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN metaUpdatedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * 18 → 19 (N04): character/term/place notes and the opt-in full-text index. Both are new tables; no existing
         * row changes. The FTS4 virtual table is an external-content table over `indexed_text`, with the same sync
         * triggers Room creates for the book-title index, so book deletion removes its indexed text as well.
         */
        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `glossary_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`bookId` INTEGER, `locatorJson` TEXT, `term` TEXT NOT NULL, `normalized` TEXT NOT NULL, " +
                        "`aliasesJson` TEXT NOT NULL, `kind` TEXT NOT NULL, `note` TEXT, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_glossary_entries_bookId` ON `glossary_entries` (`bookId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_glossary_entries_normalized` ON `glossary_entries` (`normalized`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_glossary_entries_updatedAt` ON `glossary_entries` (`updatedAt`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `indexed_text` (`key` TEXT NOT NULL, `bookId` INTEGER NOT NULL, " +
                        "`sectionId` TEXT NOT NULL, `text` TEXT NOT NULL, `source` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`key`), " +
                        "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_indexed_text_bookId` ON `indexed_text` (`bookId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_indexed_text_source` ON `indexed_text` (`source`)")
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `indexed_text_fts` USING FTS4(`text` TEXT NOT NULL, " +
                        "tokenize=unicode61, content=`indexed_text`)",
                )
                db.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_indexed_text_fts_BEFORE_UPDATE BEFORE UPDATE ON `indexed_text` BEGIN DELETE FROM `indexed_text_fts` WHERE `docid`=OLD.`rowid`; END")
                db.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_indexed_text_fts_BEFORE_DELETE BEFORE DELETE ON `indexed_text` BEGIN DELETE FROM `indexed_text_fts` WHERE `docid`=OLD.`rowid`; END")
                db.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_indexed_text_fts_AFTER_UPDATE AFTER UPDATE ON `indexed_text` BEGIN INSERT INTO `indexed_text_fts`(`docid`, `text`) VALUES (NEW.`rowid`, NEW.`text`); END")
                db.execSQL("CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_indexed_text_fts_AFTER_INSERT AFTER INSERT ON `indexed_text` BEGIN INSERT INTO `indexed_text_fts`(`docid`, `text`) VALUES (NEW.`rowid`, NEW.`text`); END")
            }
        }

        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN accountId INTEGER")
            }
        }

        /** 20 → 21: translation glossary values, progress-count guard and JS repository kind. */
        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE glossary_entries ADD COLUMN translation TEXT")
                db.execSQL("ALTER TABLE catalog_items ADD COLUMN savedChapterCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE extension_repos ADD COLUMN kind TEXT NOT NULL DEFAULT 'MIHON'")
            }
        }

        /** 21 → 22: persistent stale-while-revalidate cache for Discover hub shelves. */
        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `hub_feed_cache` (" +
                        "`sourceId` INTEGER NOT NULL, " +
                        "`browseTab` TEXT NOT NULL, " +
                        "`configFingerprint` TEXT NOT NULL, " +
                        "`itemsJson` TEXT NOT NULL, " +
                        "`fetchedAtMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`sourceId`, `browseTab`, `configFingerprint`))",
                )
            }
        }

        /** 22 → 23: source origin repo / sort order and remote server book bindings (Audiobookshelf sync). */
        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sources ADD COLUMN originRepoUrl TEXT")
                db.execSQL("ALTER TABLE sources ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `remote_book_bindings` (" +
                        "`bookId` INTEGER NOT NULL, " +
                        "`sourceId` INTEGER NOT NULL, " +
                        "`remoteItemId` TEXT NOT NULL, " +
                        "`lastSyncedPosMs` INTEGER NOT NULL, " +
                        "`lastSyncedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`bookId`), " +
                        "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_remote_book_bindings_sourceId_remoteItemId` " +
                        "ON `remote_book_bindings` (`sourceId`, `remoteItemId`)",
                )
            }
        }

        /** 23 → 24: customizable rating tiers and normalized 0..100 work ratings. */
        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rating_tiers` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`colorArgb` INTEGER NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_rating_tiers_position` ON `rating_tiers` (`position`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `work_ratings` (" +
                        "`workKey` TEXT NOT NULL, " +
                        "`bookId` INTEGER, " +
                        "`catalogItemId` INTEGER, " +
                        "`score100` INTEGER NOT NULL, " +
                        "`tierId` INTEGER, " +
                        "`tierPosition` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`workKey`), " +
                        "FOREIGN KEY(`tierId`) REFERENCES `rating_tiers`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_work_ratings_bookId` ON `work_ratings` (`bookId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_work_ratings_catalogItemId` ON `work_ratings` (`catalogItemId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_work_ratings_tierId` ON `work_ratings` (`tierId`)")
                val now = System.currentTimeMillis()
                db.execSQL("INSERT INTO `rating_tiers` (`name`, `colorArgb`, `position`, `createdAt`) VALUES ('S', ${0xFFFF6B6B.toInt()}, 0, $now)")
                db.execSQL("INSERT INTO `rating_tiers` (`name`, `colorArgb`, `position`, `createdAt`) VALUES ('A', ${0xFFFF9F43.toInt()}, 1, $now)")
                db.execSQL("INSERT INTO `rating_tiers` (`name`, `colorArgb`, `position`, `createdAt`) VALUES ('B', ${0xFFFECA57.toInt()}, 2, $now)")
                db.execSQL("INSERT INTO `rating_tiers` (`name`, `colorArgb`, `position`, `createdAt`) VALUES ('C', ${0xFF54A0FF.toInt()}, 3, $now)")
                db.execSQL("INSERT INTO `rating_tiers` (`name`, `colorArgb`, `position`, `createdAt`) VALUES ('D', ${0xFFA29BFE.toInt()}, 4, $now)")
                // Backfill existing 1..5 star ratings from books into normalized 0..100 work_ratings.
                db.execSQL(
                    "INSERT OR IGNORE INTO `work_ratings` (`workKey`, `bookId`, `catalogItemId`, `score100`, `tierId`, `tierPosition`, `updatedAt`) " +
                        "SELECT 'book:' || id, id, NULL, MIN(100, MAX(0, rating * 20)), NULL, 0, CASE WHEN metaUpdatedAt > 0 THEN metaUpdatedAt ELSE $now END " +
                        "FROM books WHERE rating > 0",
                )
            }
        }

        /** 24 → 25: composite chapters index for favorites query + external metadata table out of DataStore. */
        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_chapters_itemId_read_downloaded_lastReadAt` " +
                        "ON `chapters` (`itemId`, `read`, `downloaded`, `lastReadAt`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `catalog_external_metadata` (" +
                        "`entryId` INTEGER NOT NULL, " +
                        "`payloadJson` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`entryId`), " +
                        "FOREIGN KEY(`entryId`) REFERENCES `catalog_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
            }
        }

        /** 25 → 26: local recommendations tables + reading_sessions indices for hidden=0 aggregation. */
        val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reading_sessions_catalogItemId` ON `reading_sessions` (`catalogItemId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reading_sessions_hidden_startedAt` ON `reading_sessions` (`hidden`, `startedAt`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_profile_state` (" +
                        "`id` INTEGER NOT NULL, " +
                        "`generation` INTEGER NOT NULL DEFAULT 0, " +
                        "`onboardingCompleted` INTEGER NOT NULL DEFAULT 0, " +
                        "`bannerDismissed` INTEGER NOT NULL DEFAULT 0, " +
                        "`resetBoundaryMs` INTEGER NOT NULL DEFAULT 0, " +
                        "`manualSourceSelection` INTEGER NOT NULL DEFAULT 0, " +
                        "`includeLocalLibrary` INTEGER NOT NULL DEFAULT 1, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_tag_preferences` (" +
                        "`tagKey` TEXT NOT NULL, " +
                        "`state` TEXT NOT NULL, " +
                        "`isCanonicalGenre` INTEGER NOT NULL DEFAULT 1, " +
                        "`sourceScopeId` INTEGER, " +
                        "`updatedAt` INTEGER NOT NULL DEFAULT 0, " +
                        "PRIMARY KEY(`tagKey`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_tier_weights` (" +
                        "`tierId` INTEGER NOT NULL, " +
                        "`influence` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL DEFAULT 0, " +
                        "PRIMARY KEY(`tierId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_hidden_works` (" +
                        "`workIdentity` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`sourceName` TEXT, " +
                        "`hiddenAtMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`workIdentity`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_anchors` (" +
                        "`workIdentity` TEXT NOT NULL, " +
                        "`createdAtMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`workIdentity`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_excluded_works` (" +
                        "`workIdentity` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`excludedAtMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`workIdentity`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_source_selection` (" +
                        "`sourceId` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`sourceId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_manual_editions` (" +
                        "`workIdentity` TEXT NOT NULL, " +
                        "`variantKey` TEXT NOT NULL, " +
                        "`updatedAtMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`workIdentity`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_disabled_intervals` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`startMs` INTEGER NOT NULL, " +
                        "`endMs` INTEGER)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_rec_disabled_intervals_kind` ON `rec_disabled_intervals` (`kind`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_signal_snapshots` (" +
                        "`workIdentity` TEXT NOT NULL, " +
                        "`score100` INTEGER NOT NULL, " +
                        "`tierId` INTEGER, " +
                        "`isLocalFavorite` INTEGER NOT NULL, " +
                        "`capturedAtMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`workIdentity`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_impressions` (" +
                        "`workIdentity` TEXT NOT NULL, " +
                        "`lastShownAtMs` INTEGER NOT NULL, " +
                        "`showCount` INTEGER NOT NULL DEFAULT 1, " +
                        "PRIMARY KEY(`workIdentity`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_rec_impressions_lastShownAtMs` ON `rec_impressions` (`lastShownAtMs`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_candidate_pool` (" +
                        "`variantKey` TEXT NOT NULL, " +
                        "`workIdentity` TEXT NOT NULL, " +
                        "`sourceId` INTEGER NOT NULL, " +
                        "`sourceName` TEXT NOT NULL, " +
                        "`url` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`author` TEXT, " +
                        "`language` TEXT, " +
                        "`content` TEXT NOT NULL, " +
                        "`coverUrl` TEXT, " +
                        "`description` TEXT, " +
                        "`genresJson` TEXT NOT NULL, " +
                        "`isNsfw` INTEGER NOT NULL DEFAULT 0, " +
                        "`availability` TEXT NOT NULL DEFAULT 'NEEDS_CHECK', " +
                        "`fetchedAtMs` INTEGER NOT NULL, " +
                        "`contextId` TEXT NOT NULL DEFAULT '', " +
                        "`origin` TEXT NOT NULL DEFAULT 'HUB', " +
                        "`fromSearchFilterTag` TEXT, " +
                        "`seriesKey` TEXT, " +
                        "`volumeNumber` REAL, " +
                        "`externalIdsJson` TEXT NOT NULL DEFAULT '[]', " +
                        "PRIMARY KEY(`variantKey`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_rec_candidate_pool_sourceId` ON `rec_candidate_pool` (`sourceId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_rec_candidate_pool_fetchedAtMs` ON `rec_candidate_pool` (`fetchedAtMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_rec_candidate_pool_origin` ON `rec_candidate_pool` (`origin`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_rec_candidate_pool_workIdentity` ON `rec_candidate_pool` (`workIdentity`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rec_semantic_vectors` (" +
                        "`textHash` TEXT NOT NULL, " +
                        "`modelVersion` TEXT NOT NULL, " +
                        "`language` TEXT NOT NULL, " +
                        "`vectorBytes` BLOB NOT NULL, " +
                        "`lastUsedAtMs` INTEGER NOT NULL, " +
                        "`byteSize` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`textHash`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_rec_semantic_vectors_modelVersion` ON `rec_semantic_vectors` (`modelVersion`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_rec_semantic_vectors_lastUsedAtMs` ON `rec_semantic_vectors` (`lastUsedAtMs`)")
            }
        }

        /** 26 → 27: optional image attachment path on saved words (Anki-style cards). */
        val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `words` ADD COLUMN `imagePath` TEXT DEFAULT NULL")
            }
        }

        val MIGRATIONS: Array<Migration> =
            arrayOf(
                MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7,
                MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13,
                MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19,
                MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25,
                MIGRATION_25_26,
                MIGRATION_26_27,
            )
    }
}
