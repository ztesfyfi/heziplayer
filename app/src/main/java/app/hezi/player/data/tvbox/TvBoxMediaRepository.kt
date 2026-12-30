package app.hezi.player.data.tvbox

import android.net.Uri
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.model.Episode
import app.hezi.player.domain.model.MediaCategory
import app.hezi.player.domain.model.MediaDetail
import app.hezi.player.domain.model.MediaItem
import app.hezi.player.domain.model.PlaySource
import app.hezi.player.domain.model.PlaybackUrl
import app.hezi.player.domain.repository.MediaRepository
import app.hezi.player.domain.repository.MediaSection
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class TvBoxMediaRepository(
    private val providerFactory: TvBoxProviderFactory,
    private val errorReporter: AppErrorReporter
) : MediaRepository {
    override suspend fun getHomeSections(): List<MediaSection> {
        val providers = providerFactory.createEnabled()
        return providers.flatMap { provider ->
            val categories = runCatching { provider.loadCategories().take(3) }
                .onFailure { report(it, "加载站点分类失败：${provider.displayName}") }
                .getOrDefault(emptyList())
            categories.mapNotNull { category ->
                runCatching {
                    val items = provider.loadCategory(category.id, page = 1).map { it.toDomain(provider.providerId) }
                    if (items.isEmpty()) null else MediaSection(
                        id = "${provider.providerId}:${category.id}",
                        title = "${provider.displayName} · ${category.name}",
                        items = items
                    )
                }.onFailure { report(it, "加载分类内容失败：${provider.displayName} / ${category.name}") }
                    .getOrNull()
            }
        }
    }

    override suspend fun getCategories(): List<MediaCategory> {
        val providers = providerFactory.createEnabled()
        return providers.flatMap { provider ->
            runCatching {
                provider.loadCategories().map { category ->
                    MediaCategory(
                        id = mediaId(provider.providerId, category.id),
                        name = "${provider.displayName} · ${category.name}"
                    )
                }
            }.onFailure { report(it, "读取站点分类失败：${provider.displayName}") }.getOrDefault(emptyList())
        }
    }

    override suspend fun search(keyword: String): List<MediaItem> {
        if (keyword.isBlank()) return emptyList()
        val providers = providerFactory.createEnabled()
        val semaphore = Semaphore(permits = 4)
        val results = coroutineScope {
            providers.map { provider ->
                async {
                    semaphore.withPermit {
                        runCatching { provider.search(keyword).map { it.toDomain(provider.providerId) } }
                            .onFailure { report(it, "站点搜索失败：${provider.displayName}") }
                            .getOrDefault(emptyList())
                    }
                }
            }.awaitAll()
        }.flatten()
        return results.distinctBy { item ->
            "${item.title.trim().lowercase()}|${item.year.trim()}"
        }
    }

    override suspend fun getDetail(itemId: String): MediaDetail? {
        val (providerId, contentId) = decodeMediaId(itemId) ?: return null
        val provider = providerFactory.createEnabled().firstOrNull { it.providerId == providerId } ?: return null
        return runCatching {
            val detail = provider.loadDetail(contentId)
            val media = MediaItem(
                id = mediaId(providerId, detail.id),
                title = detail.name,
                posterUrl = detail.poster,
                overview = detail.content,
                year = detail.year.orEmpty()
            )
            MediaDetail(
                media = media,
                directors = detail.director?.split(',', '、')?.filter(String::isNotBlank).orEmpty(),
                actors = detail.actor?.split(',', '、')?.filter(String::isNotBlank).orEmpty(),
                genres = detail.genre?.split(',', '、')?.filter(String::isNotBlank).orEmpty(),
                playSources = detail.playSources.mapIndexed { sourceIndex, source ->
                    val sourceId = "${providerId}:${Uri.encode(detail.id)}:$sourceIndex"
                    PlaySource(
                        id = sourceId,
                        name = source.name,
                        episodes = source.episodes.mapIndexed { episodeIndex, episode ->
                            Episode(
                                id = episodeId(providerId, detail.id, source.name, episode.playId),
                                title = episode.name,
                                episodeNumber = episodeIndex + 1,
                                playSourceId = sourceId
                            )
                        }
                    )
                }
            )
        }.onFailure { report(it, "读取影片详情失败") }.getOrThrow()
    }

    override suspend fun resolvePlaybackUrl(episodeId: String): PlaybackUrl {
        val parts = episodeId.split(':')
        require(parts.size == 4) { "无效的剧集标识" }
        val providerId = Uri.decode(parts[0])
        val flag = Uri.decode(parts[2])
        val playId = Uri.decode(parts[3])
        val provider = providerFactory.createEnabled().firstOrNull { it.providerId == providerId }
            ?: throw IllegalStateException("播放源已停用或不存在")
        return runCatching {
            provider.loadPlayUrl(flag, playId).let { PlaybackUrl(it.url, it.headers) }
        }.onFailure { report(it, "解析播放地址失败") }.getOrThrow()
    }

    private fun TvBoxVod.toDomain(providerId: String) = MediaItem(
        id = mediaId(providerId, id),
        title = name,
        posterUrl = poster,
        subtitle = remarks.orEmpty(),
        year = year.orEmpty()
    )

    private fun mediaId(providerId: String, contentId: String): String =
        "${Uri.encode(providerId)}:${Uri.encode(contentId)}"

    private fun episodeId(providerId: String, vodId: String, flag: String, playId: String): String =
        listOf(providerId, vodId, flag, playId).joinToString(":") { Uri.encode(it) }

    private fun decodeMediaId(value: String): Pair<String, String>? {
        val separator = value.indexOf(':')
        if (separator <= 0 || separator == value.lastIndex) return null
        return Uri.decode(value.substring(0, separator)) to Uri.decode(value.substring(separator + 1))
    }

    private fun report(error: Throwable, context: String) {
        val category = when (error) {
            is TvBoxNetworkException -> AppErrorCategory.NETWORK
            is TvBoxParseException -> AppErrorCategory.PARSING
            else -> AppErrorCategory.UNKNOWN
        }
        errorReporter.report(category, context + "：" + (error.message ?: "未知错误"), error)
    }
}
