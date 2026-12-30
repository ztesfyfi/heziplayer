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
    /** Sets a maximum video resolution; AUTO removes the user-imposed cap. */
    fun setPreferredQuality(quality: String)
    fun setSubtitlesEnabled(enabled: Boolean)
    fun selectTrack(type: PlaybackTrackType, trackId: String?)
    fun stop()
    fun release()
}

enum class PlaybackTrackType { AUDIO, SUBTITLE }

data class PlaybackTrack(
    val id: String,
    val label: String,
    val type: PlaybackTrackType,
    val language: String? = null,
    val selected: Boolean = false
)

data class PlaybackState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val errorMessage: String? = null,
    val playbackEnded: Boolean = false,
    val tracks: List<PlaybackTrack> = emptyList()
)
