package app.hezi.player.domain.model

/** UI-facing model, independent from TVBox wire formats. */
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

enum class MediaKind { MOVIE, SERIES, VARIETY, ANIME, LIVE_CHANNEL }

data class MediaCategory(val id: String, val name: String)

data class Episode(
    val id: String,
    val title: String,
    val episodeNumber: Int,
    val playSourceName: String
)
