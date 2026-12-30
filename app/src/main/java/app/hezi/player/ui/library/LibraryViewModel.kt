package app.hezi.player.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hezi.player.domain.local.LocalMediaStore
import app.hezi.player.domain.local.SavedMedia
import app.hezi.player.domain.local.WatchProgress
import app.hezi.player.ui.state.MediaScreenState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class LibraryContent(
    val favorites: List<SavedMedia>,
    val continueWatching: List<WatchProgress>
)

class LibraryViewModel(
    private val localStore: LocalMediaStore
) : ViewModel() {
    private val mutableState = MutableStateFlow<MediaScreenState<LibraryContent>>(MediaScreenState.Loading)
    val state: StateFlow<MediaScreenState<LibraryContent>> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                localStore.observeFavorites(),
                localStore.observeContinueWatching()
            ) { favorites, progress -> LibraryContent(favorites, progress) }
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
        viewModelScope.launch { localStore.removeFavorite(stableId) }
    }

    fun removeProgress(stableId: String) {
        viewModelScope.launch { localStore.removeProgress(stableId) }
    }
}
