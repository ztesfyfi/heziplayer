package app.hezi.player.data.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.playback.PlaybackCoordinator
import app.hezi.player.domain.playback.PlaybackSource
import app.hezi.player.domain.playback.PlaybackState
import app.hezi.player.domain.playback.PlaybackTrack
import app.hezi.player.domain.playback.PlaybackTrackType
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
        override fun onTracksChanged(tracks: Tracks) = publishState()

        override fun onPlayerError(error: PlaybackException) {
            failCurrentPlayback(
                error.localizedMessage ?: "视频播放失败",
                "Media3 播放失败：${error.errorCodeName}",
                error
            )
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

            val playbackHttpClient = OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .addInterceptor(PlaybackRedirectInterceptor(stream.url.toHttpUrl(), stream.headers))
                .build()
            val httpFactory = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(playbackHttpClient)
            val dataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)
            val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            val subtitleConfigurations = stream.subtitles.mapNotNull { subtitle ->
                val subtitleUri = Uri.parse(subtitle.url)
                val cleanUrl = subtitle.url.substringBefore('?')
                val mimeType = when {
                    cleanUrl.endsWith(".vtt", true) -> MimeTypes.TEXT_VTT
                    cleanUrl.endsWith(".srt", true) -> MimeTypes.APPLICATION_SUBRIP
                    cleanUrl.endsWith(".ttml", true) || cleanUrl.endsWith(".xml", true) -> MimeTypes.APPLICATION_TTML
                    else -> null
                } ?: return@mapNotNull null
                MediaItem.SubtitleConfiguration.Builder(subtitleUri)
                    .setId(subtitle.id)
                    .setLabel(subtitle.label.ifBlank { subtitle.language })
                    .setLanguage(subtitle.language.ifBlank { null })
                    .setMimeType(mimeType)
                    .build()
            }
            val mediaItem = MediaItem.Builder()
                .setUri(uri)
                .setSubtitleConfigurations(subtitleConfigurations)
                .build()
            // The redirect interceptor captures this stream's origin and headers.
            // Never reuse a player created for a previous stream, or HLS/DASH child
            // requests may keep using stale credentials and redirect policy.
            val previousTrackSelectionParameters = player?.trackSelectionParameters
            player?.let { previous ->
                previous.removeListener(listener)
                previous.release()
            }
            val current = ExoPlayer.Builder(appContext)
                .setMediaSourceFactory(mediaSourceFactory)
                .build()
                .also {
                    previousTrackSelectionParameters?.let { parameters ->
                        it.trackSelectionParameters = parameters
                    }
                    player = it
                    it.addListener(listener)
                }

            current.setMediaSource(mediaSourceFactory.createMediaSource(mediaItem))
            current.seekTo(startPositionMs.coerceAtLeast(0L))
            current.prepare()
            current.playWhenReady = true
            mutableState.value = PlaybackState(
                isBuffering = true,
                positionMs = startPositionMs.coerceAtLeast(0L),
                playbackEnded = false
            )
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

    override fun setPreferredQuality(quality: String) {
        val current = player ?: return
        val maxSize = when (quality.uppercase()) {
            "2160P", "4K" -> 3840 to 2160
            "1080P" -> 1920 to 1080
            "720P" -> 1280 to 720
            "480P" -> 854 to 480
            "360P" -> 640 to 360
            else -> Int.MAX_VALUE to Int.MAX_VALUE
        }
        current.trackSelectionParameters = current.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(maxSize.first, maxSize.second)
            .build()
        publishState()
    }

    override fun setSubtitlesEnabled(enabled: Boolean) {
        val current = player ?: return
        current.trackSelectionParameters = current.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
            .build()
        publishState()
    }

    override fun selectTrack(type: PlaybackTrackType, trackId: String?) {
        val current = player ?: return
        val trackType = if (type == PlaybackTrackType.AUDIO) C.TRACK_TYPE_AUDIO else C.TRACK_TYPE_TEXT
        if (trackId == null) {
            current.trackSelectionParameters = current.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(trackType)
                .setTrackTypeDisabled(trackType, type == PlaybackTrackType.SUBTITLE)
                .build()
            publishState()
            return
        }
        val parts = trackId.split(':')
        val groupIndex = parts.getOrNull(0)?.toIntOrNull() ?: return
        val trackIndex = parts.getOrNull(1)?.toIntOrNull() ?: return
        val group = current.currentTracks.groups.getOrNull(groupIndex) ?: return
        if (group.type != trackType || trackIndex !in 0 until group.length ||
            !group.isTrackSupported(trackIndex)
        ) return
        current.trackSelectionParameters = current.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(trackType, false)
            .clearOverridesOfType(trackType)
            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(trackIndex)))
            .build()
        publishState()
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
        val tracks = current.currentTracks.groups.flatMapIndexed { groupIndex, group ->
            val type = when (group.type) {
                C.TRACK_TYPE_AUDIO -> PlaybackTrackType.AUDIO
                C.TRACK_TYPE_TEXT -> PlaybackTrackType.SUBTITLE
                else -> null
            } ?: return@flatMapIndexed emptyList()
            (0 until group.length).filter(group::isTrackSupported).map { trackIndex ->
                val format = group.getTrackFormat(trackIndex)
                PlaybackTrack(
                    id = "${groupIndex}:${trackIndex}",
                    label = format.trackLabel(),
                    type = type,
                    language = format.language,
                    selected = group.isTrackSelected(trackIndex)
                )
            }
        }
        mutableState.value = mutableState.value.copy(
            isPlaying = current.isPlaying,
            isBuffering = current.playbackState == Player.STATE_BUFFERING,
            positionMs = current.currentPosition.coerceAtLeast(0L),
            durationMs = duration,
            playbackSpeed = current.playbackParameters.speed,
            errorMessage = if (current.playbackState == Player.STATE_IDLE) mutableState.value.errorMessage else null,
            playbackEnded = current.playbackState == Player.STATE_ENDED,
            tracks = tracks
        )
    }

    private fun Format.trackLabel(): String {
        val languageName = language?.takeIf { it.isNotBlank() && it != "und" }
        val detail = when {
            channelCount > 0 -> "$channelCount 声道"
            sampleRate > 0 -> "${sampleRate / 1000} kHz"
            else -> null
        }
        return listOfNotNull(label?.takeIf(String::isNotBlank), languageName, detail)
            .distinct()
            .joinToString(" · ")
            .ifBlank { "未命名音轨" }
    }

    private fun reportFailure(message: String, cause: Throwable? = null) {
        failCurrentPlayback(message, message, cause)
    }

    /**
     * A failed request must not leave the previously selected stream playing underneath
     * the error UI. Stop and clear the old item before publishing the failure state.
     */
    private fun failCurrentPlayback(message: String, reportMessage: String, cause: Throwable? = null) {
        player?.let { current ->
            runCatching {
                current.stop()
                current.clearMediaItems()
            }
        }
        mutableState.value = PlaybackState(errorMessage = message)
        errorReporter.report(AppErrorCategory.PLAYBACK, reportMessage, cause)
    }
}
