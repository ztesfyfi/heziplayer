package app.hezi.player.data.iptv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.junit.Test

@RunWith(RobolectricTestRunner::class)
class XmlTvEpgParserTest {
    private val parser = XmlTvEpgParser()

    @Test
    fun parsesChannelNamesAndSortedProgrammeSchedule() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <channel id="cctv1"><display-name>央视综合</display-name></channel>
              <programme channel="cctv1" start="20261230130000 +0000" stop="20261230140000 +0000">
                <title>午间新闻</title><desc>新闻节目</desc>
              </programme>
              <programme channel="cctv1" start="20261230120000 +0000" stop="20261230130000 +0000">
                <title>新闻直播间</title>
              </programme>
            </tv>
        """.trimIndent()

        val guide = parser.parse(xml)
        val schedule = guide.programmes.getValue("cctv1")

        assertEquals("央视综合", guide.channelNames["cctv1"])
        assertEquals(listOf("新闻直播间", "午间新闻"), schedule.map { it.title })
        assertEquals("新闻节目", schedule.last().description)
        assertTrue(schedule.first().endTimeMs > schedule.first().startTimeMs)
    }

    @Test
    fun ignoresInvalidProgrammeTimesAndMissingTitles() {
        val xml = """
            <tv>
              <programme channel="x" start="bad" stop="bad"><title>错误时间</title></programme>
              <programme channel="x" start="20261230120000 +0000" stop="20261230130000 +0000"></programme>
            </tv>
        """.trimIndent()

        assertTrue(parser.parse(xml).programmes.isEmpty())
    }

    @Test
    fun rejectsEmptyXmlTv() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            parser.parse("")
        }
    }
}
