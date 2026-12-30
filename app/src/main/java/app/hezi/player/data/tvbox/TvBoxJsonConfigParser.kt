package app.hezi.player.data.tvbox

import java.net.URI
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/**
 * Imports the common TVBox JSON site-list shape.
 *
 * A few config generators wrap the standard sites array in data; both forms
 * are accepted. TVBox flags are frequently serialized as 0/1 rather than
 * JSON booleans, so they are normalized here instead of silently defaulting.
 */
class TvBoxJsonConfigParser {
    fun parse(json: String): TvBoxConfigImportResult {
        val root = runCatching { JSONObject(json) }
            .getOrElse { throw IllegalArgumentException("配置不是有效的 JSON 对象", it) }
        val sites = root.optJSONArray("sites")
            ?: root.optJSONObject("data")?.optJSONArray("sites")
            ?: throw IllegalArgumentException("配置中没有 sites 数组")

        val imported = mutableListOf<TvBoxSiteConfig>()
        val rejected = mutableListOf<String>()
        for (index in 0 until sites.length()) {
            val site = sites.optJSONObject(index)
            if (site == null) {
                rejected += "第 ${index + 1} 个站点不是对象"
                continue
            }
            val name = site.optString("name").trim()
            val api = site.optString("api").trim()
            val id = site.optString("key").trim().ifBlank { stableId(api.ifBlank { "$name#$index" }) }
            val type = site.optInt("type", 1)
            val uri = runCatching { URI(api) }.getOrNull()
            val validUrl = uri != null &&
                (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
                !uri.host.isNullOrBlank() && uri.rawUserInfo.isNullOrBlank()

            when {
                name.isBlank() -> rejected += "第 ${index + 1} 个站点缺少 name"
                !validUrl -> rejected += "$name：api 必须是有效的 HTTP(S) 地址"
                type != 1 -> rejected += "$name：暂不支持站点类型 $type（当前仅支持 type=1 JSON API）"
                else -> imported += TvBoxSiteConfig(
                    id = id,
                    name = name,
                    api = api,
                    type = type,
                    searchable = site.flag("searchable", true),
                    quickSearch = site.flag("quickSearch", true),
                    enabled = site.flag("enabled", true)
                )
            }
        }
        if (imported.isEmpty()) {
            throw IllegalArgumentException(rejected.firstOrNull() ?: "配置中没有可用的 JSON API 站点")
        }
        return TvBoxConfigImportResult(imported.distinctBy { it.id }, rejected)
    }

    private fun JSONObject.flag(key: String, default: Boolean): Boolean {
        if (!has(key) || isNull(key)) return default
        return when (val value = opt(key)) {
            is Boolean -> value
            is Number -> value.toInt() != 0
            is String -> when (value.trim().lowercase()) {
                "1", "true", "yes", "on" -> true
                "0", "false", "no", "off", "" -> false
                else -> default
            }
            else -> default
        }
    }

    private fun stableId(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }
}
