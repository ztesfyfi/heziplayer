package app.hezi.player.data.tvbox

data class TvBoxSiteConfig(
    val id: String,
    val name: String,
    val api: String,
    val type: Int = 1,
    val searchable: Boolean = true,
    val quickSearch: Boolean = true,
    val enabled: Boolean = true
)

data class TvBoxConfigImportResult(
    val imported: List<TvBoxSiteConfig>,
    val rejected: List<String>
)
