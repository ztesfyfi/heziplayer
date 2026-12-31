package app.hezi.player.ui.home

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.hezi.player.data.local.HeziDatabase
import app.hezi.player.data.local.entity.TvBoxSiteEntity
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.Executor

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeViewModelTest {
    @Test
    fun persistedHomeContentIsPublishedBeforeSubscriptionRefreshCompletes() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directExecutor = Executor { command -> command.run() }
        val database = Room.inMemoryDatabaseBuilder(context, HeziDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .build()
        try {
            database.tvBoxSiteDao().upsert(
                TvBoxSiteEntity(
                    id = "manual-local-site",
                    name = "Manual local site",
                    baseUrl = "http://192.168.1.30:8080/api.php",
                    apiType = "MACCMS_JSON",
                    enabled = true,
                    sortOrder = 0,
                    subscriptionId = null,
                    optionsJson = "{}",
                    updatedAtEpochMs = 1L
                )
            )
            val network = GatedNetworkTextClient()
            val subscriptions = MediaHubSubscriptionRepository(
                database,
                network,
                TvBoxJsonConfigParser()
            )
            subscriptions.addSubscription(
                "Private NAS",
                "http://192.168.1.20:8767/p/private-token.json"
            )
            val media = RoomBackedMediaRepository(database)
            val viewModel = HomeViewModel(media, NoopErrorReporter(), subscriptions)

            val firstState = withTimeout(5_000) {
                viewModel.state.first { it is MediaScreenState.Content }
            }
            withTimeout(5_000) { network.requestStarted.await() }
            assertTrue("Expected local Room content before subscription response; state=$firstState", firstState is MediaScreenState.Content)
            assertTrue("Expected subscription request to be held before response", network.requestStarted.isCompleted)
            assertEquals("Only the persisted manual site should be visible initially", listOf("manual-local-site"), (firstState as MediaScreenState.Content).value.map { it.id })
            assertEquals("Home should load Room content once before network refresh", 1, media.homeLoads)
            assertEquals("Exactly one subscription request should be in flight", 1, network.requests)

            network.releaseResponse()
            advanceUntilIdle()

            val finalState = viewModel.state.value
            assertTrue(finalState is MediaScreenState.Content)
            assertEquals("The original first emission must remain the local-only snapshot", setOf("manual-local-site"), (firstState as MediaScreenState.Content).value.map { it.id }.toSet())
            assertEquals(2, (finalState as MediaScreenState.Content).value.size)
            assertTrue((finalState as MediaScreenState.Content).value.any { it.id != "manual-local-site" })
            assertEquals(2, media.homeLoads)
        } finally {
            database.close()
            Dispatchers.resetMain()
        }
    }

    private class RoomBackedMediaRepository(
        private val database: HeziDatabase
    ) : MediaRepository {
        var homeLoads = 0

        override suspend fun getHomeSections(): List<MediaSection> {
            homeLoads += 1
            return database.tvBoxSiteDao().getEnabled().map { site ->
                MediaSection(site.id, site.name, emptyList())
            }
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

    private class GatedNetworkTextClient : NetworkTextClient {
        var requests = 0
        val requestStarted = CompletableDeferred<Unit>()
        private val responseGate = CompletableDeferred<Unit>()

        fun releaseResponse() {
            responseGate.complete(Unit)
        }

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
            requestStarted.complete(Unit)
            responseGate.await()
            val body = """{"sites":[{"key":"nas","name":"NAS","type":1,"api":"https://nas.example/api.php","searchable":1,"quickSearch":1}]}"""
            return NetworkTextResponse(200, body, "\"etag-1\"", null, "1")
        }
    }
}
