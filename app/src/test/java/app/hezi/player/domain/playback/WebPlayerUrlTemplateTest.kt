package app.hezi.player.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebPlayerUrlTemplateTest {
    @Test
    fun acceptsOnlyHttpsTemplatesWithOneStreamPlaceholder() {
        assertTrue(WebPlayerUrlTemplate.isValid("https://player.example/play?url={url}"))
        assertFalse(WebPlayerUrlTemplate.isValid("http://player.example/play?url={url}"))
        assertFalse(WebPlayerUrlTemplate.isValid("https://user:pass@player.example/?url={url}"))
        assertFalse(WebPlayerUrlTemplate.isValid("https://player.example/play"))
        assertFalse(WebPlayerUrlTemplate.isValid("https://player.example/?a={url}&b={url}"))
    }

    @Test
    fun encodesStreamAddressBeforeSubstitution() {
        val result = WebPlayerUrlTemplate.expand(
            "https://player.example/play?url={url}",
            "https://cdn.example/live/index.m3u8?token=a b"
        )

        assertEquals(
            "https://player.example/play?url=https%3A%2F%2Fcdn.example%2Flive%2Findex.m3u8%3Ftoken%3Da%20b",
            result
        )
    }

    @Test
    fun rejectsInvalidTemplatesWhenExpanding() {
        assertNull(WebPlayerUrlTemplate.expand("http://player.example/?url={url}", "https://cdn.example/a.m3u8"))
    }
}
