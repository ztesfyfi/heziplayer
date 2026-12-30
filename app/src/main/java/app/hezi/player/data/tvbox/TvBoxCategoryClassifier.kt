package app.hezi.player.data.tvbox

import app.hezi.player.domain.model.MediaKind

/** Best-effort classification for common Chinese TVBox category labels. */
internal fun classifyTvBoxCategory(name: String): MediaKind {
    val value = name.lowercase()
    return when {
        listOf("综艺", "真人秀").any(value::contains) -> MediaKind.VARIETY
        listOf("动漫", "动画", "番剧").any(value::contains) -> MediaKind.ANIME
        listOf("电视剧", "剧集", "连续剧", "短剧", "国产剧", "港台剧", "欧美剧",
            "海外剧", "韩剧", "日剧", "英剧", "泰剧", "网剧").any(value::contains) -> MediaKind.SERIES
        else -> MediaKind.MOVIE
    }
}
