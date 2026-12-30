package app.hezi.player.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.hezi.player.domain.preferences.PlayerPreferences
import app.hezi.player.domain.preferences.PlayerPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import java.io.IOException

private val Context.playerPreferencesDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "player_preferences")

class DataStorePlayerPreferencesRepository(
    context: Context
) : PlayerPreferencesRepository {
    private val store = context.applicationContext.playerPreferencesDataStore

    override val preferences: Flow<PlayerPreferences> = store.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { values ->
        PlayerPreferences(
            defaultEngine = values[Keys.defaultEngine] ?: "AUTO",
            playbackSpeed = (values[Keys.playbackSpeed] ?: 1.0f).coerceIn(0.25f, 4.0f),
            preferredQuality = values[Keys.preferredQuality] ?: "AUTO",
            subtitlesEnabled = values[Keys.subtitlesEnabled] ?: true,
            subtitleScale = (values[Keys.subtitleScale] ?: 1.0f).coerceIn(0.5f, 2.0f),
            rememberPlaybackPosition = values[Keys.rememberPlaybackPosition] ?: true,
            autoPlayNextEpisode = values[Keys.autoPlayNextEpisode] ?: true,
            webPlayerUrlTemplate = values[Keys.webPlayerUrlTemplate] ?: ""
        )
    }

    override suspend fun update(transform: (PlayerPreferences) -> PlayerPreferences) {
        store.edit { values ->
            val current = PlayerPreferences(
                defaultEngine = values[Keys.defaultEngine] ?: "AUTO",
                playbackSpeed = (values[Keys.playbackSpeed] ?: 1.0f).coerceIn(0.25f, 4.0f),
                preferredQuality = values[Keys.preferredQuality] ?: "AUTO",
                subtitlesEnabled = values[Keys.subtitlesEnabled] ?: true,
                subtitleScale = (values[Keys.subtitleScale] ?: 1.0f).coerceIn(0.5f, 2.0f),
                rememberPlaybackPosition = values[Keys.rememberPlaybackPosition] ?: true,
                autoPlayNextEpisode = values[Keys.autoPlayNextEpisode] ?: true,
                webPlayerUrlTemplate = values[Keys.webPlayerUrlTemplate] ?: ""
            )
            val next = transform(current)
            values[Keys.defaultEngine] = next.defaultEngine
            values[Keys.playbackSpeed] = next.playbackSpeed.coerceIn(0.25f, 4.0f)
            values[Keys.preferredQuality] = next.preferredQuality
            values[Keys.subtitlesEnabled] = next.subtitlesEnabled
            values[Keys.subtitleScale] = next.subtitleScale.coerceIn(0.5f, 2.0f)
            values[Keys.rememberPlaybackPosition] = next.rememberPlaybackPosition
            values[Keys.autoPlayNextEpisode] = next.autoPlayNextEpisode
            values[Keys.webPlayerUrlTemplate] = next.webPlayerUrlTemplate
        }
    }

    private object Keys {
        val defaultEngine = stringPreferencesKey("default_engine")
        val playbackSpeed = floatPreferencesKey("playback_speed")
        val preferredQuality = stringPreferencesKey("preferred_quality")
        val subtitlesEnabled = booleanPreferencesKey("subtitles_enabled")
        val subtitleScale = floatPreferencesKey("subtitle_scale")
        val rememberPlaybackPosition = booleanPreferencesKey("remember_playback_position")
        val autoPlayNextEpisode = booleanPreferencesKey("auto_play_next_episode")
        val webPlayerUrlTemplate = stringPreferencesKey("web_player_url_template")
    }
}
