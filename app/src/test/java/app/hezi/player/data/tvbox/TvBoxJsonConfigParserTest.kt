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
    }

    @Test
    fun acceptsWrappedSitesAndNumericTvBoxFlags() {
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
    fun rejectsUnsupportedTypesAndInvalidUrlsButKeepsValidSites() {
        val result = parser.parse(
            """{"sites":[
                {"name":"No scheme","api":"example.com/api"},
                {"name":"Unsupported","api":"https://unsupported.example/api","type":3},
                {"name":"Valid","api":"https://valid.example/api","type":1}
            ]}"""
        )

        assertEquals(listOf("Valid"), result.imported.map { it.name })
        assertEquals(2, result.rejected.size)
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
