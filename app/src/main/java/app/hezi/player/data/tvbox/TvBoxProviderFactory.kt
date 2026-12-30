package app.hezi.player.data.tvbox

import app.hezi.player.domain.local.LocalMediaStore
import org.json.JSONObject

class TvBoxProviderFactory(
    private val localStore: LocalMediaStore
) {
    suspend fun createEnabled(): List<TvBoxProvider> =
        localStore.getEnabledTvBoxSites().mapNotNull { site ->
            when (site.apiType) {
                "MACCMS_JSON" -> {
                    val options = runCatching { JSONObject(site.optionsJson) }.getOrDefault(JSONObject())
                    MacCmsJsonTvBoxProvider(
                        TvBoxSiteConfig(
                            id = site.id,
                            name = site.name,
                            api = site.baseUrl,
                            type = 1,
                            searchable = options.optBoolean("searchable", true),
                            quickSearch = options.optBoolean("quickSearch", true)
                        )
                    )
                }
                else -> null
            }
        }
}
