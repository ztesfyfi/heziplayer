package app.hezi.player.data.tvbox

import app.hezi.player.data.network.NetworkClient
import app.hezi.player.domain.local.LocalMediaStore
import app.hezi.player.domain.local.SavedMedia
import app.hezi.player.domain.local.SavedTvBoxSite
import app.hezi.player.domain.local.WatchProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TvBoxConfigRepositoryTest {
    @Test
    fun previewDoesNotWriteAndRequiresAtLeastOneRunnableSite() = runBlocking {
        val store = FakeStore()
        val repository = TvBoxConfigRepository(TvBoxJsonConfigParser(), store, NetworkClient())
        val jsOnly = """{"sites":[{"key":"js","name":"JS","api":"https://example.com/provider.js","type":2}]}"""
        assertThrows(IllegalArgumentException::class.java) { repository.previewJson(jsOnly) }
        assertEquals(0, store.writeCount)
        val valid = """{"sites":[{"key":"one","name":"One","api":"https://one.example/api","type":1}]}"""
        assertEquals(1, repository.previewJson(valid).runnableCount)
        assertEquals(0, store.writeCount)
    }

    @Test
    fun importAppendsAndDoesNotOverwriteOrDeleteExistingSites() = runBlocking {
        val existing = SavedTvBoxSite(
            id = "legacy", name = "Existing", baseUrl = "https://old.example/api",
            apiType = "MACCMS_JSON", enabled = false, sortOrder = 0, updatedAtEpochMs = 1
        )
        val store = FakeStore(listOf(existing))
        val repository = TvBoxConfigRepository(TvBoxJsonConfigParser(), store, NetworkClient())
        val json = """{"sites":[
            {"key":"new","name":"New","api":"https://new.example/api","type":1},
            {"key":"legacy","name":"Replacement","api":"https://replacement.example/api","type":1}
        ]}"""
        repository.importJson(json)
        assertEquals(existing, store.sites.value.single { it.id == "legacy" })
        assertEquals(3, store.sites.value.size)
        assertEquals("https://replacement.example/api", store.sites.value.single { it.name == "Replacement" }.baseUrl)
        assertEquals(1, store.writeCount)
    }

    @Test
    fun failedPreflightLeavesExistingPoolUntouched() = runBlocking {
        val existing = SavedTvBoxSite(
            id = "keep", name = "Keep", baseUrl = "https://keep.example/api",
            apiType = "MACCMS_JSON", enabled = true, sortOrder = 0, updatedAtEpochMs = 1
        )
        val store = FakeStore(listOf(existing))
        val repository = TvBoxConfigRepository(TvBoxJsonConfigParser(), store, NetworkClient())
        val jsOnly = """{"sites":[{"key":"js","name":"JS","api":"https://example.com/provider.js","type":2}]}"""
        val failure = try {
            repository.importJson(jsOnly)
            null
        } catch (error: IllegalArgumentException) {
            error
        }
        org.junit.Assert.assertNotNull(failure)
        assertEquals(listOf(existing), store.sites.value)
        assertEquals(0, store.writeCount)
    }

    private class FakeStore(initial: List<SavedTvBoxSite> = emptyList()) : LocalMediaStore {
        val sites = MutableStateFlow(initial)
        var writeCount = 0
        override fun observeFavorites(): Flow<List<SavedMedia>> = MutableStateFlow(emptyList())
        override fun observeIsFavorite(stableId: String): Flow<Boolean> = MutableStateFlow(false)
        override suspend fun saveFavorite(media: SavedMedia) = Unit
        override suspend fun removeFavorite(stableId: String) = Unit
        override fun observeContinueWatching(): Flow<List<WatchProgress>> = MutableStateFlow(emptyList())
        override fun observeHistory(): Flow<List<WatchProgress>> = MutableStateFlow(emptyList())
        override suspend fun getProgress(stableId: String): WatchProgress? = null
        override suspend fun saveProgress(progress: WatchProgress) = Unit
        override suspend fun removeProgress(stableId: String) = Unit
        override fun observeTvBoxSites(): Flow<List<SavedTvBoxSite>> = sites
        override suspend fun getEnabledTvBoxSites(): List<SavedTvBoxSite> = sites.value.filter { it.enabled }
        override suspend fun saveTvBoxSite(site: SavedTvBoxSite) {
            writeCount++
            sites.value = sites.value.filterNot { it.id == site.id } + site
        }
        override suspend fun saveTvBoxSites(sites: List<SavedTvBoxSite>) {
            writeCount++
            this.sites.value = this.sites.value.filterNot { old -> sites.any { it.id == old.id } } + sites
        }
        override suspend fun setTvBoxSiteEnabled(siteId: String, enabled: Boolean) {
            sites.value = sites.value.map { if (it.id == siteId) it.copy(enabled = enabled) else it }
        }
        override suspend fun removeTvBoxSite(siteId: String) {
            sites.value = sites.value.filterNot { it.id == siteId }
        }
    }
}
