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
                apiType = "MACCMS_JSON",
                enabled = site.enabled,
                sortOrder = index,
                optionsJson = JSONObject()
                    .put("searchable", site.searchable)
                    .put("quickSearch", site.quickSearch)
                    .toString(),
                updatedAtEpochMs = now
            )
        })
        return result
    }

    suspend fun importFromUrl(address: String): TvBoxConfigImportResult {
        val uri = Uri.parse(address)
        require(
            (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
                !uri.host.isNullOrBlank() && uri.userInfo.isNullOrBlank()
        ) { "配置地址必须是有效的 HTTP(S) URL" }
        val json = withContext(Dispatchers.IO) {
            val connection = (URL(address).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "HeziPlayer/0.1")
            }
            try {
                val status = connection.responseCode
                if (status !in 200..299) throw IOException("配置下载失败（HTTP $status）")
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
        return importJson(json)
    }

    suspend fun exportJson(): String {
        val sites = localStore.observeTvBoxSites().first()
        val array = JSONArray()
        sites.filter { it.apiType == "MACCMS_JSON" }.forEach { site ->
            val options = runCatching { JSONObject(site.optionsJson) }.getOrDefault(JSONObject())
            array.put(
                JSONObject()
                    .put("key", site.id)
                    .put("name", site.name)
                    .put("api", site.baseUrl)
                    .put("type", 1)
                    .put("searchable", options.optBoolean("searchable", true))
                    .put("quickSearch", options.optBoolean("quickSearch", true))
                    .put("enabled", site.enabled)
            )
        }
        return JSONObject().put("sites", array).toString(2)
    }

    suspend fun setEnabled(siteId: String, enabled: Boolean) =
        localStore.setTvBoxSiteEnabled(siteId, enabled)

    suspend fun remove(siteId: String) = localStore.removeTvBoxSite(siteId)
}
