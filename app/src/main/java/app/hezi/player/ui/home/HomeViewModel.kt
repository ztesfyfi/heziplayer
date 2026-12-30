package app.hezi.player.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.data.tvbox.MediaHubSubscriptionRepository
import app.hezi.player.data.tvbox.SubscriptionRefreshResult
import app.hezi.player.domain.repository.MediaRepository
import app.hezi.player.domain.repository.MediaSection
import app.hezi.player.ui.state.MediaScreenState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class HomeViewModel(
    private val repository: MediaRepository,
    private val errorReporter: AppErrorReporter,
    private val subscriptions: MediaHubSubscriptionRepository
) : ViewModel() {
    private val mutableState =
        MutableStateFlow<MediaScreenState<List<MediaSection>>>(MediaScreenState.Loading)
    val state: StateFlow<MediaScreenState<List<MediaSection>>> = mutableState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            mutableState.value = MediaScreenState.Loading
            try {
                val sections = repository.getHomeSections()
                mutableState.value = if (sections.isEmpty()) {
                    MediaScreenState.Empty
                } else {
                    MediaScreenState.Content(sections)
                }

                // Render persisted local sites first; refresh subscriptions after the first state is published.
                val refreshResults = try {
                    subscriptions.refreshEnabled()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    emptyMap()
                }
                if (refreshResults.values.any { it is SubscriptionRefreshResult.Updated }) {
                    try {
                        val refreshedSections = repository.getHomeSections()
                        mutableState.value = if (refreshedSections.isEmpty()) {
                            MediaScreenState.Empty
                        } else {
                            MediaScreenState.Content(refreshedSections)
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Throwable) {
                        // Keep the already-rendered local-snapshot-backed content on refresh errors.
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                errorReporter.report(AppErrorCategory.UNKNOWN, "首页内容加载失败：${error.message.orEmpty()}", error)
                mutableState.value = MediaScreenState.Error("内容加载失败，请检查网络和数据源。", error)
            }
        }
    }
}
