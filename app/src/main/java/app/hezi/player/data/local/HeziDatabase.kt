package app.hezi.player.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import app.hezi.player.data.local.dao.FavoriteDao
import app.hezi.player.data.local.dao.TvBoxSiteDao
import app.hezi.player.data.local.dao.WatchProgressDao
import app.hezi.player.data.local.entity.FavoriteEntity
import app.hezi.player.data.local.entity.TvBoxSiteEntity
import app.hezi.player.data.local.entity.WatchProgressEntity

@Database(
    entities = [
        FavoriteEntity::class,
        WatchProgressEntity::class,
        TvBoxSiteEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class HeziDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun watchProgressDao(): WatchProgressDao
    abstract fun tvBoxSiteDao(): TvBoxSiteDao
}
