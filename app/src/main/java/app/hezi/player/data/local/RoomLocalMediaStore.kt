package app.hezi.player.data.local

import app.hezi.player.data.local.entity.FavoriteEntity
import app.hezi.player.data.local.entity.TvBoxSiteEntity
import app.hezi.player.data.local.entity.WatchProgressEntity
import app.hezi.player.domain.local.LocalMediaStore
import app.hezi.player.domain.local.SavedMedia
import app.hezi.player.domain.local.SavedTvBoxSite
import app.hezi.player.domain.local.WatchProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomLocalMediaStore(
    private val database: HeziDatabase
) : LocalMediaStore {
    private val favorites get() = database.favoriteDao()
    private val progress get() = database.watchProgressDao()
    private val sites get() = database.tvBoxSiteDao()

    override fun observeFavorites(): Flow<List<SavedMedia>> =
        favorites.observeAll().map { rows -> rows.map(FavoriteEntity::toDomain) }

    override fun observeIsFavorite(stableId: String): Flow<Boolean> =
        favorites.observeIsFavorite(stableId)

    override suspend fun saveFavorite(media: SavedMedia) {
        favorites.upsert(media.toEntity())
    }

    override suspend fun removeFavorite(stableId: String) {
        favorites.remove(stableId)
    }

    override fun observeContinueWatching(): Flow<List<WatchProgress>> =
        progress.observeContinueWatching().map { rows -> rows.map(WatchProgressEntity::toDomain) }

    override fun observeHistory(): Flow<List<WatchProgress>> =
        progress.observeHistory().map { rows -> rows.map(WatchProgressEntity::toDomain) }

    override suspend fun getProgress(stableId: String): WatchProgress? =
        progress.get(stableId)?.toDomain()

    override suspend fun saveProgress(progress: WatchProgress) {
        this.progress.upsert(progress.toEntity())
    }

    override suspend fun removeProgress(stableId: String) {
        progress.remove(stableId)
    }

    override fun observeTvBoxSites(): Flow<List<SavedTvBoxSite>> =
        sites.observeAll().map { rows -> rows.map(TvBoxSiteEntity::toDomain) }

    override suspend fun getEnabledTvBoxSites(): List<SavedTvBoxSite> =
        sites.getEnabled().map(TvBoxSiteEntity::toDomain)

    override suspend fun saveTvBoxSite(site: SavedTvBoxSite) {
        sites.upsert(site.toEntity())
    }

    override suspend fun saveTvBoxSites(sites: List<SavedTvBoxSite>) {
        this.sites.upsertAll(sites.map(SavedTvBoxSite::toEntity))
    }

    override suspend fun setTvBoxSiteEnabled(siteId: String, enabled: Boolean) {
        sites.setEnabled(siteId, enabled, System.currentTimeMillis())
    }

    override suspend fun removeTvBoxSite(siteId: String) {
        sites.remove(siteId)
    }
}

private fun FavoriteEntity.toDomain() = SavedMedia(
    stableId, providerId, contentId, title, posterUrl, mediaKind, createdAtEpochMs
)

private fun SavedMedia.toEntity() = FavoriteEntity(
    stableId, providerId, contentId, title, posterUrl, mediaKind, savedAtEpochMs
)

private fun WatchProgressEntity.toDomain() = WatchProgress(
    stableId, providerId, contentId, title, posterUrl, episodeId, episodeTitle,
    positionMs, durationMs, completed, updatedAtEpochMs
)

private fun WatchProgress.toEntity() = WatchProgressEntity(
    stableId, providerId, contentId, title, posterUrl, episodeId, episodeTitle,
    positionMs.coerceAtLeast(0L), durationMs.coerceAtLeast(0L), completed, updatedAtEpochMs
)

private fun TvBoxSiteEntity.toDomain() = SavedTvBoxSite(
    id, name, baseUrl, apiType, enabled, sortOrder, optionsJson, updatedAtEpochMs, subscriptionId
)

private fun SavedTvBoxSite.toEntity() = TvBoxSiteEntity(
    id, name, baseUrl, apiType, enabled, sortOrder, subscriptionId, optionsJson, updatedAtEpochMs
)
