package app.hezi.player.data.iptv

import app.hezi.player.data.local.dao.IptvSourceDao
import app.hezi.player.data.local.entity.IptvSourceEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class IptvSourceRepositoryTest {
    private class FakeDao : IptvSourceDao {
        val rows = linkedMapOf<String, IptvSourceEntity>()
        override fun observeAll(): Flow<List<IptvSourceEntity>> = flowOf(rows.values.toList())
        override suspend fun getAll(): List<IptvSourceEntity> = rows.values.toList()
        override suspend fun getById(id: String): IptvSourceEntity? = rows[id]
        override suspend fun upsert(source: IptvSourceEntity) { rows[source.id] = source }
        override suspend fun setEnabled(id: String, enabled: Boolean, updatedAt: Long) {
            rows[id]?.let { rows[id] = it.copy(enabled = enabled, updatedAtEpochMs = updatedAt) }
        }
        override suspend fun updateEpg(id: String, content: String, updatedAt: Long) {
            rows[id]?.let { rows[id] = it.copy(epgContent = content, epgUpdatedAtEpochMs = updatedAt) }
        }
        override suspend fun remove(id: String) { rows.remove(id) }
    }

    @Test
    fun importedPlaylistIsPersistedAndCanBeLoadedAgain() = runBlocking {
        val dao = FakeDao()
        val repository = IptvSourceRepository(dao, IptvPlaylistParser())
        val result = repository.importPlaylist(
            "测试直播",
            IptvFormat.M3U,
            "#EXTM3U\n#EXTINF:-1 group-title=\"新闻\",新闻台\nhttps://stream.example/news.m3u8"
        )

        assertEquals(1, result.channelCount)
        assertEquals(1, dao.rows.size)
        assertEquals("新闻台", repository.loadGroups(result.id).single().channels.single().name)
    }

    @Test
    fun disabledSourceCannotBeLoadedAndCanBeRemoved() = runBlocking {
        val dao = FakeDao()
        val repository = IptvSourceRepository(dao, IptvPlaylistParser())
        val result = repository.importPlaylist(
            "测试直播", IptvFormat.TXT, "#新闻#\n新闻台,https://stream.example/news.m3u8"
        )
        repository.setEnabled(result.id, false)

        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.loadGroups(result.id) }
        }
        repository.remove(result.id)
        assertFalse(dao.rows.containsKey(result.id))
    }

    @Test
    fun identicalImportsHaveStableIdentity() = runBlocking {
        val dao = FakeDao()
        val repository = IptvSourceRepository(dao, IptvPlaylistParser())
        val content = "#EXTM3U\n#EXTINF:-1,新闻台\nhttps://stream.example/news.m3u8"
        val first = repository.importPlaylist("相同", IptvFormat.M3U, content)
        val second = repository.importPlaylist("相同", IptvFormat.M3U, content)

        assertEquals(first.id, second.id)
        assertEquals(1, dao.rows.size)
        assertTrue(dao.rows.values.single().content == content)
    }
}
