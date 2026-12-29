package app.hezi.player.data.iptv

import app.hezi.player.domain.model.IptvChannel
import app.hezi.player.domain.model.IptvGroup

/** Import and parsing boundary for user-supplied IPTV sources. */
interface IptvSourceProvider {
    val sourceId: String
    suspend fun loadGroups(): List<IptvGroup>
}

enum class IptvFormat {
    M3U,
    TXT,
    XTREAM_CODES,
    WEB_PAGE
}

data class IptvSourceConfig(
    val id: String,
    val name: String,
    val format: IptvFormat,
    val address: String,
    val enabled: Boolean = true
)
