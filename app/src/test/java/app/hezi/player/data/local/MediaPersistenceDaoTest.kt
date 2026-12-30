package app.hezi.player.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.hezi.player.data.local.entity.IptvSourceEntity
import app.hezi.player.data.local.entity.TvBoxSiteEntity
import app.hezi.player.data.local.entity.WatchProgressEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MediaPersistenceDaoTest {
    private lateinit var database: HeziDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, HeziDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun tvBoxSitesPersistEnableStateAndStableOrdering() = runBlocking {
        val dao = database.tvBoxSiteDao()
        dao.upsertAll(
            listOf(
                TvBoxSiteEntity(id = "b", name = "Beta", baseUrl = "https://b.example/api.php", apiType = "MACCMS_JSON", enabled = true, sortOrder = 2, optionsJson = "{}", updatedAtEpochMs = 10),
                TvBoxSiteEntity(id = "a", name = "Alpha", baseUrl = "https://a.example/api.php", apiType = "MACCMS_JSON", enabled = true, sortOrder = 1, optionsJson = "{}", updatedAtEpochMs = 10),
                TvBoxSiteEntity(id = "c", name = "Disabled", baseUrl = "https://c.example/api.php", apiType = "MACCMS_JSON", enabled = false, sortOrder = 0, optionsJson = "{}", updatedAtEpochMs = 10)
            )
        )

        assertEquals(listOf("c", "a", "b"), dao.observeAll().first().map { it.id })
        assertEquals(listOf("a", "b"), dao.getEnabled().map { it.id })

        dao.setEnabled("b", false, 20)
        assertEquals(listOf("a"), dao.getEnabled().map { it.id })
        assertFalse(dao.observeAll().first().first { it.id == "b" }.enabled)
    }

    @Test
    fun iptvSourcesPersistEpgAndCanBeDisabledAndRemoved() = runBlocking {
        val dao = database.iptvSourceDao()
        dao.upsert(IptvSourceEntity("iptv-1", "Living Room", "M3U", "#EXTM3U", true, 0, 10))

        assertNotNull(dao.getById("iptv-1"))
        assertEquals(1, dao.updateEpg("iptv-1", "<tv/>", 30))
        val withEpg = dao.getById("iptv-1")
        assertEquals("<tv/>", withEpg?.epgContent)
        assertEquals(30L, withEpg?.epgUpdatedAtEpochMs)

        dao.setEnabled("iptv-1", false, 40)
        assertFalse(dao.getById("iptv-1")!!.enabled)
        dao.remove("iptv-1")
        assertNull(dao.getById("iptv-1"))
    }

    @Test
    fun watchProgressSeparatesContinueWatchingFromHistory() = runBlocking {
        val dao = database.watchProgressDao()
        dao.upsert(
            WatchProgressEntity(
                stableId = "provider:movie-1",
                providerId = "provider",
                contentId = "movie-1",
                title = "In Progress",
                posterUrl = null,
                episodeId = null,
                episodeTitle = null,
                positionMs = 60_000,
                durationMs = 600_000,
                completed = false,
                updatedAtEpochMs = 20
            )
        )
        dao.upsert(
            WatchProgressEntity(
                stableId = "provider:movie-2",
                providerId = "provider",
                contentId = "movie-2",
                title = "Completed",
                posterUrl = null,
                episodeId = null,
                episodeTitle = null,
                positionMs = 600_000,
                durationMs = 600_000,
                completed = true,
                updatedAtEpochMs = 30
            )
        )

        assertEquals(listOf("provider:movie-1"), dao.observeContinueWatching().first().map { it.stableId })
        assertEquals(
            listOf("provider:movie-2", "provider:movie-1"),
            dao.observeHistory().first().map { it.stableId }
        )
        assertEquals(60_000L, dao.get("provider:movie-1")?.positionMs)
        dao.remove("provider:movie-1")
        assertNull(dao.get("provider:movie-1"))
        assertTrue(dao.observeContinueWatching().first().isEmpty())
    }
}
