package app.hezi.player.data.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParser
import app.hezi.player.domain.model.PlaybackUrl
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptivePlaybackDataSourceTest {
    @Test
    fun hlsPlaylistAndSegmentsLoadThroughMedia3DataSourceWithStreamHeaders() = withServer { server ->
        val playlist = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:4
            #EXTINF:4.0,
            segment.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "application/vnd.apple.mpegurl").setBody(playlist))
        server.enqueue(MockResponse().setResponseCode(200).setBody("hls-segment-bytes"))

        val stream = PlaybackUrl(
            url = server.url("/live/index.m3u8").toString(),
            headers = mapOf("Authorization" to "Bearer hls-secret")
        )
        val factory = PlaybackHttpDataSourceFactory.create(stream)
        val manifest = read(factory.createDataSource(), stream.url)
        val parsed = HlsPlaylistParser().parse(Uri.parse(stream.url), ByteArrayInputStream(manifest.toByteArray()))
        assertTrue(parsed is HlsMediaPlaylist)

        val segmentUrl = server.url("/live/segment.ts").toString()
        assertEquals("hls-segment-bytes", read(factory.createDataSource(), segmentUrl))
        assertEquals("Bearer hls-secret", server.takeRequest().getHeader("Authorization"))
        assertEquals("Bearer hls-secret", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun dashManifestAndSegmentsLoadThroughMedia3DataSourceWithStreamHeaders() = withServer { server ->
        val manifest = """
            <?xml version="1.0" encoding="UTF-8"?>
            <MPD xmlns="urn:mpeg:dash:schema:mpd:2011"
                 type="static" mediaPresentationDuration="PT4S" minBufferTime="PT1S">
              <Period duration="PT4S">
                <AdaptationSet mimeType="video/mp4" segmentAlignment="true">
                  <Representation id="1" bandwidth="100000" width="640" height="360">
                    <BaseURL>chunk.m4s</BaseURL>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "application/dash+xml").setBody(manifest))
        server.enqueue(MockResponse().setResponseCode(200).setBody("dash-segment-bytes"))

        val stream = PlaybackUrl(
            url = server.url("/vod/manifest.mpd").toString(),
            headers = mapOf("X-Api-Key" to "dash-secret")
        )
        val factory = PlaybackHttpDataSourceFactory.create(stream)
        val manifestBody = read(factory.createDataSource(), stream.url)
        val parsed = DashManifestParser().parse(Uri.parse(stream.url), ByteArrayInputStream(manifestBody.toByteArray()))
        assertNotNull(parsed)
        assertEquals(1, parsed.periodCount)

        val segmentUrl = server.url("/vod/chunk.m4s").toString()
        assertEquals("dash-segment-bytes", read(factory.createDataSource(), segmentUrl))
        assertEquals("dash-secret", server.takeRequest().getHeader("X-Api-Key"))
        assertEquals("dash-secret", server.takeRequest().getHeader("X-Api-Key"))
    }

    @Test
    fun adaptiveKeyAndSegmentRequestsDoNotLeakCredentialsAcrossOrigins() {
        val originServer = MockWebServer()
        val externalServer = MockWebServer()
        originServer.start()
        externalServer.start()
        try {
            originServer.enqueue(MockResponse().setResponseCode(200).setBody("origin"))
            externalServer.enqueue(MockResponse().setResponseCode(200).setBody("key-bytes"))
            externalServer.enqueue(MockResponse().setResponseCode(200).setBody("segment-bytes"))

            val stream = PlaybackUrl(
                url = originServer.url("/master.m3u8").toString(),
                headers = mapOf(
                    "Authorization" to "Bearer private-stream-token",
                    "X-Api-Key" to "private-api-key"
                )
            )
            val factory = PlaybackHttpDataSourceFactory.create(stream)

            assertEquals("key-bytes", read(factory.createDataSource(), externalServer.url("/keys/enc.key").toString()))
            assertEquals("segment-bytes", read(factory.createDataSource(), externalServer.url("/segments/chunk.m4s").toString()))
            assertTrue(externalServer.takeRequest().getHeader("Authorization").isNullOrBlank())
            assertTrue(externalServer.takeRequest().getHeader("X-Api-Key").isNullOrBlank())
        } finally {
            originServer.shutdown()
            externalServer.shutdown()
        }
    }

    private fun read(dataSource: androidx.media3.datasource.DataSource, url: String): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        try {
            dataSource.open(DataSpec(Uri.parse(url)))
            while (true) {
                val count = dataSource.read(buffer, 0, buffer.size)
                if (count == C.RESULT_END_OF_INPUT) break
                output.write(buffer, 0, count)
            }
            return output.toString(Charsets.UTF_8.name())
        } finally {
            dataSource.close()
        }
    }

    private inline fun withServer(block: (MockWebServer) -> Unit) {
        val server = MockWebServer()
        server.start()
        try {
            block(server)
        } finally {
            server.shutdown()
        }
    }
}
