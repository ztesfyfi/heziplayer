package app.hezi.player.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.model.MediaCategory
import app.hezi.player.domain.model.MediaItem
import app.hezi.player.domain.model.MediaKind
import app.hezi.player.domain.repository.MediaRepository
import app.hezi.player.ui.state.MediaScreenState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class BrowseViewModel(
    private val repository: MediaRepository,
    private val errorReporter: AppErrorReporter
) : ViewModel() {
    private val mutableCategories = MutableStateFlow<MediaScreenState<List<MediaCategory>>>(MediaScreenState.Loading)
    val categories: StateFlow<MediaScreenState<List<MediaCategory>>> = mutableCategories.asStateFlow()

    private val mutableItems = MutableStateFlow<MediaScreenState<List<MediaItem>>>(MediaScreenState.Empty)
    val items: StateFlow<MediaScreenState<List<MediaItem>>> = mutableItems.asStateFlow()

    private val mutableSelectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = mutableSelectedCategory.asStateFlow()

    private var currentPage = 1
    private val mutableHasMore = MutableStateFlow(false)
    val hasMore: StateFlow<Boolean> = mutableHasMore.asStateFlow()
    private var currentKind: MediaKind? = null
    private var categoryJob: Job? = null

    fun load(kind: MediaKind) {
        if (currentKind == kind && mutableCategories.value !is MediaScreenState.Loading &&
            mutableCategories.value !is MediaScreenState.Error
        ) return
        currentKind = kind
        currentPage = 1
        mutableHasMore.value = false
        mutableCategories.value = MediaScreenState.Loading
        mutableItems.value = MediaScreenState.Loading
        viewModelScope.launch {
            try {
                val all = repository.getCategories()
                val filtered = if (kind == MediaKind.MOVIE) {
                    all.filter { it.kind == MediaKind.MOVIE }
                } else {
                    all.filter { it.kind == MediaKind.SERIES || it.kind == MediaKind.ANIME || it.kind == MediaKind.VARIETY }
                }
                mutableCategories.value = if (filtered.isEmpty()) MediaScreenState.Empty else MediaScreenState.Content(filtered)
                val first = filtered.firstOrNull()
                mutableSelectedCategory.value = first?.id
                if (first == null) {
                    mutableItems.value = MediaScreenState.Empty
                } else {
                    loadCategoryPage(first.id, 1, append = false)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                errorReporter.report(AppErrorCategory.NETWORK, "读取影视分类失败", error)
                mutableCategories.value = MediaScreenState.Error(error.message ?: "读取分类失败", error)
                mutableItems.value = MediaScreenState.Empty
            }
        }
    }

    fun selectCategory(categoryId: String) {
        if (mutableSelectedCategory.value == categoryId) return
        mutableSelectedCategory.value = categoryId
        currentPage = 1
        loadCategoryPage(categoryId, 1, append = false)
    }

    fun loadNextPage() {
        val categoryId = mutableSelectedCategory.value ?: return
        val current = (mutableItems.value as? MediaScreenState.Content)?.value.orEmpty()
        if (current.isEmpty() || !mutableHasMore.value) return
        val nextPage = currentPage + 1
        loadCategoryPage(categoryId, nextPage, append = true)
    }

    private fun loadCategoryPage(categoryId: String, page: Int, append: Boolean) {
        categoryJob?.cancel()
        categoryJob = viewModelScope.launch {
            if (!append) mutableItems.value = MediaScreenState.Loading
            try {
                val result = repository.getCategoryItems(categoryId, page)
                currentPage = page
                val previous = if (append) (mutableItems.value as? MediaScreenState.Content)?.value.orEmpty() else emptyList()
                val combined = (previous + result).distinctBy { it.id }
                mutableHasMore.value = result.isNotEmpty() && combined.size > previous.size
                mutableItems.value = if (combined.isEmpty()) MediaScreenState.Empty else MediaScreenState.Content(combined)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                errorReporter.report(AppErrorCategory.NETWORK, "加载影视内容失败", error)
                if (!append) mutableItems.value = MediaScreenState.Error(error.message ?: "加载内容失败", error)
            }
        }
    }
}
