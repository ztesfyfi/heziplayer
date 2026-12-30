package app.hezi.player.domain.playback

import kotlinx.coroutines.flow.StateFlow

/** Player-engine-independent controls exposed to the rest of the app. */
interface PlaybackCoordinator {
    val state: StateFlow<PlaybackState>

    fun play(source: PlaybackSource, startPositionMs: Long = 0L)
    fun pause()
    fun resume()
    fun seekTo(positionMs: Long)
    fun setPlaybackSpeed(speed: Float)
    fun stop()
    fun release()
}

data class PlaybackState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val errorMessage: String? = null
)
