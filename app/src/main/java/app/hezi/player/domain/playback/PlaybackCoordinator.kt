package app.hezi.player.domain.playback

import app.hezi.player.domain.model.PlaybackUrl

/** Player-engine-independent controls exposed to the rest of the app. */
interface PlaybackCoordinator {
    val state: PlaybackState

    fun play(source: PlaybackUrl)
    fun pause()
    fun resume()
    fun seekTo(positionMs: Long)
    fun stop()
    fun release()
}

data class PlaybackState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null
)
