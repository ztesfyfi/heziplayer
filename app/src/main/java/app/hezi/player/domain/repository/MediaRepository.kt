package app.hezi.player.domain.repository

import app.hezi.player.domain.model.MediaCategory
import app.hezi.player.domain.model.MediaItem

/** UI depends on this contract, never on TVBox JSON or site-specific fields. */
interface MediaRepository {
    suspend fun getHomeSections(): List<MediaSection>
    suspend fun getCategories(): List<MediaCategory>
    suspend fun search(keyword: String): List<MediaItem>
    suspend fun getDetail(itemId: String): MediaItem?
}

data class MediaSection(
    val id: String,
    val title: String,
    val items: List<MediaItem>
)
