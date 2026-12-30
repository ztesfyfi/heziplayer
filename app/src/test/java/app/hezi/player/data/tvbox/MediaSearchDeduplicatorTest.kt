package app.hezi.player.data.tvbox

import app.hezi.player.domain.model.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaSearchDeduplicatorTest {
    @Test
    fun keepsFirstResultForNormalizedTitleAndYear() {
        val first = MediaItem(id = "site-a:1", title = "  Example Movie ", year = "2026")
        val duplicate = MediaItem(id = "site-b:9", title = "example movie", year = "2026")
        val anotherYear = MediaItem(id = "site-c:2", title = "Example Movie", year = "2025")

        val result = deduplicateMediaSearchResults(listOf(first, duplicate, anotherYear))

        assertEquals(listOf(first, anotherYear), result)
    }

    @Test
    fun doesNotMergeSameTitleWithDifferentYearsOrDifferentTitles() {
        val items = listOf(
            MediaItem(id = "1", title = "Alpha", year = "2024"),
            MediaItem(id = "2", title = "Alpha", year = "2025"),
            MediaItem(id = "3", title = "Beta", year = "2024")
        )

        assertEquals(items, deduplicateMediaSearchResults(items))
    }
}
