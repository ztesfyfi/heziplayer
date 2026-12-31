package app.hezi.player.data.network

import java.io.IOException
import java.net.InetAddress
import java.net.URI
import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkClientRedirectIntegrationTest {
    @Test
    fun followsRelativeLocationAndReturnsFinalResponse() = withServer { server ->
        server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "../final"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

        val response = runBlocking {
            client().getTextResponse(
                address = server.url("/start/child").toString(),
                maxBytes = 1024,
                accessPolicy = NetworkAccessPolicy.USER_CONFIGURED
            )
        }

        assertEquals(200, response.statusCode)
        assertEquals("ok", response.body)
        assertEquals("/start/child", server.takeRequest().path)
        assertEquals("/final", server.takeRequest().path)
    }

    @Test
    fun stripsSensitiveHeadersWhenRedirectChangesOrigin() = withServer { server ->
        server.enqueue(
            MockResponse().setResponseCode(302)
                .addHeader("Location", "http://127.0.0.1:${server.port}/target")
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("done"))

        val response = runBlocking {
            client().getTextResponse(
                address = server.url("/private").toString(),
                maxBytes = 1024,
                accessPolicy = NetworkAccessPolicy.USER_CONFIGURED,
                requestHeaders = mapOf(
                    "Authorization" to "Bearer secret",
                    "Cookie" to "session=secret",
                    "X-Api-Key" to "api-secret",
                    "X-Goog-Api-Key" to "google-secret",
                    "X-Subscription-Token" to "subscription-secret",
                    "X-Trace-Id" to "trace-123"
                )
            )
        }

        assertEquals(200, response.statusCode)
        val first = server.takeRequest()
        val second = server.takeRequest()
        assertEquals("Bearer secret", first.getHeader("Authorization"))
        assertEquals("session=secret", first.getHeader("Cookie"))
        assertEquals("api-secret", first.getHeader("X-Api-Key"))
        assertEquals("google-secret", first.getHeader("X-Goog-Api-Key"))
        assertEquals("subscription-secret", first.getHeader("X-Subscription-Token"))
        assertNull(second.getHeader("Authorization"))
        assertNull(second.getHeader("Cookie"))
        assertNull(second.getHeader("X-Api-Key"))
        assertNull(second.getHeader("X-Goog-Api-Key"))
        assertNull(second.getHeader("X-Subscription-Token"))
        assertEquals("trace-123", second.getHeader("X-Trace-Id"))
    }

    @Test
    fun rejectsTheFourthRedirectAndStopsAfterThreeHops() = withServer { server ->
        repeat(4) { index ->
            server.enqueue(
                MockResponse().setResponseCode(302).addHeader("Location", "/hop-${index + 1}")
            )
        }

        val error = org.junit.Assert.assertThrows(IOException::class.java) {
            runBlocking {
                client().getTextResponse(
                    address = server.url("/start").toString(),
                    maxBytes = 1024,
                    accessPolicy = NetworkAccessPolicy.USER_CONFIGURED
                )
            }
        }

        assertTrue(error.message.orEmpty().contains("重定向次数超过 3 次"))
        repeat(4) { server.takeRequest() }
        assertEquals(4, server.requestCount)
    }

    @Test
    fun redirectPolicyRecognizesHttpsDowngrade() {
        assertTrue(
            RedirectPolicy.isHttpsDowngrade(
                URI("https://media.example/path"),
                URI("http://media.example/path")
            )
        )
        assertFalse(
            RedirectPolicy.isHttpsDowngrade(
                URI("https://media.example/path"),
                URI("https://media.example/next")
            )
        )
    }

    private fun client() = NetworkClient(
        dns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                listOf(InetAddress.getByName("127.0.0.1"))
        },
        // MockWebServer deliberately binds loopback; production validation remains unchanged.
        addressAllowed = { _, _ -> true }
    )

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
