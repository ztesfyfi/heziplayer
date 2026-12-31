package app.hezi.player.data.playback

import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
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

        val response = client(server.url("/hls/master.m3u8"), mapOf("Range" to "bytes=0-99")).newCall(
            Request.Builder().url(server.url("/hls/master.m3u8")).build()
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

        val response = client(
            first.url("/playlist.m3u8"),
            mapOf(
                "Authorization" to "Bearer private",
                "Cookie" to "sid=private",
                "X-Api-Key" to "private-key",
                "X-Subscription-Token" to "private-token",
                "X-Trace-Id" to "trace-1"
            )
        ).newCall(Request.Builder().url(first.url("/playlist.m3u8")).build()).execute()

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
    fun doesNotSendStreamCredentialsToIndependentExternalResource() = withServers(2) { servers ->
        val streamOrigin = servers[0]
        val externalResource = servers[1]
        externalResource.enqueue(MockResponse().setResponseCode(200).setBody("subtitle"))

        val response = client(
            streamOrigin.url("/master.m3u8"),
            mapOf(
                "Authorization" to "Bearer private",
                "Cookie" to "sid=private",
                "X-Api-Key" to "private-key",
                "X-Trace-Id" to "trace-2"
            )
        ).newCall(Request.Builder().url(externalResource.url("/captions.vtt")).build()).execute()

        response.use { assertEquals("subtitle", it.body?.string()) }
        val request = externalResource.takeRequest()
        assertNull(request.getHeader("Authorization"))
        assertNull(request.getHeader("Cookie"))
        assertNull(request.getHeader("X-Api-Key"))
        assertEquals("trace-2", request.getHeader("X-Trace-Id"))
    }

    @Test
    fun rejectsFourthRedirectAfterThreeHops() = withServers(1) { servers ->
        val server = servers.single()
        repeat(4) { index ->
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/hop-$index"))
        }

        val error = assertThrows(IOException::class.java) {
            client(server.url("/start"), emptyMap()).newCall(Request.Builder().url(server.url("/start")).build()).execute()
        }
        assertTrue(error.message.orEmpty().contains("超过 3 次"))
        repeat(4) { server.takeRequest() }
        assertEquals(4, server.requestCount)
    }

    @Test
    fun rejectsHttpsDowngradeAtPolicyBoundary() {
        assertTrue(
            PlaybackRedirectPolicy.isHttpsDowngrade(
                "https://media.example/master.m3u8".toHttpUrl(),
                "http://media.example/master.m3u8".toHttpUrl()
            )
        )
    }

    private fun client(origin: HttpUrl, headers: Map<String, String>) = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor(PlaybackRedirectInterceptor(origin, headers))
        .build()

    private inline fun withServers(count: Int, block: (List<MockWebServer>) -> Unit) {
        val servers = List(count) { MockWebServer() }
        servers.forEach { it.start() }
        try {
            block(servers)
        } finally {
            servers.forEach(MockWebServer::shutdown)
        }
    }
}
