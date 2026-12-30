package app.hezi.player.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val stableId: String,
    val providerId: String,
    val contentId: String,
    val title: String,
    val posterUrl: String?,
    val mediaKind: String,
    val createdAtEpochMs: Long
)
