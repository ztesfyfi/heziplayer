package app.hezi.player.domain.model

/** Provider-neutral category exposed to presentation. */
data class MediaCategory(
    val id: String,
    val name: String,
    val kind: MediaKind? = null
)
