package app.hezi.player.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HeziDatabaseMigrationTest {
    @Test
    fun migratesVersion1To5PreservesLegacyDataAndCreatesSubscriptionStorage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "migration-v1-v5.db"
        context.deleteDatabase(databaseName)
        createVersion1Database(context, databaseName)

        val database = Room.databaseBuilder(context, HeziDatabase::class.java, databaseName)
            .addMigrations(HeziDatabase.MIGRATION_1_2, HeziDatabase.MIGRATION_2_3, HeziDatabase.MIGRATION_3_4, HeziDatabase.MIGRATION_4_5)
            .build()

        try {
            val favorite = database.favoriteDao().observeAll()
            val progress = database.watchProgressDao().get("provider:movie")
            val site = database.tvBoxSiteDao().getEnabled().singleOrNull { it.id == "site-1" }

            assertEquals("Saved favorite", favorite.first().single().title)
            assertNotNull(progress)
            assertEquals(45_000L, progress?.positionMs)
            assertEquals("Legacy site", site?.name)
            // Pre-existing manually imported sites remain outside any subscription.
            assertEquals(null, site?.subscriptionId)
            database.openHelper.writableDatabase.query("SELECT name FROM sqlite_master WHERE type='table' AND name='config_subscriptions'").use {
                assertEquals(true, it.moveToFirst())
            }
            database.openHelper.writableDatabase.query("SELECT name FROM sqlite_master WHERE type='table' AND name='config_snapshots'").use {
                assertEquals(true, it.moveToFirst())
            }
            // IPTV sources were introduced in v2, so a v1 database has no playlist rows to preserve.
            // Verify the migrated table accepts data and that the v3 EPG columns are writable.
            database.iptvSourceDao().upsert(
                app.hezi.player.data.local.entity.IptvSourceEntity(
                    id = "iptv-1",
                    name = "Imported playlist",
                    format = "M3U",
                    content = "#EXTM3U",
                    updatedAtEpochMs = 200L
                )
            )
            val iptv = database.iptvSourceDao().getById("iptv-1")
            assertEquals("#EXTM3U", iptv?.content)
            assertEquals(false, iptv?.contentEncrypted)
            assertEquals(null, iptv?.epgContent)

            database.iptvSourceDao().updateEpg("iptv-1", "<tv/>", 300L)
            assertEquals("<tv/>", database.iptvSourceDao().getById("iptv-1")?.epgContent)
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }


    @Test
    fun migration4To5PreservesLegacyPlaintextForLazyEncryption() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "migration-v4-v5.db"
        context.deleteDatabase(databaseName)
        createVersion4Database(context, databaseName)

        val version5 = Room.databaseBuilder(context, HeziDatabase::class.java, databaseName)
            .addMigrations(HeziDatabase.MIGRATION_4_5)
            .build()
        try {
            val migrated = version5.iptvSourceDao().getById("legacy-playlist")
            assertEquals("#EXTM3U\\n#EXTINF:-1,Legacy\\nhttps://example.com/live.m3u8", migrated?.content)
            assertEquals("<tv/>", migrated?.epgContent)
            assertEquals(false, migrated?.contentEncrypted)
        } finally {
            version5.close()
            context.deleteDatabase(databaseName)
        }
    }

    private fun createVersion4Database(context: Context, name: String) {
        val path = context.getDatabasePath(name)
        path.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE favorites (stableId TEXT NOT NULL, providerId TEXT NOT NULL, contentId TEXT NOT NULL, title TEXT NOT NULL, posterUrl TEXT, mediaKind TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL, PRIMARY KEY(stableId))")
            db.execSQL("CREATE TABLE watch_progress (stableId TEXT NOT NULL, providerId TEXT NOT NULL, contentId TEXT NOT NULL, title TEXT NOT NULL, posterUrl TEXT, episodeId TEXT, episodeTitle TEXT, positionMs INTEGER NOT NULL, durationMs INTEGER NOT NULL, completed INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL, PRIMARY KEY(stableId))")
            db.execSQL("CREATE INDEX index_watch_progress_updatedAtEpochMs ON watch_progress(updatedAtEpochMs)")
            db.execSQL("CREATE TABLE tvbox_sites (id TEXT NOT NULL, name TEXT NOT NULL, baseUrl TEXT NOT NULL, apiType TEXT NOT NULL, enabled INTEGER NOT NULL, sortOrder INTEGER NOT NULL, subscriptionId TEXT, optionsJson TEXT NOT NULL, updatedAtEpochMs INTEGER NOT NULL, PRIMARY KEY(id))")
            db.execSQL("CREATE INDEX index_tvbox_sites_sortOrder ON tvbox_sites(sortOrder)")
            db.execSQL("CREATE INDEX index_tvbox_sites_subscriptionId ON tvbox_sites(subscriptionId)")
            db.execSQL("CREATE TABLE iptv_sources (id TEXT NOT NULL, name TEXT NOT NULL, format TEXT NOT NULL, content TEXT NOT NULL, enabled INTEGER NOT NULL, sortOrder INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL, epgContent TEXT, epgUpdatedAtEpochMs INTEGER, PRIMARY KEY(id))")
            db.execSQL("CREATE INDEX index_iptv_sources_sortOrder ON iptv_sources(sortOrder)")
            db.execSQL("CREATE TABLE config_subscriptions (id TEXT NOT NULL, name TEXT NOT NULL, url TEXT NOT NULL, enabled INTEGER NOT NULL, etag TEXT, lastModified TEXT, lastSuccessSnapshotId TEXT, lastSuccessAtEpochMs INTEGER, lastError TEXT, createdAtEpochMs INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL, PRIMARY KEY(id))")
            db.execSQL("CREATE INDEX index_config_subscriptions_enabled ON config_subscriptions(enabled)")
            db.execSQL("CREATE UNIQUE INDEX index_config_subscriptions_url ON config_subscriptions(url)")
            db.execSQL("CREATE TABLE config_snapshots (id TEXT NOT NULL, subscriptionId TEXT NOT NULL, payloadJson TEXT NOT NULL, etag TEXT, lastModified TEXT, sha256 TEXT NOT NULL, sourceCount INTEGER NOT NULL, createdAtEpochMs INTEGER NOT NULL, PRIMARY KEY(id), FOREIGN KEY(subscriptionId) REFERENCES config_subscriptions(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            db.execSQL("CREATE INDEX index_config_snapshots_subscriptionId ON config_snapshots(subscriptionId)")
            db.execSQL("CREATE INDEX index_config_snapshots_subscriptionId_createdAtEpochMs ON config_snapshots(subscriptionId, createdAtEpochMs)")
            db.execSQL("INSERT INTO iptv_sources VALUES ('legacy-playlist', 'Legacy', 'M3U', '#EXTM3U\\n#EXTINF:-1,Legacy\\nhttps://example.com/live.m3u8', 1, 0, 10, '<tv/>', 11)")
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table (id, identity_hash) VALUES (42, 'f08ff9ad1e01c00bbe58f7fe46f31443')")
            db.execSQL("PRAGMA user_version = 4")
        }
    }

    private fun createVersion1Database(context: Context, name: String) {
        val path = context.getDatabasePath(name)
        path.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL(
                "CREATE TABLE favorites (stableId TEXT NOT NULL, providerId TEXT NOT NULL, " +
                    "contentId TEXT NOT NULL, title TEXT NOT NULL, posterUrl TEXT, " +
                    "mediaKind TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL, PRIMARY KEY(stableId))"
            )
            db.execSQL(
                "CREATE TABLE watch_progress (stableId TEXT NOT NULL, providerId TEXT NOT NULL, " +
                    "contentId TEXT NOT NULL, title TEXT NOT NULL, posterUrl TEXT, episodeId TEXT, " +
                    "episodeTitle TEXT, positionMs INTEGER NOT NULL, durationMs INTEGER NOT NULL, " +
                    "completed INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL, PRIMARY KEY(stableId))"
            )
            db.execSQL("CREATE INDEX index_watch_progress_updatedAtEpochMs ON watch_progress(updatedAtEpochMs)")
            db.execSQL(
                "CREATE TABLE tvbox_sites (id TEXT NOT NULL, name TEXT NOT NULL, baseUrl TEXT NOT NULL, " +
                    "apiType TEXT NOT NULL, enabled INTEGER NOT NULL, sortOrder INTEGER NOT NULL, " +
                    "optionsJson TEXT NOT NULL, updatedAtEpochMs INTEGER NOT NULL, PRIMARY KEY(id))"
            )
            db.execSQL("CREATE INDEX index_tvbox_sites_sortOrder ON tvbox_sites(sortOrder)")
            db.execSQL(
                "INSERT INTO favorites VALUES ('provider:movie', 'provider', 'movie', " +
                    "'Saved favorite', NULL, 'MOVIE', 100)"
            )
            db.execSQL(
                "INSERT INTO watch_progress VALUES ('provider:movie', 'provider', 'movie', " +
                    "'Saved movie', NULL, NULL, NULL, 45000, 600000, 0, 200)"
            )
            db.execSQL(
                "INSERT INTO tvbox_sites VALUES ('site-1', 'Legacy site', " +
                    "'https://example.com/api.php', 'MACCMS_JSON', 1, 0, '{}', 100)"
            )
            db.execSQL("PRAGMA user_version = 1")
        }
    }
}
