package app.hezi.player.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import app.hezi.player.data.local.entity.WatchProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchProgressDao {
    @Query("SELECT * FROM watch_progress WHERE completed = 0 ORDER BY updatedAtEpochMs DESC")
    fun observeContinueWatching(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress ORDER BY updatedAtEpochMs DESC")
    fun observeHistory(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE stableId = :stableId LIMIT 1")
    suspend fun get(stableId: String): WatchProgressEntity?

    @Upsert
    suspend fun upsert(progress: WatchProgressEntity)

    @Query("DELETE FROM watch_progress WHERE stableId = :stableId")
    suspend fun remove(stableId: String)

    @Query("DELETE FROM watch_progress")
    suspend fun clear()
}
