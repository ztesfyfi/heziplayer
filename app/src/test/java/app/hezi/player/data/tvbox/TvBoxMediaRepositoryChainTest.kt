package app.hezi.player.data.tvbox

import app.hezi.player.domain.error.AppError
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.error.MediaSourceUnavailableException
import app.hezi.player.domain.model.EpisodePlaybackId
import app.hezi.player.domain.model.MediaId
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Test

class TvBoxMediaRepositoryChainTest {
    @Test
    fun detailEpisodeIdentityResolvesBackToTheSameProviderAndPlayEntry() = runTest {
        val provider = FakeTvBoxProvider()
        val source = FakeProviderSource(listOf(provider))
        val repository = TvBoxMediaRepository(source, NoopErrorReporter())
        val requestedMediaId = MediaId("site:one", "vod/42").encoded

        val detail = repository.getDetail(requestedMediaId)

        assertNotNull(detail)
        val episode = detail!!.playSources.single().episodes.single()
        val identity = EpisodePlaybackId.parse(episode.id)
        assertEquals("site:one", identity?.providerId)
        assertEquals("vod/42", identity?.vodId)
        assertEquals("蓝光:主线路", identity?.sourceFlag)
        assertEquals("https://cdn.example/video/master.m3u8?token=a:b", identity?.playId)

        val playback = repository.resolvePlaybackUrl(episode.id)

        assertEquals("https://cdn.example/video/master.m3u8?token=a:b", playback.url)
        assertEquals(mapOf("Referer" to "https://site.example/"), playback.headers)
        assertEquals("蓝光:主线路", provider.resolvedFlag)
        assertEquals("https://cdn.example/video/master.m3u8?token=a:b", provider.resolvedPlayId)
    }

    @Test
    fun playbackFailsClearlyWhenTheOwningProviderIsNoLongerEnabled() = runTest {
        val source = FakeProviderSource(emptyList())
        val repository = TvBoxMediaRepository(source, NoopErrorReporter())
        val episodeId = EpisodePlaybackId(
            providerId = "removed-site",
            vodId = "vod-1",
            sourceFlag = "line",
            playId = "episode-1"
        ).encoded

        assertThrows(MediaSourceUnavailableException::class.java) {
            kotlinx.coroutines.runBlocking { repository.resolvePlaybackUrl(episodeId) }
        }
    }

    private class FakeProviderSource(
        private val providers: List<TvBoxProvider>
    ) : TvBoxProviderSource {
        override suspend fun createEnabled(): List<TvBoxProvider> = providers
    }

    private class FakeTvBoxProvider : TvBoxProvider {
        override val providerId = "site:one"
        override val displayName = "Test site"
        var resolvedFlag: String? = null
        var resolvedPlayId: String? = null

        override suspend fun loadCategories() = emptyList<TvBoxCategory>()
        override suspend fun loadCategory(categoryId: String, page: Int) = emptyList<TvBoxVod>()
        override suspend fun search(keyword: String) = emptyList<TvBoxVod>()

        override suspend fun loadDetail(vodId: String) = TvBoxVodDetail(
            id = vodId,
            name = "测试影片",
            playSources = listOf(
                TvBoxPlaySource(
                    name = "蓝光:主线路",
                    episodes = listOf(
                        TvBoxEpisode("第 1 集", "https://cdn.example/video/master.m3u8?token=a:b")
                    )
                )
            )
        )

        override suspend fun loadPlayUrl(flag: String, playId: String): TvBoxPlayResult {
            resolvedFlag = flag
            resolvedPlayId = playId
            return TvBoxPlayResult(
                url = playId,
                headers = mapOf("Referer" to "https://site.example/")
            )
        }
    }

    private class NoopErrorReporter : AppErrorReporter {
        override val errors: SharedFlow<AppError> = MutableSharedFlow()
        override fun report(error: AppError) = Unit
        override fun report(category: AppErrorCategory, message: String, cause: Throwable?) = Unit
    }
}
