package app.hezi.player.data.tvbox

/**
 * TVBox remains the source and parsing compatibility layer.
 * Keep TVBox-specific JSON keys and parsing rules inside this package.
 */
interface TvBoxProviderSource {
    suspend fun createEnabled(): List<TvBoxProvider>
}

interface TvBoxProvider {
    val providerId: String
    val displayName: String

    suspend fun loadCategories(): List<TvBoxCategory>
    suspend fun loadCategory(categoryId: String, page: Int = 1): List<TvBoxVod>
    suspend fun search(keyword: String): List<TvBoxVod>
    suspend fun loadDetail(vodId: String): TvBoxVodDetail
    suspend fun loadPlayUrl(flag: String, playId: String): TvBoxPlayResult
}

data class TvBoxCategory(val id: String, val name: String)

data class TvBoxVod(
    val id: String,
    val name: String,
    val poster: String? = null,
    val remarks: String? = null,
    val year: String? = null
)

data class TvBoxVodDetail(
    val id: String,
    val name: String,
    val poster: String? = null,
    val content: String = "",
    val year: String? = null,
    val director: String? = null,
    val actor: String? = null,
    val genre: String? = null,
    val playSources: List<TvBoxPlaySource> = emptyList()
)

data class TvBoxPlaySource(val name: String, val episodes: List<TvBoxEpisode>)

data class TvBoxEpisode(val name: String, val playId: String)

data class TvBoxPlayResult(val url: String, val headers: Map<String, String> = emptyMap())
