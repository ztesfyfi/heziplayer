package app.hezi.player.data.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.model.PlaybackUrl
import app.hezi.player.domain.playback.PlaybackCoordinator
import app.hezi.player.domain.playback.PlaybackSource
import app.hezi.player.domain.playback.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Media3 implementation for direct HTTP(S) media streams. */
class Media3PlaybackCoordinator(
    context: Context,
    private val errorReporter: AppErrorReporter
) : PlaybackCoordinator {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = mutableState.asStateFlow()

    private var player: ExoPlayer? = null
    val media3Player: ExoPlayer? get() = player

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) = publishState()
        override fun onIsPlayingChanged(isPlaying: Boolean) = publishState()

        override fun onPlayerError(error: PlaybackException) {
            mutableState.value = mutableState.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = error.localizedMessage ?: "视频播放失败"
            )
            errorReporter.report(AppErrorCategory.PLAYBACK, "Media3 播放失败：${error.errorCodeName}", error)
        }
    }

    init {
        scope.launch {
            while (isActive) {
                publishState()
                delay(500)
            }
        }
    }

    override fun play(source: PlaybackSource, startPositionMs: Long) {
        val stream = (source as? PlaybackSource.NativeStream)?.stream
        if (stream == null) {
            reportFailure("当前 Media3 引擎只支持直接媒体流，网页播放器需使用独立 WebView 引擎。")
            return
        }
        try {
            val uri = Uri.parse(stream.url)
            require(uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) {
                "只支持 HTTP 或 HTTPS 视频地址"
            }
            require(uri.host?.isNotBlank() == true) { "视频地址无效" }

            val httpFactory = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(false)
                .setDefaultRequestProperties(stream.headers)
            val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)
            val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            val current = player ?: ExoPlayer.Builder(appContext)
                .setMediaSourceFactory(mediaSourceFactory)
                .build()
                .also {
                    player = it
                    it.addListener(listener)
                }

            current.setMediaSource(mediaSourceFactory.createMediaSource(MediaItem.fromUri(uri)))
            current.seekTo(startPositionMs.coerceAtLeast(0L))
            current.prepare()
            current.playWhenReady = true
            mutableState.value = PlaybackState(isBuffering = true, positionMs = startPositionMs.coerceAtLeast(0L))
        } catch (error: Throwable) {
            reportFailure(error.message ?: "无法启动播放器", error)
        }
    }

    override fun pause() {
        player?.pause()
        publishState()
    }

    override fun resume() {
        player?.play()
        publishState()
    }

    override fun seekTo(positionMs: Long) {
        player?.seekTo(positionMs.coerceAtLeast(0L))
        publishState()
    }

    override fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.25f, 3f)
        player?.setPlaybackSpeed(safeSpeed)
        mutableState.value = mutableState.value.copy(playbackSpeed = safeSpeed)
    }

    override fun stop() {
        player?.stop()
        player?.clearMediaItems()
        mutableState.value = PlaybackState()
    }

    override fun release() {
        player?.removeListener(listener)
        player?.release()
        player = null
        scope.cancel()
        mutableState.value = PlaybackState()
    }

    private fun publishState() {
        val current = player ?: return
        val duration = current.duration.takeUnless { it == C.TIME_UNSET || it < 0L } ?: 0L
        mutableState.value = mutableState.value.copy(
            isPlaying = current.isPlaying,
            isBuffering = current.playbackState == Player.STATE_BUFFERING,
            positionMs = current.currentPosition.coerceAtLeast(0L),
            durationMs = duration,
            playbackSpeed = current.playbackParameters.speed,
            errorMessage = if (current.playbackState == Player.STATE_IDLE) mutableState.value.errorMessage else null
        )
    }

    private fun reportFailure(message: String, cause: Throwable? = null) {
        mutableState.value = mutableState.value.copy(
            isPlaying = false,
            isBuffering = false,
            errorMessage = message
        )
        errorReporter.report(AppErrorCategory.PLAYBACK, message, cause)
    }
}
