package app.hezi.player.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.hezi.player.data.local.dao.ConfigSnapshotDao
import app.hezi.player.data.local.dao.ConfigSubscriptionDao
import app.hezi.player.data.local.dao.FavoriteDao
import app.hezi.player.data.local.dao.IptvSourceDao
import app.hezi.player.data.local.dao.TvBoxSiteDao
import app.hezi.player.data.local.dao.WatchProgressDao
import app.hezi.player.data.local.entity.ConfigSnapshotEntity
import app.hezi.player.data.local.entity.ConfigSubscriptionEntity
import app.hezi.player.data.local.entity.FavoriteEntity
import app.hezi.player.data.local.entity.IptvSourceEntity
import app.hezi.player.data.local.entity.TvBoxSiteEntity
import app.hezi.player.data.local.entity.WatchProgressEntity

@Database(
    entities = [
        FavoriteEntity::class,
        WatchProgressEntity::class,
        TvBoxSiteEntity::class,
        IptvSourceEntity::class,
        ConfigSubscriptionEntity::class,
        ConfigSnapshotEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class HeziDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun watchProgressDao(): WatchProgressDao
    abstract fun tvBoxSiteDao(): TvBoxSiteDao
    abstract fun iptvSourceDao(): IptvSourceDao
    abstract fun configSubscriptionDao(): ConfigSubscriptionDao
    abstract fun configSnapshotDao(): ConfigSnapshotDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS iptv_sources (" +
                        "id TEXT NOT NULL, name TEXT NOT NULL, format TEXT NOT NULL, " +
                        "content TEXT NOT NULL, enabled INTEGER NOT NULL, sortOrder INTEGER NOT NULL, " +
                        "updatedAtEpochMs INTEGER NOT NULL, PRIMARY KEY(id))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_iptv_sources_sortOrder ON iptv_sources(sortOrder)")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE iptv_sources ADD COLUMN epgContent TEXT")
                db.execSQL("ALTER TABLE iptv_sources ADD COLUMN epgUpdatedAtEpochMs INTEGER")
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Existing v4 rows stay readable as plaintext and are encrypted lazily on first access.
                db.execSQL("ALTER TABLE iptv_sources ADD COLUMN contentEncrypted INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Existing manually imported sites remain standalone (subscriptionId = NULL).
                db.execSQL("ALTER TABLE tvbox_sites ADD COLUMN subscriptionId TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_tvbox_sites_subscriptionId ON tvbox_sites(subscriptionId)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS config_subscriptions (" +
                        "id TEXT NOT NULL, name TEXT NOT NULL, url TEXT NOT NULL, " +
                        "enabled INTEGER NOT NULL, etag TEXT, lastModified TEXT, " +
                        "lastSuccessSnapshotId TEXT, lastSuccessAtEpochMs INTEGER, lastError TEXT, " +
                        "createdAtEpochMs INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL, " +
                        "PRIMARY KEY(id))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_config_subscriptions_enabled ON config_subscriptions(enabled)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_config_subscriptions_url ON config_subscriptions(url)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS config_snapshots (" +
                        "id TEXT NOT NULL, subscriptionId TEXT NOT NULL, payloadJson TEXT NOT NULL, " +
                        "etag TEXT, lastModified TEXT, sha256 TEXT NOT NULL, sourceCount INTEGER NOT NULL, " +
                        "createdAtEpochMs INTEGER NOT NULL, PRIMARY KEY(id), " +
                        "FOREIGN KEY(subscriptionId) REFERENCES config_subscriptions(id) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_config_snapshots_subscriptionId ON config_snapshots(subscriptionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_config_snapshots_subscriptionId_createdAtEpochMs ON config_snapshots(subscriptionId, createdAtEpochMs)")
            }
        }
    }
}
