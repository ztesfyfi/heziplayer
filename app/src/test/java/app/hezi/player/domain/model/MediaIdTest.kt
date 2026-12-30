package app.hezi.player.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaIdTest {
    @Test
    fun mediaIdRoundTripsReservedCharactersAndUnicode() {
        val original = MediaId("provider:一", "vod/id?x=1&name=测试")
        assertEquals(original, MediaId.parse(original.encoded))
    }

    @Test
    fun mediaIdRejectsMissingComponents() {
        assertNull(MediaId.parse(""))
        assertNull(MediaId.parse(":content"))
        assertNull(MediaId.parse("provider:"))
    }

    @Test
    fun episodePlaybackIdRoundTripsAllComponents() {
        val original = EpisodePlaybackId(
            providerId = "provider:one",
            vodId = "movie/42",
            sourceFlag = "线路:蓝光",
            playId = "https://media.example/a:b.m3u8?token=x y"
        )
        assertEquals(original, EpisodePlaybackId.parse(original.encoded))
    }

    @Test
    fun episodePlaybackIdRejectsWrongComponentCount() {
        assertNull(EpisodePlaybackId.parse("only:three:parts"))
        assertNull(EpisodePlaybackId.parse("a:b:c:d:e"))
    }
}
