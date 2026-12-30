package app.hezi.player.data.tvbox

import app.hezi.player.domain.model.MediaItem

/**
 * Merge duplicate titles across providers while preserving the first provider's result.
 * The comparison key is normalized title + year, matching the repository search policy.
 */
internal fun deduplicateMediaSearchResults(items: List<MediaItem>): List<MediaItem> =
    items.distinctBy { item ->
        "${item.title.trim().lowercase()}|${item.year.trim()}"
    }
