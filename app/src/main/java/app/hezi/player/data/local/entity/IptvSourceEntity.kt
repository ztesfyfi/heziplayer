package app.hezi.player.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "iptv_sources", indices = [Index(value = ["sortOrder"])])
data class IptvSourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val format: String,
    val content: String,
    val enabled: Boolean = true,
    val sortOrder: Int = 0,
    val updatedAtEpochMs: Long,
    val epgContent: String? = null,
    val epgUpdatedAtEpochMs: Long? = null,
    @ColumnInfo(defaultValue = "0") val contentEncrypted: Boolean = false
)
