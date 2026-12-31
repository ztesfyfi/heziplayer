package app.hezi.player.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import app.hezi.player.data.local.entity.IptvSourceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IptvSourceDao {
    @Query("SELECT * FROM iptv_sources ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<IptvSourceEntity>>
    @Query("SELECT * FROM iptv_sources ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    suspend fun getAll(): List<IptvSourceEntity>
    @Query("SELECT * FROM iptv_sources WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): IptvSourceEntity?
    @Upsert
    suspend fun upsert(source: IptvSourceEntity)
    @Query("UPDATE iptv_sources SET enabled = :enabled, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean, updatedAt: Long)
    @Query("UPDATE iptv_sources SET epgContent = :content, epgUpdatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun updateEpg(id: String, content: String, updatedAt: Long): Int

    @Query("UPDATE iptv_sources SET content = :content, epgContent = :epgContent, contentEncrypted = 1, updatedAtEpochMs = :updatedAt WHERE id = :id AND contentEncrypted = 0")
    suspend fun updateEncryptedContent(id: String, content: String, epgContent: String?, updatedAt: Long): Int

    @Query("DELETE FROM iptv_sources WHERE id = :id")
    suspend fun remove(id: String)
}
