package app.hezi.player.domain.model

/** Normalized IPTV channel; playlist-specific tags stay in data/iptv. */
data class IptvChannel(
    val id: String,
    val name: String,
    val streamUrl: String,
    val group: String = "",
    val logoUrl: String? = null,
    val epgChannelId: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val playbackMode: IptvPlaybackMode = IptvPlaybackMode.AUTO
)

enum class IptvPlaybackMode {
    AUTO,
    MEDIA3,
    WEBVIEW
}

data class IptvGroup(
    val id: String,
    val name: String,
    val channels: List<IptvChannel>
)

data class EpgProgram(
    val channelId: String,
    val title: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val description: String = ""
)
