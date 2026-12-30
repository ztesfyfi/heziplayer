package app.hezi.player.data.tvbox

import java.net.URI
import java.security.MessageDigest
import org.json.JSONObject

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
            val ext = site.opt("ext")?.takeUnless { it == JSONObject.NULL }?.let {
                if (it is String) it else it.toString()
            }?.takeIf(String::isNotBlank)
            val jar = site.optString("jar").takeIf(String::isNotBlank)
            val uri = runCatching { URI(api) }.getOrNull()
            val validUrl = uri != null &&
                (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
                !uri.host.isNullOrBlank() && uri.rawUserInfo.isNullOrBlank()

            when {
                name.isBlank() -> rejected += "第 ${index + 1} 个站点缺少 name"
                !validUrl -> rejected += "$name：api 必须是有效的 HTTP(S) 地址"
                else -> {
                    val runtime = classify(type, api, jar)
                    imported += TvBoxSiteConfig(
                        id = id,
                        name = name,
                        api = api,
                        type = type,
                        searchable = site.flag("searchable", true),
                        quickSearch = site.flag("quickSearch", true),
                        enabled = site.flag("enabled", true) && runtime == TvBoxRuntimeKind.MACCMS_JSON,
                        runtimeKind = runtime,
                        ext = ext,
                        jar = jar,
                        unsupportedReason = when (runtime) {
                            TvBoxRuntimeKind.JAVASCRIPT -> "已识别 JavaScript API；安全运行环境尚未实现"
                            TvBoxRuntimeKind.SPIDER_JAR -> "已识别 Spider/JAR；出于安全原因暂不执行外部字节码"
                            TvBoxRuntimeKind.UNSUPPORTED -> "站点类型 $type 暂不支持"
                            TvBoxRuntimeKind.MACCMS_JSON -> null
                        }
                    )
                }
            }
        }
        if (imported.isEmpty()) {
            throw IllegalArgumentException(rejected.firstOrNull() ?: "配置中没有可识别的站点")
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

    private fun classify(type: Int, api: String, jar: String?): TvBoxRuntimeKind {
        val apiPath = runCatching { URI(api).path.orEmpty() }.getOrDefault(api).lowercase()
        return when {
            !jar.isNullOrBlank() || apiPath.endsWith(".jar") || type == 3 ->
                TvBoxRuntimeKind.SPIDER_JAR
            apiPath.endsWith(".js") || type == 2 ->
                TvBoxRuntimeKind.JAVASCRIPT
            type == 1 -> TvBoxRuntimeKind.MACCMS_JSON
            else -> TvBoxRuntimeKind.UNSUPPORTED
        }
    }

    private fun stableId(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }
}
