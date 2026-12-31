package app.hezi.player.domain.local

import kotlinx.coroutines.flow.Flow

enum class FavoriteSourceState { AVAILABLE, DISABLED, REMOVED, UNSUPPORTED }

data class SavedMedia(
    val stableId: String,
    val providerId: String,
    val contentId: String,
    val title: String,
    val posterUrl: String? = null,
    val mediaKind: String = "MOVIE",
    val savedAtEpochMs: Long,
    val sourceState: FavoriteSourceState = FavoriteSourceState.AVAILABLE
)

data class WatchProgress(
    val stableId: String,
    val providerId: String,
    val contentId: String,
    val title: String,
    val posterUrl: String? = null,
    val episodeId: String? = null,
    val episodeTitle: String? = null,
    val positionMs: Long,
    val durationMs: Long,
    val completed: Boolean = false,
    val updatedAtEpochMs: Long
)

data class SavedTvBoxSite(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiType: String,
    val enabled: Boolean = true,
    val sortOrder: Int = 0,
    val optionsJson: String = "{}",
    val updatedAtEpochMs: Long,
    val subscriptionId: String? = null
)

interface LocalMediaStore {
    fun observeFavorites(): Flow<List<SavedMedia>>
    fun observeIsFavorite(stableId: String): Flow<Boolean>
    suspend fun saveFavorite(media: SavedMedia)
    suspend fun removeFavorite(stableId: String)

    fun observeContinueWatching(): Flow<List<WatchProgress>>
    fun observeHistory(): Flow<List<WatchProgress>>
    suspend fun getProgress(stableId: String): WatchProgress?
    suspend fun saveProgress(progress: WatchProgress)
    suspend fun removeProgress(stableId: String)

    fun observeTvBoxSites(): Flow<List<SavedTvBoxSite>>
    suspend fun getEnabledTvBoxSites(): List<SavedTvBoxSite>
    suspend fun saveTvBoxSite(site: SavedTvBoxSite)
    suspend fun saveTvBoxSites(sites: List<SavedTvBoxSite>)
    suspend fun setTvBoxSiteEnabled(siteId: String, enabled: Boolean)
    suspend fun removeTvBoxSite(siteId: String)
}
