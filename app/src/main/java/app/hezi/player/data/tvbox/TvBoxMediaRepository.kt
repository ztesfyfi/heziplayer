package app.hezi.player.data.tvbox

import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.MediaSourceUnavailableException
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.model.Episode
import app.hezi.player.domain.model.MediaCategory
import app.hezi.player.domain.model.MediaDetail
import app.hezi.player.domain.model.MediaItem
import app.hezi.player.domain.model.MediaKind
import app.hezi.player.domain.model.MediaId
import app.hezi.player.domain.model.EpisodePlaybackId
import app.hezi.player.domain.model.PlaySource
import app.hezi.player.domain.model.PlaybackUrl
import app.hezi.player.domain.repository.MediaRepository
import app.hezi.player.domain.repository.MediaSection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout

class TvBoxMediaRepository(
    private val providerFactory: TvBoxProviderFactory,
    private val errorReporter: AppErrorReporter
) : MediaRepository {
    override suspend fun getHomeSections(): List<MediaSection> {
        val providers = providerFactory.createEnabled()
        if (providers.isEmpty()) return emptyList()

        // Keep slow or unreachable providers from serially blocking the entire home screen.
        // The semaphore bounds concurrent provider work while awaitAll preserves provider order.
        val semaphore = Semaphore(permits = HOME_PROVIDER_CONCURRENCY)
        return coroutineScope {
            providers.map { provider ->
                async {
                    semaphore.withPermit {
                        loadHomeSections(provider)
                    }
                }
            }.awaitAll().flatten()
        }
    }

    private suspend fun loadHomeSections(provider: TvBoxProvider): List<MediaSection> {
        val categories = runCatchingIsolated {
            withTimeout(HOME_CATEGORIES_TIMEOUT_MS) {
                provider.loadCategories().take(HOME_MAX_CATEGORIES_PER_PROVIDER)
            }
        }.onFailure {
            report(it, "加载站点分类失败：${provider.displayName}")
        }.getOrDefault(emptyList())

        return categories.mapNotNull { category ->
            runCatchingIsolated {
                withTimeout(HOME_CATEGORY_TIMEOUT_MS) {
                    val items = provider.loadCategory(category.id, page = 1)
                        .map { it.toDomain(provider.providerId) }
                    if (items.isEmpty()) null else MediaSection(
                        id = "${provider.providerId}:${category.id}",
                        title = "${provider.displayName} · ${category.name}",
                        items = items
                    )
                }
            }.onFailure {
                report(it, "加载分类内容失败：${provider.displayName} / ${category.name}")
            }.getOrNull()
        }
    }

    override suspend fun getCategories(): List<MediaCategory> {
        val providers = providerFactory.createEnabled()
        return providers.flatMap { provider ->
            runCatchingCancellable {
                provider.loadCategories().map { category ->
                    MediaCategory(
                        id = mediaId(provider.providerId, category.id),
                        name = "${provider.displayName} · ${category.name}",
                        kind = classifyTvBoxCategory(category.name)
                    )
                }
            }.onFailure { report(it, "读取站点分类失败：${provider.displayName}") }.getOrDefault(emptyList())
        }
    }

    override suspend fun getCategoryItems(categoryId: String, page: Int): List<MediaItem> {
        val identity = MediaId.parse(categoryId) ?: return emptyList()
        val provider = providerFactory.createEnabled().firstOrNull { it.providerId == identity.providerId }
            ?: return emptyList()
        return try {
            val category = provider.loadCategories().firstOrNull { it.id == identity.contentId } ?: return emptyList()
            val kind = classifyTvBoxCategory(category.name)
            provider.loadCategory(identity.contentId, page.coerceAtLeast(1))
                .map { it.toDomain(provider.providerId, kind) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            report(error, "加载分类内容失败：${provider.displayName}")
            throw error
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
                        runCatchingCancellable { provider.search(keyword).map { it.toDomain(provider.providerId) } }
                            .onFailure { report(it, "站点搜索失败：${provider.displayName}") }
                            .getOrDefault(emptyList())
                    }
                }
            }.awaitAll()
        }.flatten()
        return deduplicateMediaSearchResults(results)
    }

    override suspend fun getDetail(itemId: String): MediaDetail? {
        val mediaId = MediaId.parse(itemId) ?: return null
        val providerId = mediaId.providerId
        val contentId = mediaId.contentId
        val provider = providerFactory.createEnabled().firstOrNull { it.providerId == providerId } ?: return null
        return runCatchingCancellable {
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
                    val sourceId = "${MediaId(providerId, detail.id).encoded}:$sourceIndex"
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
        val parsedId = EpisodePlaybackId.parse(episodeId)
            ?: throw IllegalArgumentException("无效的剧集标识")
        val providerId = parsedId.providerId
        val flag = parsedId.sourceFlag
        val playId = parsedId.playId
        val provider = providerFactory.createEnabled().firstOrNull { it.providerId == providerId }
            ?: throw MediaSourceUnavailableException()
        return runCatchingCancellable {
            provider.loadPlayUrl(flag, playId).let { PlaybackUrl(it.url, it.headers) }
        }.onFailure { report(it, "解析播放地址失败") }.getOrThrow()
    }

    private fun TvBoxVod.toDomain(providerId: String, kind: MediaKind = MediaKind.MOVIE) = MediaItem(
        id = mediaId(providerId, id),
        title = name,
        posterUrl = poster,
        subtitle = remarks.orEmpty(),
        year = year.orEmpty(),
        kind = kind
    )

    private fun mediaId(providerId: String, contentId: String): String =
        MediaId(providerId, contentId).encoded

    private fun episodeId(providerId: String, vodId: String, flag: String, playId: String): String =
        EpisodePlaybackId(providerId, vodId, flag, playId).encoded

    private fun report(error: Throwable, context: String) {
        val category = when (error) {
            is TvBoxNetworkException -> AppErrorCategory.NETWORK
            is TvBoxParseException -> AppErrorCategory.PARSING
            is MediaSourceUnavailableException -> AppErrorCategory.SOURCE_CONFIG
            else -> AppErrorCategory.UNKNOWN
        }
        errorReporter.report(category, context + "：" + (error.message ?: "未知错误"), error)
    }

    private companion object {
        const val HOME_PROVIDER_CONCURRENCY = 3
        const val HOME_MAX_CATEGORIES_PER_PROVIDER = 3
        const val HOME_CATEGORIES_TIMEOUT_MS = 12_000L
        const val HOME_CATEGORY_TIMEOUT_MS = 15_000L
    }
}

private suspend fun <T> runCatchingIsolated(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (error: TimeoutCancellationException) {
        Result.failure(error)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        Result.failure(error)
    }

private suspend fun <T> runCatchingCancellable(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        Result.failure(error)
    }
