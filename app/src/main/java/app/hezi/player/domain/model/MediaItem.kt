package app.hezi.player.domain.model

/** Stable identity across provider results; use both fields when deduplicating. */
data class MediaIdentity(
    val providerId: String,
    val contentId: String
) {
    val stableId: String get() = MediaId(providerId, contentId).encoded
}

data class MediaItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val overview: String = "",
    val year: String = "",
    val score: String = "",
    val kind: MediaKind = MediaKind.MOVIE,
    val progressPercent: Float? = null
)

data class MediaDetail(
    val media: MediaItem,
    val directors: List<String> = emptyList(),
    val actors: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val duration: String = "",
    val playSources: List<PlaySource> = emptyList()
)

data class PlaySource(
    val id: String,
    val name: String,
    val episodes: List<Episode>
)

data class Episode(
    val id: String,
    val title: String,
    val episodeNumber: Int,
    val playSourceId: String
)

/** Resolved, normalized playback input. The player consumes only this model. */
data class PlaybackUrl(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrack> = emptyList()
)

data class SubtitleTrack(
    val id: String,
    val language: String,
    val label: String,
    val url: String
)

enum class MediaKind { MOVIE, SERIES, VARIETY, ANIME, LIVE_CHANNEL }
