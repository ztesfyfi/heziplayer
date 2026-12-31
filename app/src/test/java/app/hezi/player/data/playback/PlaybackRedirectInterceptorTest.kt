package app.hezi.player.data.playback

import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackRedirectInterceptorTest {
    @Test
    fun followsRelativeRedirectAndPreservesSafeHeaders() = withServers(1) { servers ->
        val server = servers.single()
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "../segments/1.ts"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("segment"))

        val response = client().newCall(
            Request.Builder()
                .url(server.url("/hls/master.m3u8"))
                .header("Range", "bytes=0-99")
                .build()
        ).execute()

        response.use { assertEquals("segment", it.body?.string()) }
        assertEquals("/hls/master.m3u8", server.takeRequest().path)
        val segment = server.takeRequest()
        assertEquals("/segments/1.ts", segment.path)
        assertEquals("bytes=0-99", segment.getHeader("Range"))
    }

    @Test
    fun stripsCredentialsOnCrossOriginRedirect() = withServers(2) { servers ->
        val first = servers[0]
        val second = servers[1]
        first.enqueue(MockResponse().setResponseCode(302).addHeader("Location", second.url("/media.ts")))
        second.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

        val response = client().newCall(
            Request.Builder()
                .url(first.url("/playlist.m3u8"))
                .header("Authorization", "Bearer private")
                .header("Cookie", "sid=private")
                .header("X-Api-Key", "private-key")
                .header("X-Subscription-Token", "private-token")
                .header("X-Trace-Id", "trace-1")
                .build()
        ).execute()

        response.use { assertEquals("ok", it.body?.string()) }
        val original = first.takeRequest()
        val redirected = second.takeRequest()
        assertEquals("Bearer private", original.getHeader("Authorization"))
        assertNull(redirected.getHeader("Authorization"))
        assertNull(redirected.getHeader("Cookie"))
        assertNull(redirected.getHeader("X-Api-Key"))
        assertNull(redirected.getHeader("X-Subscription-Token"))
        assertEquals("trace-1", redirected.getHeader("X-Trace-Id"))
    }

    @Test
    fun rejectsFourthRedirectAfterThreeHops() = withServers(1) { servers ->
        val server = servers.single()
        repeat(4) { index ->
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/hop-$index"))
        }

        val error = assertThrows(IOException::class.java) {
            client().newCall(Request.Builder().url(server.url("/start")).build()).execute()
        }
        assertTrue(error.message.orEmpty().contains("超过 3 次"))
        repeat(4) { server.takeRequest() }
        assertEquals(4, server.requestCount)
    }

    @Test
    fun rejectsHttpsDowngradeAtPolicyBoundary() {
        assertTrue(
            PlaybackRedirectPolicy.isHttpsDowngrade(
                okhttp3.HttpUrl.get("https://media.example/master.m3u8"),
                okhttp3.HttpUrl.get("http://media.example/master.m3u8")
            )
        )
    }

    private fun client() = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor(PlaybackRedirectInterceptor())
        .build()

    private inline fun withServers(count: Int, block: (List<MockWebServer>) -> Unit) {
        val servers = List(count) { MockWebServer() }
        servers.forEach(MockWebServer::start)
        try {
            block(servers)
        } finally {
            servers.forEach(MockWebServer::shutdown)
        }
    }
}
