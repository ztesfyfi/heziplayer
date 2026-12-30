package app.hezi.player.domain.repository

import app.hezi.player.domain.model.Episode
import app.hezi.player.domain.model.MediaCategory
import app.hezi.player.domain.model.MediaDetail
import app.hezi.player.domain.model.MediaItem
import app.hezi.player.domain.model.MediaKind
import app.hezi.player.domain.model.PlaySource
import app.hezi.player.domain.model.PlaybackUrl

/**
 * Deterministic sample data for UI development and device validation.
 * Replace this binding with a real repository when source integration begins.
 */
class FakeMediaRepository : MediaRepository {
    private val items = listOf(
        MediaItem("demo-movie-1", "星际远航", "科幻 · 冒险", year = "2025", score = "8.6"),
        MediaItem("demo-series-1", "城市边界", "剧情 · 悬疑", year = "2024", score = "8.2", kind = MediaKind.SERIES),
        MediaItem("demo-anime-1", "风之旅人", "动画 · 奇幻", year = "2025", score = "9.0", kind = MediaKind.ANIME),
        MediaItem("demo-movie-2", "最后一封信", "剧情 · 爱情", year = "2023", score = "7.9")
    )

    override suspend fun getHomeSections(): List<MediaSection> = listOf(
        MediaSection("continue", "继续观看", items.take(2)),
        MediaSection("recent", "最近更新", items),
        MediaSection("recommended", "为你推荐", items.reversed())
    )

    override suspend fun getCategories(): List<MediaCategory> = listOf(
        MediaCategory("movie", "电影", MediaKind.MOVIE),
        MediaCategory("series", "剧集", MediaKind.SERIES),
        MediaCategory("anime", "动漫", MediaKind.ANIME),
        MediaCategory("variety", "综艺", MediaKind.VARIETY)
    )

    override suspend fun getCategoryItems(categoryId: String, page: Int): List<MediaItem> =
        when (categoryId) {
            "movie" -> items.filter { it.kind == MediaKind.MOVIE }
            "series" -> items.filter { it.kind == MediaKind.SERIES }
            "anime" -> items.filter { it.kind == MediaKind.ANIME }
            "variety" -> items.filter { it.kind == MediaKind.VARIETY }
            else -> emptyList()
        }

    override suspend fun search(keyword: String): List<MediaItem> =
        if (keyword.isBlank()) emptyList()
        else items.filter { it.title.contains(keyword, ignoreCase = true) ||
            it.subtitle.contains(keyword, ignoreCase = true) }

    override suspend fun getDetail(itemId: String): MediaDetail? {
        val item = items.firstOrNull { it.id == itemId } ?: return null
        val episodes = (1..12).map { number ->
            Episode("${item.id}-episode-$number", "第 $number 集", number, "demo-source")
        }
        return MediaDetail(
            media = item,
            directors = listOf("示例导演"),
            actors = listOf("示例演员甲", "示例演员乙"),
            genres = item.subtitle.split(" · "),
            duration = "约 45 分钟",
            playSources = listOf(PlaySource("demo-source", "示例线路", episodes))
        )
    }

    override suspend fun resolvePlaybackUrl(episodeId: String): PlaybackUrl =
        PlaybackUrl("https://example.invalid/demo.m3u8")
}
