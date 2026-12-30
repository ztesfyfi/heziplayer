package app.hezi.player.data.iptv

import android.net.Uri
import app.hezi.player.data.local.dao.IptvSourceDao
import app.hezi.player.data.local.entity.IptvSourceEntity
import app.hezi.player.domain.model.IptvGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URI
import java.net.URL
import java.security.MessageDigest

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
        rows.map { row ->
            val format = IptvFormat.valueOf(row.format)
            val groups = runCatching { parser.parse(row.content, format) }.getOrDefault(emptyList())
            IptvSourceSummary(row.id, row.name, format, row.enabled, groups.size, groups.sumOf { it.channels.size }, row.epgContent != null)
        }
    }

    suspend fun importPlaylist(name: String, format: IptvFormat, content: String): IptvSourceSummary {
        val groups = parser.parse(content, format)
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
        val uri = runCatching { URI(address) }.getOrNull()
        require(uri?.scheme.equals("https", true) && !uri?.host.isNullOrBlank() && uri?.rawUserInfo == null) {
            "远程 IPTV 配置仅接受有效 HTTPS 地址；HTTP 播放列表请下载后从文件导入。"
        }
        val content = withContext(Dispatchers.IO) {
            val connection = URL(address).openConnection().apply {
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "HeziPlayer/0.1")
            }
            try {
                connection.getInputStream().bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (error: IOException) {
                throw IOException("下载 IPTV 播放列表失败：" + error.message, error)
            } finally {
                (connection as? java.net.HttpURLConnection)?.disconnect()
            }
        }
        return importPlaylist(name, format, content)
    }

    suspend fun loadGroups(sourceId: String): List<IptvGroup> {
        val row = dao.getById(sourceId) ?: throw IllegalArgumentException("找不到 IPTV 数据源")
        check(row.enabled) { "该 IPTV 数据源已停用" }
        return parser.parse(row.content, IptvFormat.valueOf(row.format))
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
        val playlist = fetchHttpsText(playlistUrl)
        // Credentials are used only for this download and are never persisted.
        return importPlaylist(name, IptvFormat.M3U, playlist)
    }

    suspend fun importEpgFromHttpsUrl(sourceId: String, address: String): EpgGuide {
        val content = fetchHttpsText(address)
        val guide = epgParser.parse(content)
        require(guide.programmes.isNotEmpty()) { "XMLTV 文件中没有有效节目数据" }
        dao.updateEpg(sourceId, content, System.currentTimeMillis())
        return guide
    }

    suspend fun loadEpg(sourceId: String): EpgGuide {
        val row = dao.getById(sourceId) ?: throw IllegalArgumentException("找不到 IPTV 数据源")
        val content = row.epgContent?.takeIf(String::isNotBlank) ?: return EpgGuide(emptyMap(), emptyMap())
        return epgParser.parse(content)
    }

    private suspend fun fetchHttpsText(address: String): String {
        val uri = runCatching { URI(address) }.getOrNull()
        require(uri?.scheme.equals("https", true) && !uri?.host.isNullOrBlank() && uri?.rawUserInfo == null) {
            "EPG 远程地址仅接受有效 HTTPS URL"
        }
        return withContext(Dispatchers.IO) {
            val connection = URL(address).openConnection().apply {
                connectTimeout = 10_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "HeziPlayer/0.1")
            }
            try {
                connection.getInputStream().bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (error: IOException) {
                throw IOException("下载 XMLTV 节目单失败：" + error.message, error)
            } finally {
                (connection as? java.net.HttpURLConnection)?.disconnect()
            }
        }
    }
    suspend fun setEnabled(id: String, enabled: Boolean) {
        dao.setEnabled(id, enabled, System.currentTimeMillis())
    }

    suspend fun remove(id: String) {
        dao.remove(id)
    }

    private fun stableId(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
