package app.hezi.player.data.tvbox

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.hezi.player.data.local.HeziDatabase
import app.hezi.player.data.local.entity.TvBoxSiteEntity
import app.hezi.player.data.network.NetworkAccessPolicy
import app.hezi.player.data.network.NetworkTextClient
import app.hezi.player.data.network.NetworkTextResponse
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class MediaHubSubscriptionRepositoryTest {
    private lateinit var database: HeziDatabase
    private lateinit var http: FakeNetworkTextClient
    private lateinit var repository: MediaHubSubscriptionRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, HeziDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        http = FakeNetworkTextClient()
        repository = MediaHubSubscriptionRepository(database, http, TvBoxJsonConfigParser())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun successfulRefreshReplacesOnlyOwnedSitesAndStoresSnapshot() = runBlocking {
        val subscription = repository.addSubscription(
            "NAS MediaHub",
            "http://192.168.1.20:8765/p/private-token.json"
        )
        database.tvBoxSiteDao().upsertAll(
            listOf(
                standaloneSite("manual", null),
                standaloneSite("other-subscription", "subscription-other")
            )
        )
        http.response = NetworkTextResponse(
            statusCode = 200,
            body = payload("new-a", "new-b"),
            etag = "\"v1\"",
            lastModified = null,
            publishVersion = "12"
        )

        val result = repository.refresh(subscription.id)

        assertEquals(SubscriptionRefreshResult.Updated(2, "12"), result)
        val allSites = database.tvBoxSiteDao().observeAll().first()
        assertTrue(allSites.any { it.id == "manual" && it.subscriptionId == null })
        assertTrue(allSites.any { it.id == "other-subscription" && it.subscriptionId == "subscription-other" })
        val owned = allSites.filter { it.subscriptionId == subscription.id }
        assertEquals(setOf("new-a", "new-b"), owned.map { it.name }.toSet())
        val snapshot = database.configSnapshotDao().getLatest(subscription.id)
        assertNotNull(snapshot)
        assertEquals(2, snapshot?.sourceCount)
        assertEquals("\"v1\"", database.configSubscriptionDao().getById(subscription.id)?.etag)
    }

    @Test
    fun notModifiedSendsConditionalHeaderAndKeepsSnapshotAndSites() = runBlocking {
        val subscription = repository.addSubscription(
            "MediaHub",
            "https://mediahub.example/p/token.json"
        )
        http.response = NetworkTextResponse(200, payload("cached"), "\"etag-1\"", null, "1")
        assertTrue(repository.refresh(subscription.id) is SubscriptionRefreshResult.Updated)
        val originalSites = database.tvBoxSiteDao().getForSubscription(subscription.id)
        val originalSnapshot = database.configSnapshotDao().getLatest(subscription.id)
        http.response = NetworkTextResponse(304, null, "\"etag-1\"", null, "1")

        val result = repository.refresh(subscription.id)

        assertEquals(SubscriptionRefreshResult.NotModified, result)
        assertEquals("\"etag-1\"", http.lastHeaders["If-None-Match"])
        assertEquals(originalSites, database.tvBoxSiteDao().getForSubscription(subscription.id))
        assertEquals(originalSnapshot?.id, database.configSnapshotDao().getLatest(subscription.id)?.id)
    }

    @Test
    fun invalidRefreshNeverDeletesLastGoodSitesOrSnapshot() = runBlocking {
        val subscription = repository.addSubscription(
            "MediaHub",
            "https://mediahub.example/p/token.json"
        )
        http.response = NetworkTextResponse(200, payload("last-good"), "\"etag-1\"", null, "1")
        assertTrue(repository.refresh(subscription.id) is SubscriptionRefreshResult.Updated)
        val originalSites = database.tvBoxSiteDao().getForSubscription(subscription.id)
        val originalSnapshot = database.configSnapshotDao().getLatest(subscription.id)
        http.response = NetworkTextResponse(200, """{"sites":[]}""", "\"etag-2\"", null, "2")

        val result = repository.refresh(subscription.id)

        assertTrue(result is SubscriptionRefreshResult.Failed)
        assertEquals(originalSites, database.tvBoxSiteDao().getForSubscription(subscription.id))
        assertEquals(originalSnapshot?.id, database.configSnapshotDao().getLatest(subscription.id)?.id)
        assertFalse(database.configSubscriptionDao().getById(subscription.id)?.lastError.isNullOrBlank())
    }

    @Test
    fun refreshEnabledRunsWithBoundedConcurrency() = runBlocking {
        repository = MediaHubSubscriptionRepository(
            database, http, TvBoxJsonConfigParser(),
            maxConcurrentRefreshes = 2,
            refreshTimeoutMs = 2_000
        )
        repeat(4) { index ->
            repository.addSubscription("Source $index", "http://192.168.1.${20 + index}:8080/p/$index.json")
        }
        http.response = NetworkTextResponse(200, payload("concurrent"), null, null, null)
        http.delayMs = 80

        val results = repository.refreshEnabled()

        assertEquals(4, results.size)
        assertTrue(results.values.all { it is SubscriptionRefreshResult.Updated })
        assertEquals(2, http.maxObservedConcurrency.get())
    }

    @Test
    fun timedOutRefreshKeepsLastGoodSitesAndRecordsError() = runBlocking {
        val subscription = repository.addSubscription(
            "Slow NAS",
            "http://192.168.1.30:8080/p/slow.json"
        )
        http.response = NetworkTextResponse(200, payload("last-good"), "\"etag-1\"", null, "1")
        assertTrue(repository.refresh(subscription.id) is SubscriptionRefreshResult.Updated)
        val lastGoodSites = database.tvBoxSiteDao().getForSubscription(subscription.id)

        repository = MediaHubSubscriptionRepository(
            database, http, TvBoxJsonConfigParser(),
            maxConcurrentRefreshes = 1,
            refreshTimeoutMs = 25
        )
        http.delayMs = 200

        val result = repository.refreshEnabled()[subscription.id]

        assertTrue(result is SubscriptionRefreshResult.Failed)
        assertEquals(lastGoodSites, database.tvBoxSiteDao().getForSubscription(subscription.id))
        assertEquals("timeout", database.configSubscriptionDao().getById(subscription.id)?.lastError)
    }

    @Test
    fun removingSubscriptionDeletesOnlyItsSitesAndSnapshots() = runBlocking {
        val first = repository.addSubscription("First", "https://one.example/p/a.json")
        val second = repository.addSubscription("Second", "https://two.example/p/b.json")
        http.response = NetworkTextResponse(200, payload("first-site"), null, null, "1")
        assertTrue(repository.refresh(first.id) is SubscriptionRefreshResult.Updated)
        http.response = NetworkTextResponse(200, payload("second-site"), null, null, "2")
        assertTrue(repository.refresh(second.id) is SubscriptionRefreshResult.Updated)

        repository.removeSubscription(first.id)

        assertTrue(database.tvBoxSiteDao().getForSubscription(first.id).isEmpty())
        assertTrue(database.configSnapshotDao().getLatest(first.id) == null)
        assertEquals(1, database.tvBoxSiteDao().getForSubscription(second.id).size)
        assertNotNull(database.configSubscriptionDao().getById(second.id))
    }

    @Test
    fun restoreLatestSnapshotRebuildsOnlyOwnedSitesAndPreservesManualSites() = runBlocking {
        val subscription = repository.addSubscription(
            "Snapshot recovery",
            "http://192.168.1.40:8767/p/private-token.json"
        )
        database.tvBoxSiteDao().upsert(standaloneSite("manual-site", null))
        http.response = NetworkTextResponse(
            200,
            payload("snapshot-site"),
            "\"snapshot-etag\"",
            null,
            "snapshot-v1"
        )
        assertTrue(repository.refresh(subscription.id) is SubscriptionRefreshResult.Updated)
        val savedSnapshot = database.configSnapshotDao().getLatest(subscription.id)
        assertNotNull(savedSnapshot)

        // Simulate missing derived site rows while retaining the subscription's last-good snapshot.
        database.tvBoxSiteDao().removeForSubscription(subscription.id)

        assertTrue(repository.restoreLatestSnapshot(subscription.id))

        val allSites = database.tvBoxSiteDao().observeAll().first()
        assertTrue(allSites.any { it.id == "manual-site" && it.subscriptionId == null })
        val restored = database.tvBoxSiteDao().getForSubscription(subscription.id)
        assertEquals(listOf("snapshot-site"), restored.map { it.name })
        assertEquals(savedSnapshot?.id, database.configSnapshotDao().getLatest(subscription.id)?.id)
    }

    private fun payload(vararg keys: String): String =
        keys.joinToString(prefix = """{"sites":[""", separator = ",", postfix = """]}""") { key ->
            """{"key":"$key","name":"$key","type":1,"api":"https://$key.example/api.php","searchable":1,"quickSearch":1}"""
        }

    private fun standaloneSite(id: String, subscriptionId: String?) = TvBoxSiteEntity(
        id = id,
        name = id,
        baseUrl = "https://$id.example/api.php",
        apiType = "MACCMS_JSON",
        enabled = true,
        sortOrder = 0,
        subscriptionId = subscriptionId,
        optionsJson = "{}",
        updatedAtEpochMs = 1L
    )

    private class FakeNetworkTextClient : NetworkTextClient {
        var response = NetworkTextResponse(200, """{"sites":[]}""", null, null, null)
        var lastHeaders: Map<String, String> = emptyMap()
        var delayMs: Long = 0
        val activeRequests = AtomicInteger(0)
        val maxObservedConcurrency = AtomicInteger(0)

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
            lastHeaders = requestHeaders
            assertEquals(NetworkAccessPolicy.USER_CONFIGURED, accessPolicy)
            assertTrue(200 in acceptedStatusCodes)
            assertTrue(304 in acceptedStatusCodes)
            val active = activeRequests.incrementAndGet()
            maxObservedConcurrency.updateAndGet { previous -> maxOf(previous, active) }
            try {
                if (delayMs > 0) delay(delayMs)
                return response
            } finally {
                activeRequests.decrementAndGet()
            }
        }
    }
}
