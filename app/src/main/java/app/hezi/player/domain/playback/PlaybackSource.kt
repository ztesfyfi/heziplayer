package app.hezi.player.domain.playback

import app.hezi.player.domain.model.PlaybackUrl

/** Playback engines consume normalized requests, never TVBox/IPTV source payloads. */
sealed interface PlaybackSource {
    data class NativeStream(val stream: PlaybackUrl) : PlaybackSource

    /** A user-configured web player page, not a raw media stream URL. */
    data class WebPage(
        val pageUrl: String,
        val requestHeaders: Map<String, String> = emptyMap(),
        val pageTitle: String = ""
    ) : PlaybackSource
}
