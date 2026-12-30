package app.hezi.player.data.tvbox

import android.net.Uri
import app.hezi.player.domain.local.LocalMediaStore
import app.hezi.player.domain.local.SavedTvBoxSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

class TvBoxConfigRepository(
    private val parser: TvBoxJsonConfigParser,
    private val localStore: LocalMediaStore
) {
    fun observeSites(): Flow<List<SavedTvBoxSite>> = localStore.observeTvBoxSites()

    suspend fun importJson(json: String): TvBoxConfigImportResult {
        val result = parser.parse(json)
        val now = System.currentTimeMillis()
        localStore.saveTvBoxSites(result.imported.mapIndexed { index, site ->
            SavedTvBoxSite(
                id = site.id,
                name = site.name,
                baseUrl = site.api,
                apiType = when (site.runtimeKind) {
                    TvBoxRuntimeKind.MACCMS_JSON -> "MACCMS_JSON"
                    TvBoxRuntimeKind.JAVASCRIPT -> "TVBOX_JS"
                    TvBoxRuntimeKind.SPIDER_JAR -> "TVBOX_SPIDER_JAR"
                    TvBoxRuntimeKind.UNSUPPORTED -> "TVBOX_UNSUPPORTED"
                },
                enabled = site.enabled,
                sortOrder = index,
                optionsJson = JSONObject()
                    .put("rawType", site.type)
                    .put("searchable", site.searchable)
                    .put("quickSearch", site.quickSearch)
                    .put("ext", site.ext)
                    .put("jar", site.jar)
                    .put("runtimeKind", site.runtimeKind.name)
                    .put("unsupportedReason", site.unsupportedReason)
                    .toString(),
                updatedAtEpochMs = now
            )
        })
        return result
    }

    suspend fun importFromUrl(address: String): TvBoxConfigImportResult {
        val uri = runCatching { URI(address) }.getOrNull()
        require(
            uri != null &&
                (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
                !uri.host.isNullOrBlank() &&
                uri.rawUserInfo.isNullOrBlank()
        ) { "配置地址必须是有效的 HTTP(S) URL，且不能包含账号密码" }
        val json = withContext(Dispatchers.IO) {
            val connection = (URL(address).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "HeziPlayer/0.1")
                instanceFollowRedirects = false
            }
            try {
                val status = connection.responseCode
                if (status in 300..399) {
                    throw IOException("配置服务器返回重定向（HTTP $status），已拒绝跟随")
                }
                if (status !in 200..299) throw IOException("配置下载失败（HTTP $status）")
                val declaredLength = connection.getHeaderFieldLong("Content-Length", -1L)
                if (declaredLength > MAX_CONFIG_BYTES) {
                    throw IOException("远程配置超过 8 MiB，已拒绝读取")
                }
                connection.inputStream.use { readUtf8Limited(it, MAX_CONFIG_BYTES) }
            } finally {
                connection.disconnect()
            }
        }
        return importJson(json)
    }

    suspend fun exportJson(): String {
        val sites = localStore.observeTvBoxSites().first()
        val array = JSONArray()
        sites.forEach { site ->
            val options = runCatching { JSONObject(site.optionsJson) }.getOrDefault(JSONObject())
            val rawType = options.optInt("rawType", if (site.apiType == "MACCMS_JSON") 1 else 0)
            val row = JSONObject()
                .put("key", site.id)
                .put("name", site.name)
                .put("api", site.baseUrl)
                .put("type", rawType)
                .put("searchable", options.optBoolean("searchable", true))
                .put("quickSearch", options.optBoolean("quickSearch", true))
                .put("enabled", site.enabled)
            options.optString("ext").takeIf(String::isNotBlank)?.let { row.put("ext", it) }
            options.optString("jar").takeIf(String::isNotBlank)?.let { row.put("jar", it) }
            array.put(row)
        }
        return JSONObject().put("sites", array).toString(2)
    }

    suspend fun setEnabled(siteId: String, enabled: Boolean) =
        localStore.setTvBoxSiteEnabled(siteId, enabled)

    suspend fun remove(siteId: String) = localStore.removeTvBoxSite(siteId)

    private companion object {
        const val MAX_CONFIG_BYTES = 8 * 1024 * 1024
    }
}
