package app.hezi.player.data.iptv

import android.net.Uri
import app.hezi.player.data.local.dao.IptvSourceDao
import app.hezi.player.data.network.NetworkClient
import app.hezi.player.data.network.NetworkAccessPolicy
import app.hezi.player.data.local.entity.IptvSourceEntity
import app.hezi.player.domain.model.IptvGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.util.LinkedHashMap

data class IptvSourceSummary(
    val id: String,
    val name: String,
    val format: IptvFormat,
    val enabled: Boolean,
    val groupCount: Int,
    val channelCount: Int,
    val hasEpg: Boolean = false
)

class IptvSourceRepository(
    private val dao: IptvSourceDao,
    private val parser: IptvPlaylistParser,
    private val epgParser: XmlTvEpgParser,
    private val networkClient: NetworkClient,
    private val contentCipher: IptvContentCipher
) {
    // Keep only lightweight counts, not parsed channel lists, to avoid retaining large playlists in memory.
    private data class SummaryCacheEntry(
        val contentFingerprint: String,
        val format: IptvFormat,
        val groupCount: Int,
        val channelCount: Int
    )

    private val summaryCache = object : LinkedHashMap<String, SummaryCacheEntry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SummaryCacheEntry>?): Boolean = size > 64
    }

    private fun summarize(row: IptvSourceEntity): IptvSourceSummary {
        val format = IptvFormat.valueOf(row.format)
        val fingerprint = MessageDigest.getInstance("SHA-256")
            .digest(row.content.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val cached = synchronized(summaryCache) { summaryCache[row.id] }
        val counts = if (cached != null && cached.contentFingerprint == fingerprint && cached.format == format) {
            cached
        } else {
            val groups = runCatching { parser.parse(row.content, format) }.getOrDefault(emptyList())
            SummaryCacheEntry(fingerprint, format, groups.size, groups.sumOf { it.channels.size }).also {
                synchronized(summaryCache) { summaryCache[row.id] = it }
            }
        }
        return IptvSourceSummary(
            row.id, row.name, format, row.enabled,
            counts.groupCount, counts.channelCount, row.epgContent != null
        )
    }

    fun observeSources(): Flow<List<IptvSourceSummary>> = dao.observeAll().map { rows ->
        // Reuse counts for unchanged playlists; parse only newly imported or edited content.
        withContext(Dispatchers.Default) {
            val activeIds = rows.mapTo(HashSet()) { it.id }
            synchronized(summaryCache) { summaryCache.keys.retainAll(activeIds) }
            val summaries = ArrayList<IptvSourceSummary>(rows.size)
            for (row in rows) summaries += summarize(decodeAndMigrate(row))
            summaries
        }
    }

    suspend fun importPlaylist(name: String, format: IptvFormat, content: String): IptvSourceSummary {
        require(content.toByteArray(Charsets.UTF_8).size <= MAX_PLAYLIST_BYTES) {
            "播放列表超过 ${MAX_PLAYLIST_BYTES / (1024 * 1024)} MiB 限制"
        }
        val groups = withContext(Dispatchers.Default) { parser.parse(content, format) }
        val safeName = name.trim().ifBlank { "IPTV 播放列表" }
        val id = stableId(safeName + "|" + format.name + "|" + content)
        val encryptedContent = contentCipher.encrypt(content, aad(id, "playlist"))
        dao.upsert(
            IptvSourceEntity(
                id = id, name = safeName, format = format.name, content = encryptedContent,
                enabled = true, sortOrder = dao.getAll().size,
                updatedAtEpochMs = System.currentTimeMillis(), contentEncrypted = true
            )
        )
        return IptvSourceSummary(id, safeName, format, true, groups.size, groups.sumOf { it.channels.size })
    }

    suspend fun importFromUrl(name: String, address: String, format: IptvFormat): IptvSourceSummary {
        val content = fetchConfiguredText(address, "下载 IPTV 播放列表失败", 20_000)
        return importPlaylist(name, format, content)
    }

    suspend fun loadGroups(sourceId: String): List<IptvGroup> {
        val stored = dao.getById(sourceId) ?: throw IllegalArgumentException("找不到 IPTV 数据源")
        check(stored.enabled) { "该 IPTV 数据源已停用" }
        val row = decodeAndMigrate(stored)
        return withContext(Dispatchers.Default) { parser.parse(row.content, IptvFormat.valueOf(row.format)) }
    }

    suspend fun importFromXtreamCodes(
        name: String,
        serverAddress: String,
        username: String,
        password: String
    ): IptvSourceSummary {
        require(username.isNotBlank() && password.isNotBlank()) { "Xtream Codes 用户名和密码不能为空" }
        val server = Uri.parse(serverAddress.trim())
        require(
            (server.scheme.equals("https", true) || server.scheme.equals("http", true)) &&
                !server.host.isNullOrBlank() && server.userInfo.isNullOrBlank()
        ) {
            "Xtream Codes 服务端必须是有效 HTTP(S) 地址，且不能在 URL 中嵌入账号密码"
        }
        val basePath = server.path.orEmpty().trimEnd('/')
        val playlistUrl = server.buildUpon()
            .path(basePath + "/get.php")
            .clearQuery()
            .appendQueryParameter("username", username)
            .appendQueryParameter("password", password)
            .appendQueryParameter("type", "m3u_plus")
            .appendQueryParameter("output", "m3u8")
            .build().toString()
        val playlist = fetchConfiguredText(playlistUrl, "下载 Xtream Codes 播放列表失败", 30_000)
        // Xtream credentials may be embedded in returned stream URLs; importPlaylist encrypts
        // the complete playlist before it is persisted in Room.
        return importPlaylist(name, IptvFormat.M3U, playlist)
    }

    suspend fun importEpgFromUrl(sourceId: String, address: String): EpgGuide {
        val content = fetchConfiguredText(address, "下载 XMLTV 节目单失败", 30_000, MAX_EPG_BYTES)
        return persistEpgContent(sourceId, content)
    }

    internal suspend fun persistEpgContent(sourceId: String, content: String): EpgGuide {
        require(content.toByteArray(Charsets.UTF_8).size <= MAX_EPG_BYTES) {
            "XMLTV 节目单超过 ${MAX_EPG_BYTES / (1024 * 1024)} MiB 限制"
        }
        val guide = withContext(Dispatchers.Default) { epgParser.parse(content) }
        require(guide.programmes.isNotEmpty()) { "XMLTV 文件中没有有效节目数据" }
        val stored = dao.getById(sourceId) ?: throw IllegalStateException("IPTV 数据源已删除，未能保存 EPG 节目单")
        decodeAndMigrate(stored)
        val encryptedEpg = contentCipher.encrypt(content, aad(sourceId, "epg"))
        val updatedRows = dao.updateEpg(sourceId, encryptedEpg, System.currentTimeMillis())
        check(updatedRows == 1) { "IPTV 数据源已删除，未能保存 EPG 节目单" }
        return guide
    }

    suspend fun loadEpg(sourceId: String): EpgGuide {
        val stored = dao.getById(sourceId) ?: throw IllegalArgumentException("找不到 IPTV 数据源")
        val row = decodeAndMigrate(stored)
        val content = row.epgContent?.takeIf(String::isNotBlank) ?: return EpgGuide(emptyMap(), emptyMap())
        return withContext(Dispatchers.Default) { epgParser.parse(content) }
    }

    private suspend fun fetchConfiguredText(
        address: String,
        failureMessage: String,
        readTimeoutMs: Int,
        maxBytes: Int = MAX_PLAYLIST_BYTES
    ): String {
        val uri = runCatching { URI(address) }.getOrNull()
        require(
            (uri?.scheme.equals("https", true) || uri?.scheme.equals("http", true)) &&
                !uri?.host.isNullOrBlank() && uri?.rawUserInfo == null
        ) {
            "地址必须是有效 HTTP(S) URL，且不能在 URL 中嵌入账号密码"
        }
        return try {
            networkClient.getText(
                address,
                maxBytes = maxBytes,
                readTimeoutMs = readTimeoutMs,
                accept = "application/vnd.apple.mpegurl, application/xml, text/xml, text/plain, */*",
                // These URLs are explicitly entered by the user. Permit Docker, NAS and LAN
                // endpoints (including private IPv4, IPv6 ULA and link-local addresses).
                // Redirects are followed manually only after each target is URI- and DNS/IP-policy validated.
                accessPolicy = NetworkAccessPolicy.USER_CONFIGURED
            )
        } catch (error: IOException) {
            throw IOException("$failureMessage：${error.message}", error)
        }
    }

    suspend fun setEnabled(id: String, enabled: Boolean) {
        dao.setEnabled(id, enabled, System.currentTimeMillis())
    }

    suspend fun remove(id: String) {
        dao.remove(id)
    }


    /**
     * V4 rows are plaintext. Encrypt them on first read and atomically replace both payload columns.
     * If the Keystore key is unavailable, decryption fails closed and the database row is untouched.
     */
    private suspend fun decodeAndMigrate(row: IptvSourceEntity): IptvSourceEntity {
        if (row.contentEncrypted) {
            return row.copy(
                content = contentCipher.decrypt(row.content, aad(row.id, "playlist")),
                epgContent = row.epgContent?.let { contentCipher.decrypt(it, aad(row.id, "epg")) }
            )
        }
        val encryptedPlaylist = contentCipher.encrypt(row.content, aad(row.id, "playlist"))
        val encryptedEpg = row.epgContent?.let { contentCipher.encrypt(it, aad(row.id, "epg")) }
        val updated = dao.updateEncryptedContent(
            row.id, encryptedPlaylist, encryptedEpg, System.currentTimeMillis()
        )
        if (updated == 1) return row.copy(contentEncrypted = true)

        // Another reader may have completed the same migration. Reload rather than
        // overwriting a newer EPG payload with the stale plaintext row we originally read.
        val latest = dao.getById(row.id)
            ?: throw IllegalStateException("IPTV 数据源已删除，未能完成本地加密迁移")
        check(latest.contentEncrypted) { "IPTV 数据源加密迁移状态发生变化，请重试" }
        return decodeAndMigrate(latest)
    }

    private fun aad(sourceId: String, field: String): String = "hezi-iptv-v1:$sourceId:$field"

    private companion object {
        const val MAX_PLAYLIST_BYTES = 20 * 1024 * 1024
        const val MAX_EPG_BYTES = 50 * 1024 * 1024
    }

    private fun stableId(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
