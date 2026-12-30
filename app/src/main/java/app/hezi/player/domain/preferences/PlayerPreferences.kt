package app.hezi.player.domain.preferences

import kotlinx.coroutines.flow.Flow

data class PlayerPreferences(
    val defaultEngine: String = "AUTO",
    val playbackSpeed: Float = 1.0f,
    val preferredQuality: String = "AUTO",
    val subtitlesEnabled: Boolean = true,
    val subtitleScale: Float = 1.0f,
    val rememberPlaybackPosition: Boolean = true,
    val autoPlayNextEpisode: Boolean = true,
    val webPlayerUrlTemplate: String = ""
)

interface PlayerPreferencesRepository {
    val preferences: Flow<PlayerPreferences>
    suspend fun update(transform: (PlayerPreferences) -> PlayerPreferences)
}
