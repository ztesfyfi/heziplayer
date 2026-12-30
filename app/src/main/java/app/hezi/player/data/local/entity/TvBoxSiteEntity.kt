package app.hezi.player.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tvbox_sites",
    indices = [Index(value = ["sortOrder"]), Index(value = ["subscriptionId"])]
)
data class TvBoxSiteEntity(
    @PrimaryKey val id: String,
    val name: String,
    val baseUrl: String,
    val apiType: String,
    val enabled: Boolean,
    val sortOrder: Int,
    /** Null for legacy/manual standalone sites; otherwise owned by one subscription. */
    val subscriptionId: String? = null,
    /** Sanitized provider options only; never store transient auth tokens here. */
    val optionsJson: String = "{}",
    val updatedAtEpochMs: Long
)
