package app.hezi.player.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "config_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = ConfigSubscriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["subscriptionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["subscriptionId"]),
        Index(value = ["subscriptionId", "createdAtEpochMs"])
    ]
)
data class ConfigSnapshotEntity(
    @PrimaryKey val id: String,
    val subscriptionId: String,
    val payloadJson: String,
    val etag: String?,
    val lastModified: String?,
    val sha256: String,
    val sourceCount: Int,
    val createdAtEpochMs: Long
)
