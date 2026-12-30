package app.hezi.player.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "config_subscriptions",
    indices = [Index(value = ["enabled"]), Index(value = ["url"], unique = true)]
)
data class ConfigSubscriptionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val enabled: Boolean = true,
    val etag: String? = null,
    val lastModified: String? = null,
    val lastSuccessSnapshotId: String? = null,
    val lastSuccessAtEpochMs: Long? = null,
    val lastError: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)
