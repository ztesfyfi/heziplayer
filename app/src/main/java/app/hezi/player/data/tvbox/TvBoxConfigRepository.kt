package app.hezi.player.data.tvbox

import android.net.Uri
import app.hezi.player.data.network.NetworkClient
import app.hezi.player.domain.local.LocalMediaStore
import app.hezi.player.domain.local.SavedTvBoxSite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

class TvBoxConfigRepository(
    private val parser: TvBoxJsonConfigParser,
    private val localStore: LocalMediaStore,
    private val networkClient: NetworkClient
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
        val json = networkClient.getText(
            address,
            maxBytes = MAX_CONFIG_BYTES,
            accept = "application/json"
        )
