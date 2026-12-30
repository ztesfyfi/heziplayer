package app.hezi.player.data.iptv

import app.hezi.player.domain.model.IptvGroup

/**
 * Conservative XMLTV matching: only unique normalized display-name matches are
 * applied. Explicit tvg-id values are always preserved and ambiguous names are
 * deliberately left unmatched to avoid showing another channel's programme.
 */
object EpgChannelMatcher {
    fun attachMissingIds(groups: List<IptvGroup>, channelNames: Map<String, String>): List<IptvGroup> {
        val idsByName = channelNames.entries
            .mapNotNull { (id, name) ->
                val normalized = normalize(name)
                if (id.isBlank() || normalized.isBlank()) null else normalized to id
            }
            .groupBy({ it.first }, { it.second })

        val uniqueIds = idsByName.mapNotNull { (name, ids) ->
            val distinct = ids.distinct()
            if (distinct.size == 1) name to distinct.single() else null
        }.toMap()

        return groups.map { group ->
            group.copy(channels = group.channels.map { channel ->
                if (!channel.epgChannelId.isNullOrBlank()) {
                    channel
                } else {
                    val matchedId = uniqueIds[normalize(channel.name)]
                    if (matchedId == null) channel else channel.copy(epgChannelId = matchedId)
                }
            })
        }
    }

    private fun normalize(value: String): String = value
        .lowercase()
        .filter(Char::isLetterOrDigit)
}
