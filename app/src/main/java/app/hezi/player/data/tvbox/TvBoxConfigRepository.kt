package app.hezi.player.data.tvbox

import app.hezi.player.domain.local.LocalMediaStore
import app.hezi.player.domain.local.SavedTvBoxSite
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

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
                enabled = true,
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

    suspend fun setEnabled(siteId: String, enabled: Boolean) =
        localStore.setTvBoxSiteEnabled(siteId, enabled)

    suspend fun remove(siteId: String) = localStore.removeTvBoxSite(siteId)
}
