package app.hezi.player.data.tvbox

enum class TvBoxRuntimeKind {
    MACCMS_JSON,
    JAVASCRIPT,
    SPIDER_JAR,
    UNSUPPORTED
}

data class TvBoxSiteConfig(
    val id: String,
    val name: String,
    val api: String,
    val type: Int = 1,
    val searchable: Boolean = true,
    val quickSearch: Boolean = true,
    val enabled: Boolean = true,
    val runtimeKind: TvBoxRuntimeKind = TvBoxRuntimeKind.MACCMS_JSON,
    val ext: String? = null,
    val jar: String? = null,
    val unsupportedReason: String? = null
)

data class TvBoxConfigImportResult(
    val imported: List<TvBoxSiteConfig>,
    val rejected: List<String>
) {
    val runnableCount: Int get() = imported.count { it.runtimeKind == TvBoxRuntimeKind.MACCMS_JSON }
    val pendingRuntimeCount: Int get() = imported.size - runnableCount
}
