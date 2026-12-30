package app.hezi.player.data.tvbox

import org.json.JSONArray
import org.json.JSONObject

/** Normalizes common MacCMS JSON response envelopes without leaking JSON into domain code. */
internal object MacCmsJsonResponse {
    fun array(response: JSONObject, key: String): JSONArray {
        response.optJSONArray(key)?.let { return it }
        response.optJSONObject("data")?.optJSONArray(key)?.let { return it }
        if (key == "list") response.optJSONArray("data")?.let { return it }
        return JSONArray()
    }

    fun firstObject(response: JSONObject, key: String): JSONObject? =
        array(response, key).optJSONObject(0)
}
