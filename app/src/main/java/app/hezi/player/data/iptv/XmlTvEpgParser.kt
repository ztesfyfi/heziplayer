package app.hezi.player.data.iptv

import android.util.Xml
import app.hezi.player.domain.model.EpgProgram
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class EpgGuide(
    val channelNames: Map<String, String>,
    val programmes: Map<String, List<EpgProgram>>
)

class XmlTvEpgParser {
    fun parse(xml: String): EpgGuide {
        require(xml.isNotBlank()) { "XMLTV 节目单为空" }
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            setInput(StringReader(xml))
        }
        val channelNames = linkedMapOf<String, String>()
        val programmes = linkedMapOf<String, MutableList<EpgProgram>>()
        var channelId: String? = null
        var channelName: String? = null
        var programme: ProgrammeBuilder? = null

        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "channel" -> {
                        channelId = parser.getAttributeValue(null, "id")?.trim()?.takeIf(String::isNotBlank)
                        channelName = null
                    }
                    "display-name" -> if (channelId != null) {
                        channelName = parser.nextText().trim().ifBlank { channelName.orEmpty() }
                    }
                    "programme" -> {
                        programme = ProgrammeBuilder(
                            channelId = parser.getAttributeValue(null, "channel")?.trim().orEmpty(),
                            startMs = parseXmlTvTime(parser.getAttributeValue(null, "start").orEmpty()),
                            endMs = parseXmlTvTime(parser.getAttributeValue(null, "stop").orEmpty())
                        )
                    }
                    "title" -> if (programme != null) {
                        programme?.title = parser.nextText().trim()
                    }
                    "desc" -> if (programme != null) {
                        programme?.description = parser.nextText().trim()
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "channel" -> {
                        val id = channelId
                        if (!id.isNullOrBlank() && !channelName.isNullOrBlank()) channelNames[id] = channelName.orEmpty()
                        channelId = null
                        channelName = null
                    }
                    "programme" -> {
                        val current = programme
                        if (current != null && current.channelId.isNotBlank() &&
                            current.startMs != null && current.endMs != null &&
                            current.endMs > current.startMs && current.title.isNotBlank()
                        ) {
                            programmes.getOrPut(current.channelId) { mutableListOf() }.add(
                                EpgProgram(
                                    channelId = current.channelId,
                                    title = current.title,
                                    startTimeMs = current.startMs,
                                    endTimeMs = current.endMs,
                                    description = current.description
                                )
                            )
                        }
                        programme = null
                    }
                }
            }
            parser.next()
        }

        return EpgGuide(
            channelNames = channelNames,
            programmes = programmes.mapValues { (_, values) -> values.sortedBy(EpgProgram::startTimeMs) }
        )
    }

    private fun parseXmlTvTime(value: String): Long? {
        val patterns = listOf(
            "yyyyMMddHHmmss Z",
            "yyyyMMddHHmmss"
        )
        patterns.forEach { pattern ->
            val formatter = SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val position = ParsePosition(0)
            val parsed = formatter.parse(value.trim(), position)
            if (parsed != null && position.index == value.trim().length) return parsed.time
        }
        return null
    }

    private data class ProgrammeBuilder(
        val channelId: String,
        val startMs: Long?,
        val endMs: Long?,
        var title: String = "",
        var description: String = ""
    )
}
