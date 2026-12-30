package app.hezi.player.domain.repository

import app.hezi.player.domain.model.MediaCategory
import app.hezi.player.domain.model.MediaDetail
import app.hezi.player.domain.model.MediaItem
import app.hezi.player.domain.model.PlaybackUrl

/**
 * Presentation and use cases depend only on normalized domain data.
 * Provider-specific payloads and parsing never cross this boundary.
 */
interface MediaRepository {
    suspend fun getHomeSections(): List<MediaSection>
    suspend fun getCategories(): List<MediaCategory>
    suspend fun getCategoryItems(categoryId: String, page: Int = 1): List<MediaItem>
    suspend fun search(keyword: String): List<MediaItem>
    suspend fun getDetail(itemId: String): MediaDetail?
    suspend fun resolvePlaybackUrl(episodeId: String): PlaybackUrl
}

data class MediaSection(
    val id: String,
    val title: String,
    val items: List<MediaItem>
)
