package app.hezi.player.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hezi.player.domain.preferences.PlayerPreferences
import app.hezi.player.domain.preferences.PlayerPreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: PlayerPreferencesRepository
) : ViewModel() {
    val preferences: StateFlow<PlayerPreferences> = preferencesRepository.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        PlayerPreferences()
    )

    fun setEngine(value: String) = update { copy(defaultEngine = value) }
    fun setPlaybackSpeed(value: Float) = update { copy(playbackSpeed = value) }
    fun setPreferredQuality(value: String) = update { copy(preferredQuality = value) }
    fun setSubtitlesEnabled(value: Boolean) = update { copy(subtitlesEnabled = value) }
    fun setSubtitleScale(value: Float) = update { copy(subtitleScale = value) }
    fun setRememberPlayback(value: Boolean) = update { copy(rememberPlaybackPosition = value) }
    fun setAutoPlayNext(value: Boolean) = update { copy(autoPlayNextEpisode = value) }

    private fun update(transform: PlayerPreferences.() -> PlayerPreferences) {
        viewModelScope.launch {
            preferencesRepository.update { current -> current.transform() }
        }
    }
}
