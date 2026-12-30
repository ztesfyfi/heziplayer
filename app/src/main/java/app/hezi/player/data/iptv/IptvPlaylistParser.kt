package app.hezi.player.data.iptv

import app.hezi.player.domain.model.IptvChannel
import app.hezi.player.domain.model.IptvGroup
import java.net.URI
import java.security.MessageDigest

/**
 * Parses user-provided M3U and simple TXT playlists.
 * Unsupported entries are skipped; a playlist with no usable streams is rejected.
 */
class IptvPlaylistParser {
    fun parse(content: String, format: IptvFormat): List<IptvGroup> {
        require(content.isNotBlank()) { "播放列表为空" }
        val groups = when (format) {
            IptvFormat.M3U -> parseM3u(content)
            IptvFormat.TXT -> parseTxt(content)
            else -> throw IllegalArgumentException("当前只支持 M3U 和 TXT 播放列表")
        }
        val result = groups.mapNotNull { (name, channels) ->
            val valid = channels.distinctBy { it.streamUrl }
            if (valid.isEmpty()) null else IptvGroup(
                id = stableId(name),
                name = name,
                channels = valid
            )
        }
        require(result.isNotEmpty()) { "播放列表中没有可用的 HTTP(S) 直播地址" }
        return result
    }

    private fun parseM3u(content: String): List<Pair<String, List<IptvChannel>>> {
        val grouped = linkedMapOf<String, MutableList<IptvChannel>>()
        var pending: PendingChannel? = null
        var pendingHeaders = linkedMapOf<String, String>()
        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim().removePrefix("\uFEFF")
            when {
                line.isBlank() || line == "#EXTM3U" -> Unit
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val comma = line.indexOf(',')
                    val metadata = if (comma >= 0) line.substring(0, comma) else line
                    val displayName = if (comma >= 0) line.substring(comma + 1).trim() else ""
                    val attributes = parseAttributes(metadata)
                    pending = PendingChannel(
                        name = attributes["tvg-name"].orEmpty().ifBlank { displayName }.ifBlank { "未命名频道" },
                        group = attributes["group-title"].orEmpty().ifBlank { "未分组" },
                        logo = attributes["tvg-logo"],
                        epgId = attributes["tvg-id"]
                    )
                    pendingHeaders = linkedMapOf()
                }
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val option = line.substringAfter(':')
                    val key = option.substringBefore('=').trim().lowercase()
                    val value = option.substringAfter('=', "").trim()
                    when (key) {
                        "http-user-agent" -> if (value.isNotBlank()) pendingHeaders["User-Agent"] = value
                        "http-referrer", "http-referer" -> if (value.isNotBlank()) pendingHeaders["Referer"] = value
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val channel = pending
                    if (channel != null) {
                        createChannel(line, channel.name, channel.group, channel.logo, channel.epgId, pendingHeaders)
                            ?.let { grouped.getOrPut(channel.group) { mutableListOf() }.add(it) }
                    } else {
                        createChannel(line, line.substringAfterLast('/').ifBlank { "直播频道" }, "未分组", null, null, emptyMap())
                            ?.let { grouped.getOrPut("未分组") { mutableListOf() }.add(it) }
                    }
                    pending = null
                    pendingHeaders = linkedMapOf()
                }
            }
        }
        return grouped.map { it.key to it.value }
    }

    private fun parseTxt(content: String): List<Pair<String, List<IptvChannel>>> {
        val grouped = linkedMapOf<String, MutableList<IptvChannel>>()
        var group = "未分组"
        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim().removePrefix("\uFEFF")
            if (line.isBlank()) return@forEach
            if (line.startsWith("#") && line.endsWith("#") && line.length > 2) {
                group = line.removePrefix("#").removeSuffix("#").trim().ifBlank { "未分组" }
                return@forEach
            }
            if (line.startsWith("#")) return@forEach
            val separator = line.indexOf(',')
            if (separator <= 0 || separator == line.lastIndex) return@forEach
            val name = line.substring(0, separator).trim().ifBlank { "未命名频道" }
            val address = line.substring(separator + 1).trim()
            createChannel(address, name, group, null, null, emptyMap())
                ?.let { grouped.getOrPut(group) { mutableListOf() }.add(it) }
        }
        return grouped.map { it.key to it.value }
    }

    private fun createChannel(
        address: String,
        name: String,
        group: String,
        logo: String?,
        epgId: String?,
        headers: Map<String, String>
    ): IptvChannel? {
        val uri = runCatching { URI(address) }.getOrNull() ?: return null
        if (!(uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) ||
            uri.host.isNullOrBlank() || uri.rawUserInfo != null
        ) return null
        return IptvChannel(
            id = stableId("$group|$name|$address"),
            name = name,
            streamUrl = address,
            group = group,
            logoUrl = logo?.takeIf(String::isNotBlank),
            epgChannelId = epgId?.takeIf(String::isNotBlank),
            headers = headers
        )
    }

    private fun parseAttributes(metadata: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val regex = Regex("""([A-Za-z0-9_-]+)="([^"]*)"|([A-Za-z0-9_-]+)=([^\\s]*)""")
        regex.findAll(metadata).forEach { match ->
            val key = (match.groups[1]?.value ?: match.groups[3]?.value).orEmpty().lowercase()
            val value = match.groups[2]?.value ?: match.groups[4]?.value.orEmpty()
            if (key.isNotBlank()) result[key] = value
        }
        return result
    }

    private fun stableId(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }

    private data class PendingChannel(
        val name: String,
        val group: String,
        val logo: String?,
        val epgId: String?
    )
}
