package app.hezi.player.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.preferences.PlayerPreferences
import app.hezi.player.domain.preferences.PlayerPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: PlayerPreferencesRepository,
    private val errorReporter: AppErrorReporter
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
    fun setWebPlayerUrlTemplate(value: String) = update { copy(webPlayerUrlTemplate = value) }

    private fun update(transform: PlayerPreferences.() -> PlayerPreferences) {
        viewModelScope.launch {
            try {
                preferencesRepository.update { current -> current.transform() }
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Throwable) {
                errorReporter.report(AppErrorCategory.STORAGE, "保存播放设置失败", cause)
            }
        }
    }
}
