package app.hezi.player.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import app.hezi.player.data.local.entity.ConfigSnapshotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ConfigSnapshotDao {
    @Query("SELECT * FROM config_snapshots WHERE subscriptionId = :subscriptionId ORDER BY createdAtEpochMs DESC")
    fun observeForSubscription(subscriptionId: String): Flow<List<ConfigSnapshotEntity>>

    @Query("SELECT * FROM config_snapshots WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ConfigSnapshotEntity?

    @Query("SELECT * FROM config_snapshots WHERE subscriptionId = :subscriptionId ORDER BY createdAtEpochMs DESC LIMIT 1")
    suspend fun getLatest(subscriptionId: String): ConfigSnapshotEntity?

    @Upsert
    suspend fun upsert(snapshot: ConfigSnapshotEntity)

    @Query("DELETE FROM config_snapshots WHERE subscriptionId = :subscriptionId AND id NOT IN (SELECT id FROM config_snapshots WHERE subscriptionId = :subscriptionId ORDER BY createdAtEpochMs DESC LIMIT :keepCount)")
    suspend fun trimHistory(subscriptionId: String, keepCount: Int)
}
