package app.hezi.player.data.tvbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TvBoxJsonConfigParserTest {
    private val parser = TvBoxJsonConfigParser()

    @Test
    fun importsSupportedHttpAndHttpsSites() {
        val result = parser.parse(
            """{"sites":[
                {"key":"secure","name":"Secure","api":"https://secure.example/api.php/provide/vod/"},
                {"key":"legacy","name":"Legacy","api":"http://legacy.example/api.php/provide/vod/"}
            ]}"""
        )
        assertEquals(listOf("secure", "legacy"), result.imported.map { it.id })
        assertTrue(result.rejected.isEmpty())
        assertEquals(2, result.runnableCount)
    }

    @Test
    fun acceptsWrappedSitesAndNumericFlags() {
        val result = parser.parse(
            """{"data":{"sites":[
                {"key":"wrapped","name":"Wrapped","api":"https://wrapped.example/api","type":"1",
                 "searchable":0,"quickSearch":"0","enabled":1},
                {"key":"defaults","name":"Defaults","api":"https://defaults.example/api"}
            ]}}"""
        )
        assertEquals(2, result.imported.size)
        assertFalse(result.imported[0].searchable)
        assertFalse(result.imported[0].quickSearch)
        assertTrue(result.imported[0].enabled)
        assertTrue(result.imported[1].searchable)
        assertTrue(result.imported[1].quickSearch)
        assertTrue(result.imported[1].enabled)
    }

    @Test
    fun recognizesJavascriptSpiderAndJarWithoutExecutingThem() {
        val result = parser.parse(
            """{"sites":[
                {"key":"js","name":"JS API","api":"https://example.com/provider.js","type":1},
                {"key":"spider","name":"Spider","api":"https://example.com/spider","type":3,"ext":"https://example.com/ext.json"},
                {"key":"jar","name":"Jar Spider","api":"https://example.com/api","type":1,"jar":"https://example.com/spider.jar"}
            ]}"""
        )
        assertEquals(
            listOf(TvBoxRuntimeKind.JAVASCRIPT, TvBoxRuntimeKind.SPIDER_JAR, TvBoxRuntimeKind.SPIDER_JAR),
            result.imported.map { it.runtimeKind }
        )
        assertTrue(result.imported.none { it.enabled })
        assertEquals(0, result.runnableCount)
        assertEquals(3, result.pendingRuntimeCount)
        assertTrue(result.imported.all { !it.unsupportedReason.isNullOrBlank() })
        assertEquals("https://example.com/ext.json", result.imported[1].ext)
        assertEquals("https://example.com/spider.jar", result.imported[2].jar)
    }

    @Test
    fun rejectsUnsupportedTypesAndInvalidUrlsButKeepsValidSites() {
        val result = parser.parse(
            """{"sites":[
                {"name":"No scheme","api":"example.com/api"},
                {"name":"Unsupported","api":"https://unsupported.example/api","type":9},
                {"name":"Valid","api":"https://valid.example/api","type":1}
            ]}"""
        )
        assertEquals(listOf("Unsupported", "Valid"), result.imported.map { it.name })
        assertEquals(TvBoxRuntimeKind.UNSUPPORTED, result.imported.first().runtimeKind)
        assertFalse(result.imported.first().enabled)
        assertEquals(1, result.rejected.size)
    }

    @Test
    fun generatesStableIdsAndDeduplicatesById() {
        val json = """{"sites":[
            {"name":"Same","api":"https://same.example/api"},
            {"name":"Same duplicate","api":"https://same.example/api"}
        ]}"""
        val first = parser.parse(json).imported
        val second = parser.parse(json).imported
        assertEquals(1, first.size)
        assertEquals(first.single().id, second.single().id)
        assertFalse(first.single().id.isBlank())
    }

    @Test
    fun rejectsEmptyOrMalformedConfiguration() {
        assertThrows(IllegalArgumentException::class.java) { parser.parse("{}") }
        assertThrows(IllegalArgumentException::class.java) { parser.parse("""{"sites":[]}""") }
        assertThrows(IllegalArgumentException::class.java) { parser.parse("not-json") }
    }
}
