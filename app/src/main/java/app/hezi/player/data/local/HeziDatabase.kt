package app.hezi.player.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.hezi.player.data.local.dao.FavoriteDao
import app.hezi.player.data.local.dao.IptvSourceDao
import app.hezi.player.data.local.dao.TvBoxSiteDao
import app.hezi.player.data.local.dao.WatchProgressDao
import app.hezi.player.data.local.entity.FavoriteEntity
import app.hezi.player.data.local.entity.IptvSourceEntity
import app.hezi.player.data.local.entity.TvBoxSiteEntity
import app.hezi.player.data.local.entity.WatchProgressEntity

@Database(
    entities = [
        FavoriteEntity::class,
        WatchProgressEntity::class,
        TvBoxSiteEntity::class,
        IptvSourceEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class HeziDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun watchProgressDao(): WatchProgressDao
    abstract fun tvBoxSiteDao(): TvBoxSiteDao
    abstract fun iptvSourceDao(): IptvSourceDao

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

    }
}
