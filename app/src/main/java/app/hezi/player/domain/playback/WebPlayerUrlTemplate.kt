package app.hezi.player.domain.playback

import java.net.URI
import java.net.URLEncoder

/** Validates and expands user-configured HTTPS web-player URL templates. */
object WebPlayerUrlTemplate {
    private const val TOKEN = "{url}"
    private const val VALIDATION_VALUE = "https%3A%2F%2Fmedia.example%2Fstream.m3u8"

    fun isValid(template: String): Boolean {
        if (template.countOccurrences(TOKEN) != 1) return false
        val expanded = template.replace(TOKEN, VALIDATION_VALUE)
        val uri = runCatching { URI(expanded) }.getOrNull() ?: return false
        return uri.scheme.equals("https", true) &&
            !uri.host.isNullOrBlank() &&
            uri.rawUserInfo.isNullOrBlank()
    }

    fun expand(template: String, streamUrl: String): String? {
        if (!isValid(template) || streamUrl.isBlank()) return null
        val encoded = URLEncoder.encode(streamUrl, Charsets.UTF_8.name()).replace("+", "%20")
        return template.replace(TOKEN, encoded)
    }

    private fun String.countOccurrences(token: String): Int =
        windowed(token.length).count { it == token }
}
