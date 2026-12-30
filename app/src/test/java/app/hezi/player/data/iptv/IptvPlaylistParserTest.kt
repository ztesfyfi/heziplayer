package app.hezi.player.data.iptv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class IptvPlaylistParserTest {
    private val parser = IptvPlaylistParser()

    @Test
    fun parsesM3uMetadataGroupsAndRequestHeaders() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1 tvg-id="cctv1" tvg-name="CCTV-1" tvg-logo="https://img.example/cctv1.png" group-title="央视",中央电视台综合频道
            #EXTVLCOPT:http-user-agent=HeziTest
            #EXTVLCOPT:http-referrer=https://referer.example/
            https://stream.example/live/cctv1.m3u8
            #EXTINF:-1 group-title="卫视",湖南卫视
            http://stream.example/live/hunan.m3u8
            #EXTINF:-1 group-title="无效",无效频道
            file:///tmp/not-a-stream
        """.trimIndent()

        val groups = parser.parse(playlist, IptvFormat.M3U)

        assertEquals(listOf("央视", "卫视"), groups.map { it.name })
        val cctv = groups.first().channels.single()
        assertEquals("CCTV-1", cctv.name)
        assertEquals("cctv1", cctv.epgChannelId)
        assertEquals("HeziTest", cctv.headers["User-Agent"])
        assertEquals("https://referer.example/", cctv.headers["Referer"])
    }

    @Test
    fun parsesTxtGenreGroupsAndUrlsWithQueryStrings() {
        val playlist = """
            #央视#
            CCTV-1,https://stream.example/live?id=1&token=a,b
            CCTV-2,https://stream.example/live?id=2
            #卫视#
            湖南卫视,http://stream.example/hunan.m3u8
        """.trimIndent()

        val groups = parser.parse(playlist, IptvFormat.TXT)

        assertEquals(listOf("央视", "卫视"), groups.map { it.name })
        assertEquals(2, groups.first().channels.size)
        assertTrue(groups.first().channels.first().streamUrl.contains("token=a,b"))
    }

    @Test
    fun rejectsEmptyAndUnsupportedPlaylists() {
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse(" ", IptvFormat.M3U)
        }
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse("#EXTM3U\nfile:///tmp/video", IptvFormat.M3U)
        }
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse("https://example.com", IptvFormat.XTREAM_CODES)
        }
    }
}
