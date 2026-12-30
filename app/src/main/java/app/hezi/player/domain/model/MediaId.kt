package app.hezi.player.domain.model

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Stable, reversible media identity. Components are UTF-8 percent-encoded so
 * provider/content IDs may safely contain separators such as ':'.
 */
data class MediaId(
    val providerId: String,
    val contentId: String
) {
    init {
        require(providerId.isNotBlank()) { "providerId cannot be blank" }
        require(contentId.isNotBlank()) { "contentId cannot be blank" }
    }

    val encoded: String
        get() = "${providerId.encodeComponent()}:${contentId.encodeComponent()}"

    companion object {
        fun parse(value: String): MediaId? {
            val separator = value.indexOf(':')
            if (separator <= 0 || separator == value.lastIndex) return null
            return runCatching {
                MediaId(
                    value.substring(0, separator).decodeComponent(),
                    value.substring(separator + 1).decodeComponent()
                )
            }.getOrNull()
        }
    }
}

/** Opaque episode identity used only by the playback resolver. */
data class EpisodePlaybackId(
    val providerId: String,
    val vodId: String,
    val sourceFlag: String,
    val playId: String
) {
    val encoded: String
        get() = listOf(providerId, vodId, sourceFlag, playId)
            .joinToString(":") { it.encodeComponent() }

    companion object {
        fun parse(value: String): EpisodePlaybackId? {
            val parts = value.split(':')
            if (parts.size != COMPONENT_COUNT) return null
            return runCatching {
                EpisodePlaybackId(
                    parts[0].decodeComponent(),
                    parts[1].decodeComponent(),
                    parts[2].decodeComponent(),
                    parts[3].decodeComponent()
                )
            }.getOrNull()
        }

        private const val COMPONENT_COUNT = 4
    }
}

private fun String.encodeComponent(): String =
    URLEncoder.encode(this, "UTF-8").replace("+", "%20")

private fun String.decodeComponent(): String =
    URLDecoder.decode(this, "UTF-8")
