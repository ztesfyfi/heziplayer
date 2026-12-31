package app.hezi.player.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hezi.player.domain.local.LocalMediaStore
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.local.SavedMedia
import app.hezi.player.domain.local.SavedTvBoxSite
import app.hezi.player.domain.local.WatchProgress
import app.hezi.player.ui.state.MediaScreenState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

enum class FavoriteSourceState {
    AVAILABLE,
    DISABLED,
    REMOVED,
    NOT_APPLICABLE
}

data class LibraryFavorite(
    val media: SavedMedia,
    val sourceState: FavoriteSourceState
)

data class LibraryContent(
    val favorites: List<LibraryFavorite>,
    val continueWatching: List<WatchProgress>
)

internal fun classifyFavoriteSource(
    providerId: String,
    sites: List<SavedTvBoxSite>
): FavoriteSourceState {
    if (providerId == "local") return FavoriteSourceState.NOT_APPLICABLE
    val site = sites.firstOrNull { it.id == providerId }
        ?: return FavoriteSourceState.REMOVED
    return if (site.enabled) FavoriteSourceState.AVAILABLE else FavoriteSourceState.DISABLED
}

class LibraryViewModel(
    private val localStore: LocalMediaStore,
    private val errorReporter: AppErrorReporter
) : ViewModel() {
    private val mutableState = MutableStateFlow<MediaScreenState<LibraryContent>>(MediaScreenState.Loading)
    val state: StateFlow<MediaScreenState<LibraryContent>> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                localStore.observeFavorites(),
                localStore.observeContinueWatching(),
                localStore.observeTvBoxSites()
            ) { favorites, progress, sites ->
                LibraryContent(
                    favorites = favorites.map { favorite ->
                        LibraryFavorite(
                            media = favorite,
                            sourceState = classifyFavoriteSource(favorite.providerId, sites)
                        )
                    },
                    continueWatching = progress
                )
            }
                .catch { cause ->
                    if (cause is CancellationException) throw cause
                    errorReporter.report(AppErrorCategory.STORAGE, "读取本地片库失败", cause)
                    mutableState.value = MediaScreenState.Error("本地片库暂时不可用，请稍后重试。")
                }
                .collect { content ->
                    mutableState.value = if (content.favorites.isEmpty() && content.continueWatching.isEmpty()) {
                        MediaScreenState.Empty
                    } else {
                        MediaScreenState.Content(content)
                    }
                }
        }
    }

    fun removeFavorite(stableId: String) {
        viewModelScope.launch {
            try {
                localStore.removeFavorite(stableId)
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Throwable) {
                errorReporter.report(AppErrorCategory.STORAGE, "移除收藏失败", cause)
            }
        }
    }

    fun removeProgress(stableId: String) {
        viewModelScope.launch {
            try {
                localStore.removeProgress(stableId)
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Throwable) {
                errorReporter.report(AppErrorCategory.STORAGE, "删除观看记录失败", cause)
            }
        }
    }
}
