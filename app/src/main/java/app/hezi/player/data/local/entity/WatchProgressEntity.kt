package app.hezi.player.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "watch_progress",
    indices = [Index(value = ["updatedAtEpochMs"])]
)
data class WatchProgressEntity(
    @PrimaryKey val stableId: String,
    val providerId: String,
    val contentId: String,
    val title: String,
    val posterUrl: String?,
    val episodeId: String?,
    val episodeTitle: String?,
    val positionMs: Long,
    val durationMs: Long,
    val completed: Boolean,
    val updatedAtEpochMs: Long
)
