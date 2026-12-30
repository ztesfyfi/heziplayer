package app.hezi.player.data.tvbox

import app.hezi.player.domain.model.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Test

class TvBoxCategoryClassifierTest {
    @Test
    fun classifiesMovieCategories() {
        assertEquals(MediaKind.MOVIE, classifyTvBoxCategory("电影"))
        assertEquals(MediaKind.MOVIE, classifyTvBoxCategory("动作片"))
    }

    @Test
    fun classifiesCommonSeriesRegions() {
        listOf("电视剧", "国产剧", "港台剧", "欧美剧", "韩剧", "日剧", "短剧").forEach { label ->
            assertEquals(label, MediaKind.SERIES, classifyTvBoxCategory(label))
        }
    }

    @Test
    fun classifiesAnimeAndVariety() {
        assertEquals(MediaKind.ANIME, classifyTvBoxCategory("日本动漫"))
        assertEquals(MediaKind.VARIETY, classifyTvBoxCategory("综艺"))
    }
}
