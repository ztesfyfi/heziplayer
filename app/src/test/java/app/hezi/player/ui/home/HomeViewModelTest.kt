package app.hezi.player.ui.home

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.hezi.player.data.local.HeziDatabase
import app.hezi.player.data.network.NetworkAccessPolicy
import app.hezi.player.data.network.NetworkTextClient
import app.hezi.player.data.network.NetworkTextResponse
import app.hezi.player.data.tvbox.MediaHubSubscriptionRepository
import app.hezi.player.data.tvbox.TvBoxJsonConfigParser
import app.hezi.player.domain.error.AppError
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.model.MediaCategory
import app.hezi.player.domain.model.MediaDetail
import app.hezi.player.domain.model.MediaItem
import app.hezi.player.domain.model.PlaybackUrl
import app.hezi.player.domain.repository.MediaRepository
import app.hezi.player.domain.repository.MediaSection
import app.hezi.player.ui.state.MediaScreenState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeViewModelTest {
    @Test
    fun persistedHomeContentIsPublishedBeforeSubscriptionRefreshCompletes() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, HeziDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val network = DelayedNetworkTextClient()
            val subscriptions = MediaHubSubscriptionRepository(
                database,
                network,
                TvBoxJsonConfigParser()
            )
            subscriptions.addSubscription(
                "Private NAS",
                "http://192.168.1.20:8767/p/private-token.json"
            )
            val media = SequencedMediaRepository()
            val viewModel = HomeViewModel(media, NoopErrorReporter(), subscriptions)

            runCurrent()

            val firstState = viewModel.state.value
            assertTrue(firstState is MediaScreenState.Content)
            assertEquals("persisted-local-site", (firstState as MediaScreenState.Content).value.single().id)
            assertEquals(1, media.homeLoads)
            assertEquals(1, network.requests)

            advanceUntilIdle()

            val finalState = viewModel.state.value
            assertTrue(finalState is MediaScreenState.Content)
            assertEquals("refreshed-site", (finalState as MediaScreenState.Content).value.single().id)
            assertEquals(2, media.homeLoads)
        } finally {
            database.close()
            Dispatchers.resetMain()
        }
    }

    private class SequencedMediaRepository : MediaRepository {
        var homeLoads = 0

        override suspend fun getHomeSections(): List<MediaSection> {
            homeLoads += 1
            val id = if (homeLoads == 1) "persisted-local-site" else "refreshed-site"
            return listOf(MediaSection(id, id, emptyList()))
        }

        override suspend fun getCategories(): List<MediaCategory> = error("Not used")
        override suspend fun getCategoryItems(categoryId: String, page: Int): List<MediaItem> = error("Not used")
        override suspend fun search(keyword: String): List<MediaItem> = error("Not used")
        override suspend fun getDetail(itemId: String): MediaDetail? = error("Not used")
        override suspend fun resolvePlaybackUrl(episodeId: String): PlaybackUrl = error("Not used")
    }

    private class NoopErrorReporter : AppErrorReporter {
        override val errors: SharedFlow<AppError> = MutableSharedFlow()
        override fun report(error: AppError) = Unit
        override fun report(category: AppErrorCategory, message: String, cause: Throwable?) = Unit
    }

    private class DelayedNetworkTextClient : NetworkTextClient {
        var requests = 0

        override suspend fun getTextResponse(
            address: String,
            maxBytes: Int,
            readTimeoutMs: Int?,
            accept: String,
            userAgent: String,
            accessPolicy: NetworkAccessPolicy,
            requestHeaders: Map<String, String>,
            acceptedStatusCodes: Set<Int>
        ): NetworkTextResponse {
            requests += 1
            assertEquals(NetworkAccessPolicy.USER_CONFIGURED, accessPolicy)
            delay(1_000)
            val body = """{"sites":[{"key":"nas","name":"NAS","type":1,"api":"https://nas.example/api.php","searchable":1,"quickSearch":1}]}"""
            return NetworkTextResponse(200, body, "\"etag-1\"", null, "1")
        }
    }
}
