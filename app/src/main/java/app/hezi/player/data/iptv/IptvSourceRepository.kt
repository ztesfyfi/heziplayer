package app.hezi.player.data.iptv

import android.net.Uri
import app.hezi.player.data.local.dao.IptvSourceDao
import app.hezi.player.data.local.entity.IptvSourceEntity
import app.hezi.player.domain.model.IptvGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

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
    private val epgParser: XmlTvEpgParser
) {
    fun observeSources(): Flow<List<IptvSourceSummary>> = dao.observeAll().map { rows ->
        // Playlist parsing can be expensive for large IPTV lists; never do it on the UI thread.
        withContext(Dispatchers.Default) {
            rows.map { row ->
                val format = IptvFormat.valueOf(row.format)
                val groups = runCatching { parser.parse(row.content, format) }.getOrDefault(emptyList())
                IptvSourceSummary(row.id, row.name, format, row.enabled, groups.size, groups.sumOf { it.channels.size }, row.epgContent != null)
            }
        }
    }

    suspend fun importPlaylist(name: String, format: IptvFormat, content: String): IptvSourceSummary {
        val groups = withContext(Dispatchers.Default) { parser.parse(content, format) }
        val safeName = name.trim().ifBlank { "IPTV 播放列表" }
        val id = stableId(safeName + "|" + format.name + "|" + content)
        dao.upsert(
            IptvSourceEntity(
                id = id, name = safeName, format = format.name, content = content,
                enabled = true, sortOrder = dao.getAll().size,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
        return IptvSourceSummary(id, safeName, format, true, groups.size, groups.sumOf { it.channels.size })
    }

    suspend fun importFromHttpsUrl(name: String, address: String, format: IptvFormat): IptvSourceSummary {
        val content = fetchHttpsText(address, "下载 IPTV 播放列表失败", 20_000)
        return importPlaylist(name, format, content)
    }

    suspend fun loadGroups(sourceId: String): List<IptvGroup> {
        val row = dao.getById(sourceId) ?: throw IllegalArgumentException("找不到 IPTV 数据源")
        check(row.enabled) { "该 IPTV 数据源已停用" }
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
        require(server.scheme.equals("https", true) && !server.host.isNullOrBlank() && server.userInfo.isNullOrBlank()) {
            "Xtream Codes 服务端必须是有效 HTTPS 地址，且不能在 URL 中嵌入账号密码"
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
        val playlist = fetchHttpsText(playlistUrl, "下载 Xtream Codes 播放列表失败", 30_000)
        // Credentials are used only for this HTTPS request and are never persisted.
        return importPlaylist(name, IptvFormat.M3U, playlist)
    }

    suspend fun importEpgFromHttpsUrl(sourceId: String, address: String): EpgGuide {
        val content = fetchHttpsText(address, "下载 XMLTV 节目单失败", 30_000, MAX_EPG_BYTES)
        return persistEpgContent(sourceId, content)
    }

    internal suspend fun persistEpgContent(sourceId: String, content: String): EpgGuide {
        val guide = withContext(Dispatchers.Default) { epgParser.parse(content) }
        require(guide.programmes.isNotEmpty()) { "XMLTV 文件中没有有效节目数据" }
        val updatedRows = dao.updateEpg(sourceId, content, System.currentTimeMillis())
        check(updatedRows == 1) { "IPTV 数据源已删除，未能保存 EPG 节目单" }
        return guide
    }

    suspend fun loadEpg(sourceId: String): EpgGuide {
        val row = dao.getById(sourceId) ?: throw IllegalArgumentException("找不到 IPTV 数据源")
        val content = row.epgContent?.takeIf(String::isNotBlank) ?: return EpgGuide(emptyMap(), emptyMap())
        return withContext(Dispatchers.Default) { epgParser.parse(content) }
    }

    private suspend fun fetchHttpsText(
        address: String,
        failureMessage: String,
        readTimeoutMs: Int,
        maxBytes: Int = MAX_PLAYLIST_BYTES
    ): String {
        val uri = runCatching { URI(address) }.getOrNull()
        require(uri?.scheme.equals("https", true) && !uri?.host.isNullOrBlank() && uri?.rawUserInfo == null) {
            "远程地址仅接受有效 HTTPS URL，且不能在 URL 中嵌入账号密码"
        }
        return withContext(Dispatchers.IO) {
            val connection = URL(address).openConnection() as? HttpsURLConnection
                ?: throw IOException("远程地址不是 HTTPS 连接")
            connection.connectTimeout = 10_000
            connection.readTimeout = readTimeoutMs
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "HeziPlayer/0.1")
            try {
                val status = connection.responseCode
                if (status !in 200..299) {
                    throw IOException("$failureMessage：HTTP $status（不跟随重定向以保护账号凭据）")
                }
                val declaredLength = connection.contentLengthLong
                if (declaredLength > maxBytes) {
                    throw IOException("$failureMessage：文件超过 ${maxBytes / (1024 * 1024)} MB 限制")
                }
                connection.inputStream.use { input ->
                    val output = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
                    val buffer = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > maxBytes) {
                            throw IOException("$failureMessage：文件超过 ${maxBytes / (1024 * 1024)} MB 限制")
                        }
                        output.write(buffer, 0, count)
                    }
                    output.toString(Charsets.UTF_8.name())
                }
            } catch (error: IOException) {
                throw IOException("$failureMessage：${error.message}", error)
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun setEnabled(id: String, enabled: Boolean) {
        dao.setEnabled(id, enabled, System.currentTimeMillis())
    }

    suspend fun remove(id: String) {
        dao.remove(id)
    }

    private companion object {
        const val MAX_PLAYLIST_BYTES = 20 * 1024 * 1024
        const val MAX_EPG_BYTES = 50 * 1024 * 1024
    }

    private fun stableId(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
