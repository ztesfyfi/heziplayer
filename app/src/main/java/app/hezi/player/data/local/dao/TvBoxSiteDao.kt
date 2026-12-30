package app.hezi.player.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import app.hezi.player.data.local.entity.TvBoxSiteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TvBoxSiteDao {
    @Query("SELECT * FROM tvbox_sites ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<TvBoxSiteEntity>>

    @Query("SELECT * FROM tvbox_sites WHERE enabled = 1 ORDER BY sortOrder ASC")
    suspend fun getEnabled(): List<TvBoxSiteEntity>

    @Upsert
    suspend fun upsert(site: TvBoxSiteEntity)

    @Upsert
    suspend fun upsertAll(sites: List<TvBoxSiteEntity>)

    @Query("UPDATE tvbox_sites SET enabled = :enabled, updatedAtEpochMs = :updatedAt WHERE id = :siteId")
    suspend fun setEnabled(siteId: String, enabled: Boolean, updatedAt: Long)

    @Query("DELETE FROM tvbox_sites WHERE id = :siteId")
    suspend fun remove(siteId: String)

    @Query("DELETE FROM tvbox_sites WHERE subscriptionId = :subscriptionId")
    suspend fun removeForSubscription(subscriptionId: String)

    @Query("SELECT * FROM tvbox_sites WHERE subscriptionId = :subscriptionId ORDER BY sortOrder ASC")
    suspend fun getForSubscription(subscriptionId: String): List<TvBoxSiteEntity>
}
