package app.hezi.player.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.model.MediaItem
import app.hezi.player.domain.repository.MediaRepository
import app.hezi.player.ui.state.MediaScreenState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SearchViewModel(
    private val repository: MediaRepository,
    private val errorReporter: AppErrorReporter
) : ViewModel() {
    private val mutableState =
        MutableStateFlow<MediaScreenState<List<MediaItem>>>(MediaScreenState.Empty)
    val state: StateFlow<MediaScreenState<List<MediaItem>>> = mutableState.asStateFlow()
    private var searchJob: Job? = null

    fun search(keyword: String) {
        searchJob?.cancel()
        if (keyword.isBlank()) {
            mutableState.value = MediaScreenState.Empty
            return
        }
        searchJob = viewModelScope.launch {
            mutableState.value = MediaScreenState.Loading
            delay(300)
            try {
                val results = repository.search(keyword.trim())
                mutableState.value = if (results.isEmpty()) {
                    MediaScreenState.Empty
                } else {
                    MediaScreenState.Content(results)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                errorReporter.report(AppErrorCategory.NETWORK, "搜索失败：${error.message.orEmpty()}", error)
                mutableState.value = MediaScreenState.Error("搜索失败，请稍后重试。", error)
            }
        }
    }
}
