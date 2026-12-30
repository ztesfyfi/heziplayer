package app.hezi.player.data.error

import app.hezi.player.domain.error.AppError
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

class DefaultAppErrorReporter : AppErrorReporter {
    private val mutableErrors = MutableSharedFlow<AppError>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    override val errors: SharedFlow<AppError> = mutableErrors

    override fun report(error: AppError) {
        mutableErrors.tryEmit(error)
    }

    override fun report(category: AppErrorCategory, message: String, cause: Throwable?) {
        report(AppError(category, message, cause))
    }
}
