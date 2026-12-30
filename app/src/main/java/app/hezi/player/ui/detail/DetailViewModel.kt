package app.hezi.player.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.model.MediaDetail
import app.hezi.player.domain.repository.MediaRepository
import app.hezi.player.ui.state.MediaScreenState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class DetailViewModel(
    private val repository: MediaRepository,
    private val errorReporter: AppErrorReporter
) : ViewModel() {
    private val mutableState = MutableStateFlow<MediaScreenState<MediaDetail>>(MediaScreenState.Loading)
    val state: StateFlow<MediaScreenState<MediaDetail>> = mutableState.asStateFlow()

    fun load(itemId: String) {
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
}
