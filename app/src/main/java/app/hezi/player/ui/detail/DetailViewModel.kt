package app.hezi.player.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.error.MediaSourceUnavailableException
import app.hezi.player.domain.local.LocalMediaStore
import app.hezi.player.domain.local.SavedMedia
import app.hezi.player.domain.model.MediaDetail
import app.hezi.player.domain.model.PlaybackUrl
import app.hezi.player.domain.model.MediaId
import app.hezi.player.domain.repository.MediaRepository
import app.hezi.player.ui.state.MediaScreenState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class DetailViewModel(
    private val repository: MediaRepository,
    private val errorReporter: AppErrorReporter,
    private val localStore: LocalMediaStore
) : ViewModel() {
    private val mutableState = MutableStateFlow<MediaScreenState<MediaDetail>>(MediaScreenState.Loading)
    val state: StateFlow<MediaScreenState<MediaDetail>> = mutableState.asStateFlow()

    private val mutableIsFavorite = MutableStateFlow(false)
    val isFavorite: StateFlow<Boolean> = mutableIsFavorite.asStateFlow()
    private var favoriteObservation: Job? = null
    private val mutablePlaybackError = MutableStateFlow<String?>(null)
    val playbackError: StateFlow<String?> = mutablePlaybackError.asStateFlow()

    fun load(itemId: String) {
        favoriteObservation?.cancel()
        favoriteObservation = viewModelScope.launch {
            localStore.observeIsFavorite(itemId).collect { mutableIsFavorite.value = it }
        }
        viewModelScope.launch {
            mutableState.value = MediaScreenState.Loading
            try {
                val detail = repository.getDetail(itemId)
                mutableState.value = if (detail == null) MediaScreenState.Empty else MediaScreenState.Content(detail)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                errorReporter.report(AppErrorCategory.PARSING, "影片详情加载失败：${error.message.orEmpty()}", error)
                mutableState.value = MediaScreenState.Error("影片详情加载失败，请检查数据源。", error)
            }
        }
    }

    fun resolvePlaybackUrl(episodeId: String, onResolved: (PlaybackUrl) -> Unit) {
        viewModelScope.launch {
            mutablePlaybackError.value = null
            try {
                onResolved(repository.resolvePlaybackUrl(episodeId))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                val category = if (error is MediaSourceUnavailableException) {
                    AppErrorCategory.SOURCE_CONFIG
                } else {
                    AppErrorCategory.PLAYBACK
                }
                val message = when (error) {
                    is MediaSourceUnavailableException -> "该播放线路所属数据源已停用或删除，请返回刷新数据源后选择其他线路。"
                    else -> "播放地址解析失败：${error.message.orEmpty()}"
                }
                mutablePlaybackError.value = message
                errorReporter.report(category, message, error)
            }
        }
    }
    fun toggleFavorite() {
        val detail = (mutableState.value as? MediaScreenState.Content)?.value ?: return
        val media = detail.media
        viewModelScope.launch {
            if (mutableIsFavorite.value) {
                localStore.removeFavorite(media.id)
            } else {
                val identity = MediaId.parse(media.id) ?: MediaId("local", media.id)
                localStore.saveFavorite(
                    SavedMedia(
                        stableId = media.id,
                        providerId = identity.providerId,
                        contentId = identity.contentId,
                        title = media.title,
                        posterUrl = media.posterUrl,
                        mediaKind = media.kind.name,
                        savedAtEpochMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }
}
