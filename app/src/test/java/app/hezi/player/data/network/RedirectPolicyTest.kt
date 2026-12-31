package app.hezi.player.data.network

import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedirectPolicyTest {
    @Test
    fun followsAtMostThreeRedirectHops() {
        assertEquals(3, RedirectPolicy.MAX_REDIRECTS)
    }

    @Test
    fun treatsDefaultPortsAsSameOrigin() {
        assertTrue(
            RedirectPolicy.sameOrigin(
                URI("https://example.com/start"),
                URI("https://EXAMPLE.com:443/next")
            )
        )
        assertFalse(
            RedirectPolicy.sameOrigin(
                URI("https://example.com/start"),
                URI("https://cdn.example.com/next")
            )
        )
        assertFalse(
            RedirectPolicy.sameOrigin(
                URI("http://example.com/start"),
                URI("https://example.com/next")
            )
        )
    }

    @Test
    fun rejectsHttpsToHttpDowngradeButAllowsUpgrade() {
        assertTrue(
            RedirectPolicy.isHttpsDowngrade(
                URI("https://example.com/feed"),
                URI("http://example.com/feed")
            )
        )
        assertFalse(
            RedirectPolicy.isHttpsDowngrade(
                URI("http://example.com/feed"),
                URI("https://example.com/feed")
            )
        )
        assertFalse(
            RedirectPolicy.isHttpsDowngrade(
                URI("https://example.com/a"),
                URI("https://example.com/b")
            )
        )
    }

    @Test
    fun stripsCredentialsOnlyWhenCrossOriginRedirectOccurs() {
        val headers = mutableMapOf(
            "Authorization" to "Bearer secret",
            "cookie" to "session=secret",
            "Cookie2" to "legacy=secret",
            "Proxy-Authorization" to "Basic secret",
            "If-None-Match" to "etag-value",
            "X-Api-Key" to "configured-key",
            "Api-Key" to "legacy-key",
            "X-Auth-Token" to "auth-token",
            "X-Access-Token" to "access-token",
            "X-Amz-Security-Token" to "cloud-token",
            "X-Goog-Api-Key" to "google-key",
            "X-Subscription-Token" to "subscription-token"
        )

        RedirectPolicy.stripSensitiveHeaders(headers)

        assertEquals(
            mapOf(
                "If-None-Match" to "etag-value"
            ),
            headers
        )
    }

    @Test
    fun resolvesRelativeRedirectLocations() {
        val next = URI("https://example.com/a/b/feed.json")
            .resolve("../snapshot.json")
        assertEquals("https://example.com/a/snapshot.json", next.toString())
    }
}
