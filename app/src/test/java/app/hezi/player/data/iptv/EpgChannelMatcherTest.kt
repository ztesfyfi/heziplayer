package app.hezi.player.data.iptv

import app.hezi.player.domain.model.IptvChannel
import app.hezi.player.domain.model.IptvGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpgChannelMatcherTest {
    @Test
    fun matchesUniqueDisplayNameIgnoringCaseAndPunctuation() {
        val groups = listOf(
            IptvGroup(
                id = "news",
                name = "News",
                channels = listOf(IptvChannel("c1", "CCTV-1 综合", "https://stream.example/live"))
            )
        )

        val result = EpgChannelMatcher.attachMissingIds(
            groups,
            mapOf("cctv1" to "CCTV 1 综合")
        )

        assertEquals("cctv1", result.single().channels.single().epgChannelId)
    }

    @Test
    fun preservesExplicitTvgIdEvenWhenNameSuggestsAnotherChannel() {
        val groups = listOf(
            IptvGroup("g", "General", listOf(IptvChannel(
                "c1", "CCTV-1", "https://stream.example/live", epgChannelId = "explicit.id"
            )))
        )

        val result = EpgChannelMatcher.attachMissingIds(groups, mapOf("other" to "CCTV 1"))

        assertEquals("explicit.id", result.single().channels.single().epgChannelId)
    }

    @Test
    fun leavesAmbiguousOrUnmatchedNamesWithoutAnId() {
        val groups = listOf(
            IptvGroup("g", "General", listOf(
                IptvChannel("c1", "Local News", "https://stream.example/live"),
                IptvChannel("c2", "Unknown", "https://stream.example/other")
            ))
        )

        val result = EpgChannelMatcher.attachMissingIds(
            groups,
            mapOf("news-a" to "Local News", "news-b" to "Local-News")
        )

        assertNull(result.single().channels[0].epgChannelId)
        assertNull(result.single().channels[1].epgChannelId)
    }
}
