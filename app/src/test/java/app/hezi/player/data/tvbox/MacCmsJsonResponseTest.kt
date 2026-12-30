package app.hezi.player.data.tvbox

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class MacCmsJsonResponseTest {
    @Test
    fun readsTopLevelMacCmsArrays() {
        val response = JSONObject(
            """{"class":[{"type_id":"1","type_name":"电影"}],"list":[{"vod_id":"9"}]}"""
        )

        assertEquals("电影", MacCmsJsonResponse.array(response, "class").getJSONObject(0).getString("type_name"))
        assertEquals("9", MacCmsJsonResponse.firstObject(response, "list")?.getString("vod_id"))
    }

    @Test
    fun readsNestedDataObjectEnvelope() {
        val response = JSONObject(
            """{"code":1,"data":{"class":[{"type_id":"2","type_name":"电视剧"}],"list":[{"vod_id":"10"}]}}"""
        )

        assertEquals("电视剧", MacCmsJsonResponse.array(response, "class").getJSONObject(0).getString("type_name"))
        assertEquals("10", MacCmsJsonResponse.firstObject(response, "list")?.getString("vod_id"))
    }

    @Test
    fun acceptsDataArrayAsListEnvelope() {
        val response = JSONObject("""{"code":1,"data":[{"vod_id":"11"}]}""")

        assertNotNull(MacCmsJsonResponse.firstObject(response, "list"))
        assertEquals("11", MacCmsJsonResponse.firstObject(response, "list")?.getString("vod_id"))
    }
}
