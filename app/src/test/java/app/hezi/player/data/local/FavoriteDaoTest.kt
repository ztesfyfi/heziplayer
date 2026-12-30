package app.hezi.player.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.hezi.player.data.local.entity.FavoriteEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FavoriteDaoTest {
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
    fun upsertObserveAndRemoveFavorite() = runBlocking {
        val dao = database.favoriteDao()
        val favorite = FavoriteEntity(
            stableId = "provider:content",
            providerId = "provider",
            contentId = "content",
            title = "Example",
            posterUrl = null,
            mediaKind = "MOVIE",
            createdAtEpochMs = 100L
        )

        dao.upsert(favorite)

        assertEquals(listOf(favorite), dao.observeAll().first())
        assertTrue(dao.observeIsFavorite(favorite.stableId).first())

        dao.remove(favorite.stableId)

        assertTrue(dao.observeAll().first().isEmpty())
        assertFalse(dao.observeIsFavorite(favorite.stableId).first())
    }

    @Test
    fun upsertReplacesExistingFavoriteWithSameStableId() = runBlocking {
        val dao = database.favoriteDao()
        val original = FavoriteEntity("id", "p", "c", "Old", null, "MOVIE", 1L)
        val updated = original.copy(title = "Updated", createdAtEpochMs = 2L)

        dao.upsert(original)
        dao.upsert(updated)

        assertEquals("Updated", dao.observeAll().first().single().title)
        assertEquals(2L, dao.observeAll().first().single().createdAtEpochMs)
    }
}
