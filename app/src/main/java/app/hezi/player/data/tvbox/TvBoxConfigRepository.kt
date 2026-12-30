package app.hezi.player.data.tvbox

import app.hezi.player.data.network.NetworkClient
import app.hezi.player.data.network.NetworkAccessPolicy
import app.hezi.player.domain.local.LocalMediaStore
import app.hezi.player.domain.local.SavedTvBoxSite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

class TvBoxConfigRepository(
    private val parser: TvBoxJsonConfigParser,
    private val localStore: LocalMediaStore,
    private val networkClient: NetworkClient
) {
    fun observeSites(): Flow<List<SavedTvBoxSite>> = localStore.observeTvBoxSites()

    /** Parse and validate without changing the local site pool. */
    fun previewJson(json: String): TvBoxConfigImportResult {
        val result = parser.parse(json)
        require(result.runnableCount > 0) {
            "配置中没有可用的 type=1 JSON API 站点；本次未修改现有配置"
        }
        return result
    }

    /**
     * Import is append-only. Existing sites are never removed or overwritten by another
     * JSON document. Identical (id, API) entries are skipped; conflicting IDs are namespaced.
     * A later subscription implementation will replace only the site set owned by that
     * subscription, never the global pool.
     */
    suspend fun importJson(json: String): TvBoxConfigImportResult {
        val result = previewJson(json)
        val existing = localStore.observeTvBoxSites().first()
        val existingById = existing.associateBy { it.id }.toMutableMap()
        val now = System.currentTimeMillis()
        val additions = result.imported.mapNotNull { site ->
            val sameId = existingById[site.id]
            if (sameId != null && sameId.baseUrl == site.api) return@mapNotNull null

            val targetId = if (sameId == null) site.id else namespacedId(site.id, site.api)
            if (existingById[targetId]?.baseUrl == site.api) return@mapNotNull null
            require(existingById[targetId] == null) {
                "站点标识冲突且无法安全合并：${site.name}；本次未修改现有配置"
            }
            val saved = SavedTvBoxSite(
                id = targetId,
                name = site.name,
                baseUrl = site.api,
                apiType = when (site.runtimeKind) {
                    TvBoxRuntimeKind.MACCMS_JSON -> "MACCMS_JSON"
                    TvBoxRuntimeKind.JAVASCRIPT -> "TVBOX_JS"
                    TvBoxRuntimeKind.SPIDER_JAR -> "TVBOX_SPIDER_JAR"
                    TvBoxRuntimeKind.UNSUPPORTED -> "TVBOX_UNSUPPORTED"
                },
                enabled = site.enabled,
                sortOrder = existing.size + additionsCount(existingById, existing.size),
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
            existingById[targetId] = saved
            saved
        }
        // One DAO upsert batch; no pre-existing site is deleted.
        if (additions.isNotEmpty()) localStore.saveTvBoxSites(additions)
        return result
    }

    private fun additionsCount(existing: Map<String, SavedTvBoxSite>, initialSize: Int): Int =
        (existing.size - initialSize).coerceAtLeast(0)

    private fun namespacedId(originalId: String, api: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(api.toByteArray())
            .take(6)
            .joinToString("") { "%02x".format(it) }
        return "$originalId-$digest"
    }

    suspend fun importFromUrl(address: String): TvBoxConfigImportResult {
        val uri = runCatching { URI(address) }.getOrNull()
        require(
            uri != null &&
                (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
                !uri.host.isNullOrBlank() &&
                uri.rawUserInfo.isNullOrBlank()
        ) { "配置地址必须是有效的 HTTP(S) URL，且不能包含账号密码" }
        val json = networkClient.getText(address, maxBytes = MAX_CONFIG_BYTES, accept = "application/json", accessPolicy = NetworkAccessPolicy.USER_CONFIGURED)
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
