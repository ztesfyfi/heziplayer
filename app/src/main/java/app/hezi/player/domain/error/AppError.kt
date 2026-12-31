package app.hezi.player.domain.error

import kotlinx.coroutines.flow.SharedFlow

class MediaSourceUnavailableException(message: String = "播放源已停用或不存在") : IllegalStateException(message)

enum class AppErrorCategory {
    NETWORK,
    SOURCE_CONFIG,
    PARSING,
    STORAGE,
    PLAYBACK,
    UNKNOWN
}

data class AppError(
    val category: AppErrorCategory,
    val message: String,
    val cause: Throwable? = null,
    val occurredAtEpochMs: Long = System.currentTimeMillis()
)

interface AppErrorReporter {
    val errors: SharedFlow<AppError>
    fun report(error: AppError)
    fun report(category: AppErrorCategory, message: String, cause: Throwable? = null)
}
