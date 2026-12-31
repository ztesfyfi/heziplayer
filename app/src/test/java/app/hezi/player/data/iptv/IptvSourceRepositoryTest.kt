package app.hezi.player.data.iptv

import app.hezi.player.data.local.dao.IptvSourceDao
import app.hezi.player.data.network.NetworkClient
import java.util.Base64
import app.hezi.player.data.local.entity.IptvSourceEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IptvSourceRepositoryTest {
    private class FakeDao : IptvSourceDao {
        val rows = linkedMapOf<String, IptvSourceEntity>()
        var beforeEncryptedUpdate: (() -> Unit)? = null
        override fun observeAll(): Flow<List<IptvSourceEntity>> = flowOf(rows.values.toList())
        override suspend fun getAll(): List<IptvSourceEntity> = rows.values.toList()
        override suspend fun getById(id: String): IptvSourceEntity? = rows[id]
        override suspend fun upsert(source: IptvSourceEntity) { rows[source.id] = source }
        override suspend fun setEnabled(id: String, enabled: Boolean, updatedAt: Long) {
            rows[id]?.let { rows[id] = it.copy(enabled = enabled, updatedAtEpochMs = updatedAt) }
        }
        override suspend fun updateEpg(id: String, content: String, updatedAt: Long): Int {
            val row = rows[id] ?: return 0
            rows[id] = row.copy(epgContent = content, epgUpdatedAtEpochMs = updatedAt)
            return 1
        }
        override suspend fun updateEncryptedContent(id: String, content: String, epgContent: String?, updatedAt: Long): Int {
            beforeEncryptedUpdate?.invoke()
            val row = rows[id] ?: return 0
            if (row.contentEncrypted) return 0
            rows[id] = row.copy(content = content, epgContent = epgContent, contentEncrypted = true, updatedAtEpochMs = updatedAt)
            return 1
        }
        override suspend fun remove(id: String) { rows.remove(id) }
    }

    private class FakeCipher : IptvContentCipher {
        override fun encrypt(plainText: String, associatedData: String): String =
            "test:" + Base64.getEncoder().encodeToString((associatedData + "|" + plainText).toByteArray())
        override fun decrypt(cipherText: String, associatedData: String): String {
            require(cipherText.startsWith("test:"))
            val decoded = String(Base64.getDecoder().decode(cipherText.removePrefix("test:")))
            require(decoded.startsWith(associatedData + "|")) { "AAD mismatch" }
            return decoded.removePrefix(associatedData + "|")
        }
    }

    @Test
    fun importedPlaylistIsPersistedAndCanBeLoadedAgain() = runBlocking {
        val dao = FakeDao()
        val repository = IptvSourceRepository(dao, IptvPlaylistParser(), XmlTvEpgParser(), NetworkClient(), FakeCipher())
        val result = repository.importPlaylist(
            "测试直播",
            IptvFormat.M3U,
            "#EXTM3U\n#EXTINF:-1 group-title=\"新闻\",新闻台\nhttps://stream.example/news.m3u8"
        )

        assertEquals(1, result.channelCount)
        assertEquals(1, dao.rows.size)
        assertTrue(dao.rows.values.single().content.startsWith("test:"))
        assertTrue(dao.rows.values.single().contentEncrypted)
        assertEquals("新闻台", repository.loadGroups(result.id).single().channels.single().name)
    }

    @Test
    fun disabledSourceCannotBeLoadedAndCanBeRemoved() = runBlocking {
        val dao = FakeDao()
        val repository = IptvSourceRepository(dao, IptvPlaylistParser(), XmlTvEpgParser(), NetworkClient(), FakeCipher())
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
    fun loadsStoredXmlTvGuideForSelectedSource() = runBlocking {
        val dao = FakeDao()
        val xml = """<tv><programme channel="cctv1" start="20261230120000 +0000" stop="20261230130000 +0000"><title>午间新闻</title></programme></tv>"""
        dao.rows["saved"] = IptvSourceEntity(
            id = "saved",
            name = "直播",
            format = IptvFormat.M3U.name,
            content = "#EXTM3U\n#EXTINF:-1,频道\nhttps://stream.example/live.m3u8",
            updatedAtEpochMs = 1L,
            epgContent = xml
        )
        val repository = IptvSourceRepository(dao, IptvPlaylistParser(), XmlTvEpgParser(), NetworkClient(), FakeCipher())

        val guide = repository.loadEpg("saved")

        assertEquals("午间新闻", guide.programmes.getValue("cctv1").single().title)
    }

    @Test
    fun epgImportFailsIfSourceWasDeletedBeforeSave() = runBlocking {
        val dao = FakeDao()
        val repository = IptvSourceRepository(dao, IptvPlaylistParser(), XmlTvEpgParser(), NetworkClient(), FakeCipher())
        val xml = """<tv><programme channel="cctv1" start="20261230120000 +0000" stop="20261230130000 +0000"><title>午间新闻</title></programme></tv>"""

        try {
            repository.persistEpgContent("deleted", xml)
            throw AssertionError("Expected missing source to be rejected")
        } catch (error: IllegalStateException) {
            assertTrue(error.message.orEmpty().contains("已删除"))
        }
    }


    @Test
    fun legacyPlaintextPlaylistAndEpgAreEncryptedOnFirstRead() = runBlocking {
        val dao = FakeDao()
        val playlist = "#EXTM3U\n#EXTINF:-1,频道\nhttps://stream.example/live.m3u8"
        val epg = """<tv><programme channel="cctv1" start="20261230120000 +0000" stop="20261230130000 +0000"><title>新闻</title></programme></tv>"""
        dao.rows["legacy"] = IptvSourceEntity(
            id = "legacy", name = "旧数据", format = IptvFormat.M3U.name,
            content = playlist, epgContent = epg, updatedAtEpochMs = 1L
        )
        val repository = IptvSourceRepository(dao, IptvPlaylistParser(), XmlTvEpgParser(), NetworkClient(), FakeCipher())

        assertEquals("频道", repository.loadGroups("legacy").single().channels.single().name)
        assertTrue(dao.rows.getValue("legacy").contentEncrypted)
        assertTrue(dao.rows.getValue("legacy").content.startsWith("test:"))
        assertEquals("新闻", repository.loadEpg("legacy").programmes.getValue("cctv1").single().title)
        assertTrue(dao.rows.getValue("legacy").epgContent!!.startsWith("test:"))
    }


    @Test
    fun concurrentLazyMigrationDoesNotOverwriteNewerEpgPayload() = runBlocking {
        val dao = FakeDao()
        val cipher = FakeCipher()
        val sourceId = "legacy-race"
        val oldPlaylist = "#EXTM3U\\n#EXTINF:-1,旧频道\\nhttps://stream.example/old.m3u8"
        val oldEpg = """<tv><programme channel="cctv1" start="20261230120000 +0000" stop="20261230130000 +0000"><title>旧节目</title></programme></tv>"""
        val newEpg = """<tv><programme channel="cctv1" start="20261230120000 +0000" stop="20261230130000 +0000"><title>新节目</title></programme></tv>"""
        dao.rows[sourceId] = IptvSourceEntity(
            id = sourceId, name = "旧源", format = IptvFormat.M3U.name,
            content = oldPlaylist, epgContent = oldEpg, updatedAtEpochMs = 1L
        )
        dao.beforeEncryptedUpdate = {
            dao.rows[sourceId] = dao.rows.getValue(sourceId).copy(
                content = cipher.encrypt(oldPlaylist, "hezi-iptv-v1:$sourceId:playlist"),
                epgContent = cipher.encrypt(newEpg, "hezi-iptv-v1:$sourceId:epg"),
                contentEncrypted = true
            )
        }
        val repository = IptvSourceRepository(dao, IptvPlaylistParser(), XmlTvEpgParser(), NetworkClient(), cipher)

        assertEquals("旧频道", repository.loadGroups(sourceId).single().channels.single().name)
        assertEquals(newEpg, cipher.decrypt(dao.rows.getValue(sourceId).epgContent!!, "hezi-iptv-v1:$sourceId:epg"))
    }

    @Test
    fun newlyImportedEpgIsEncryptedBeforeRoomUpdate() = runBlocking {
        val dao = FakeDao()
        val cipher = FakeCipher()
        val repository = IptvSourceRepository(dao, IptvPlaylistParser(), XmlTvEpgParser(), NetworkClient(), cipher)
        val source = repository.importPlaylist(
            "直播", IptvFormat.M3U,
            "#EXTM3U\n#EXTINF:-1,频道\nhttps://stream.example/live.m3u8"
        )
        val xml = """<tv><programme channel="cctv1" start="20261230120000 +0000" stop="20261230130000 +0000"><title>加密节目</title></programme></tv>"""

        repository.persistEpgContent(source.id, xml)

        val stored = dao.rows.getValue(source.id)
        assertTrue(stored.contentEncrypted)
        assertTrue(stored.epgContent!!.startsWith("test:"))
        assertEquals(xml, cipher.decrypt(stored.epgContent!!, "hezi-iptv-v1:${source.id}:epg"))
        assertEquals("加密节目", repository.loadEpg(source.id).programmes.getValue("cctv1").single().title)
    }

    @Test
    fun encryptedPayloadCannotBeReadWithWrongAssociatedData() = runBlocking {
        val dao = FakeDao()
        val cipher = FakeCipher()
        dao.rows["protected"] = IptvSourceEntity(
            id = "protected", name = "加密", format = IptvFormat.M3U.name,
            content = cipher.encrypt("#EXTM3U", "hezi-iptv-v1:other-id:playlist"),
            contentEncrypted = true, updatedAtEpochMs = 1L
        )
        val repository = IptvSourceRepository(dao, IptvPlaylistParser(), XmlTvEpgParser(), NetworkClient(), cipher)

        try {
            repository.loadGroups("protected")
            throw AssertionError("Expected AAD mismatch")
        } catch (error: IllegalArgumentException) {
            assertTrue(dao.rows.getValue("protected").content.contains("test:"))
        }
    }

    @Test
    fun rejectsOversizedLocalPlaylistBeforePersisting() = runBlocking {
        val dao = FakeDao()
        val repository = IptvSourceRepository(dao, IptvPlaylistParser(), XmlTvEpgParser(), NetworkClient(), FakeCipher())
        val oversized = "x".repeat(20 * 1024 * 1024 + 1)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.importPlaylist("过大", IptvFormat.M3U, oversized) }
        }
        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun rejectsOversizedEpgBeforePersisting() = runBlocking {
        val dao = FakeDao()
        dao.rows["saved"] = IptvSourceEntity(
            id = "saved", name = "直播", format = IptvFormat.M3U.name,
            content = "#EXTM3U\n#EXTINF:-1,频道\nhttps://stream.example/live.m3u8",
            updatedAtEpochMs = 1L
        )
        val repository = IptvSourceRepository(dao, IptvPlaylistParser(), XmlTvEpgParser(), NetworkClient(), FakeCipher())
        val oversized = "x".repeat(50 * 1024 * 1024 + 1)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.persistEpgContent("saved", oversized) }
        }
        assertEquals(null, dao.rows["saved"]?.epgContent)
    }

    @Test
    fun identicalImportsHaveStableIdentity() = runBlocking {
        val dao = FakeDao()
        val repository = IptvSourceRepository(dao, IptvPlaylistParser(), XmlTvEpgParser(), NetworkClient(), FakeCipher())
        val content = "#EXTM3U\n#EXTINF:-1,新闻台\nhttps://stream.example/news.m3u8"
        val first = repository.importPlaylist("相同", IptvFormat.M3U, content)
        val second = repository.importPlaylist("相同", IptvFormat.M3U, content)

        assertEquals(first.id, second.id)
        assertEquals(1, dao.rows.size)
        assertEquals(content, FakeCipher().decrypt(dao.rows.values.single().content, "hezi-iptv-v1:${first.id}:playlist"))
    }
}
