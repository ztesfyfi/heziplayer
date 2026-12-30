package app.hezi.player.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import app.hezi.player.data.local.entity.ConfigSubscriptionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ConfigSubscriptionDao {
    @Query("SELECT * FROM config_subscriptions ORDER BY createdAtEpochMs ASC")
    fun observeAll(): Flow<List<ConfigSubscriptionEntity>>

    @Query("SELECT * FROM config_subscriptions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ConfigSubscriptionEntity?

    @Query("SELECT * FROM config_subscriptions WHERE enabled = 1 ORDER BY createdAtEpochMs ASC")
    suspend fun getEnabled(): List<ConfigSubscriptionEntity>

    @Upsert
    suspend fun upsert(subscription: ConfigSubscriptionEntity)

    @Query("""
        UPDATE config_subscriptions
        SET etag = :etag, lastModified = :lastModified,
            lastSuccessSnapshotId = :snapshotId,
            lastSuccessAtEpochMs = :successAtEpochMs,
            lastError = NULL, updatedAtEpochMs = :updatedAtEpochMs
        WHERE id = :id
    """)
    suspend fun markSuccess(
        id: String,
        etag: String?,
        lastModified: String?,
        snapshotId: String,
        successAtEpochMs: Long,
        updatedAtEpochMs: Long
    ): Int

    @Query("""
        UPDATE config_subscriptions
        SET etag = COALESCE(:etag, etag), lastModified = COALESCE(:lastModified, lastModified),
            lastSuccessAtEpochMs = :successAtEpochMs,
            lastError = NULL, updatedAtEpochMs = :updatedAtEpochMs
        WHERE id = :id
    """)
    suspend fun markNotModified(id: String, etag: String?, lastModified: String?, successAtEpochMs: Long, updatedAtEpochMs: Long): Int

    @Query("UPDATE config_subscriptions SET lastError = :error, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun markError(id: String, error: String, updatedAt: Long): Int

    @Query("UPDATE config_subscriptions SET enabled = :enabled, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean, updatedAt: Long): Int

    @Query("DELETE FROM config_subscriptions WHERE id = :id")
    suspend fun remove(id: String)
}
