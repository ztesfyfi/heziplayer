package app.hezi.player.ui.iptv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hezi.player.data.iptv.IptvFormat
import app.hezi.player.data.iptv.EpgChannelMatcher
import app.hezi.player.data.iptv.IptvSourceRepository
import app.hezi.player.data.iptv.IptvSourceSummary
import app.hezi.player.data.iptv.EpgGuide
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.model.IptvGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class IptvViewModel(
    private val repository: IptvSourceRepository,
    private val errorReporter: AppErrorReporter
) : ViewModel() {
    val sources: StateFlow<List<IptvSourceSummary>> = repository.observeSources().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList()
    )
    private val mutableGroups = MutableStateFlow<List<IptvGroup>>(emptyList())
    val groups: StateFlow<List<IptvGroup>> = mutableGroups.asStateFlow()
    private val mutableEpgGuide = MutableStateFlow(EpgGuide(emptyMap(), emptyMap()))
    val epgGuide: StateFlow<EpgGuide> = mutableEpgGuide.asStateFlow()
    private val mutableSelectedSourceId = MutableStateFlow<String?>(null)
    val selectedSourceId: StateFlow<String?> = mutableSelectedSourceId.asStateFlow()
    private val mutableStatus = MutableStateFlow("")
    val status: StateFlow<String> = mutableStatus.asStateFlow()
    private var sourceLoadJob: Job? = null

    fun importPlaylist(name: String, format: IptvFormat, content: String) {
        viewModelScope.launch {
            try {
                val imported = repository.importPlaylist(name, format, content)
                mutableStatus.value = "已导入 " + imported.name + "：" + imported.groupCount +
                    " 个分组，" + imported.channelCount + " 个频道"
                selectSource(imported.id)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mutableStatus.value = error.message ?: "IPTV 导入失败"
                errorReporter.report(AppErrorCategory.PARSING, "IPTV 播放列表导入失败", error)
            }
        }
    }

    fun importFromUrl(name: String, address: String, format: IptvFormat) {
        viewModelScope.launch {
            try {
                val imported = repository.importFromHttpsUrl(name, address, format)
                mutableStatus.value = "已导入 " + imported.name + "：" + imported.groupCount +
                    " 个分组，" + imported.channelCount + " 个频道"
                selectSource(imported.id)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mutableStatus.value = error.message ?: "远程 IPTV 导入失败"
                errorReporter.report(AppErrorCategory.NETWORK, "远程 IPTV 导入失败", error)
            }
        }
    }

    fun selectSource(id: String) {
        mutableSelectedSourceId.value = id
        mutableGroups.value = emptyList()
        mutableEpgGuide.value = EpgGuide(emptyMap(), emptyMap())
        sourceLoadJob?.cancel()
        sourceLoadJob = viewModelScope.launch {
            try {
                val loadedGroups = repository.loadGroups(id)
                if (mutableSelectedSourceId.value != id) return@launch
                mutableGroups.value = loadedGroups
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (mutableSelectedSourceId.value == id) {
                    mutableGroups.value = emptyList()
                    mutableStatus.value = error.message ?: "读取 IPTV 频道失败"
                }
                errorReporter.report(AppErrorCategory.STORAGE, "读取 IPTV 频道失败", error)
                return@launch
            }

            // EPG is optional: a damaged guide must never hide a successfully loaded playlist.
            try {
                val guide = repository.loadEpg(id)
                if (mutableSelectedSourceId.value == id) {
                    mutableEpgGuide.value = guide
                    mutableGroups.value = EpgChannelMatcher.attachMissingIds(mutableGroups.value, guide.channelNames)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (mutableSelectedSourceId.value == id) {
                    mutableEpgGuide.value = EpgGuide(emptyMap(), emptyMap())
                    mutableStatus.value = error.message ?: "读取 EPG 节目单失败"
                }
                errorReporter.report(AppErrorCategory.PARSING, "读取 EPG 节目单失败", error)
            }
        }
    }

    fun importFromXtreamCodes(name: String, server: String, username: String, password: String) {
        viewModelScope.launch {
            try {
                val imported = repository.importFromXtreamCodes(name, server, username, password)
                mutableStatus.value = "Xtream Codes 导入成功：" + imported.channelCount + " 个频道"
                selectSource(imported.id)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mutableStatus.value = error.message ?: "Xtream Codes 导入失败"
                errorReporter.report(AppErrorCategory.NETWORK, "Xtream Codes 导入失败", error)
            }
        }
    }

    fun importEpgFromUrl(sourceId: String, address: String) {
        viewModelScope.launch {
            try {
                val guide = repository.importEpgFromHttpsUrl(sourceId, address)
                if (mutableSelectedSourceId.value == sourceId) {
                    mutableEpgGuide.value = guide
                    mutableGroups.value = EpgChannelMatcher.attachMissingIds(mutableGroups.value, guide.channelNames)
                    mutableStatus.value = "EPG 节目单导入成功"
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (mutableSelectedSourceId.value == sourceId) {
                    mutableStatus.value = error.message ?: "EPG 导入失败"
                }
                errorReporter.report(AppErrorCategory.NETWORK, "XMLTV 节目单导入失败", error)
            }
        }
    }

    fun setEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch {
            try {
                repository.setEnabled(id, enabled)
                if (!enabled && mutableSelectedSourceId.value == id) clearSelection()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mutableStatus.value = error.message ?: "更新 IPTV 数据源失败"
            }
        }
    }

    fun reportImportError(message: String) {
        mutableStatus.value = message
        errorReporter.report(AppErrorCategory.STORAGE, message)
    }

    fun remove(id: String) {
        viewModelScope.launch {
            try {
                repository.remove(id)
                if (mutableSelectedSourceId.value == id) clearSelection()
                mutableStatus.value = "已删除 IPTV 数据源"
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mutableStatus.value = error.message ?: "删除 IPTV 数据源失败"
            }
        }
    }

    private fun clearSelection() {
        sourceLoadJob?.cancel()
        sourceLoadJob = null
        mutableSelectedSourceId.value = null
        mutableGroups.value = emptyList()
        mutableEpgGuide.value = EpgGuide(emptyMap(), emptyMap())
    }
}
