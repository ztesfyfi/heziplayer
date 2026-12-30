package app.hezi.player.data.tvbox

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.net.HttpURLConnection
import java.net.URL

class MacCmsJsonTvBoxProvider(
    private val config: TvBoxSiteConfig,
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 15_000
) : TvBoxProvider {
    override val providerId: String = config.id
    override val displayName: String = config.name

    override suspend fun loadCategories(): List<TvBoxCategory> {
        val response = request(mapOf("ac" to "list"))
        val categories = MacCmsJsonResponse.array(response, "class")
        return buildList {
            for (index in 0 until categories.length()) {
                val row = categories.optJSONObject(index) ?: continue
                val id = row.optString("type_id")
                val name = row.optString("type_name")
                if (id.isNotBlank() && name.isNotBlank()) add(TvBoxCategory(id, name))
            }
        }
    }

    override suspend fun loadCategory(categoryId: String, page: Int): List<TvBoxVod> {
        require(categoryId.isNotBlank()) { "分类 ID 不能为空" }
        val response = request(mapOf("ac" to "list", "t" to categoryId, "pg" to page.coerceAtLeast(1).toString()))
        return parseVodList(MacCmsJsonResponse.array(response, "list"))
    }

    override suspend fun search(keyword: String): List<TvBoxVod> {
        if (!config.searchable || keyword.isBlank()) return emptyList()
        val response = request(mapOf("ac" to "detail", "wd" to keyword.trim()))
        return parseVodList(MacCmsJsonResponse.array(response, "list"))
    }

    override suspend fun loadDetail(vodId: String): TvBoxVodDetail {
        require(vodId.isNotBlank()) { "影片 ID 不能为空" }
        val response = request(mapOf("ac" to "detail", "ids" to vodId))
        val row = MacCmsJsonResponse.firstObject(response, "list")
            ?: throw TvBoxParseException("站点没有返回影片详情")
        val id = row.optString("vod_id", vodId)
        val title = row.optString("vod_name").ifBlank { "未命名内容" }
        val sources = parsePlaySources(
            row.optString("vod_play_from"),
            row.optString("vod_play_url")
        )
        return TvBoxVodDetail(
            id = id,
            name = title,
            poster = row.optString("vod_pic").takeIf(String::isNotBlank),
            content = row.optString("vod_content"),
            year = row.optString("vod_year").takeIf(String::isNotBlank),
            director = row.optString("vod_director").takeIf(String::isNotBlank),
            actor = row.optString("vod_actor").takeIf(String::isNotBlank),
            genre = row.optString("vod_class").takeIf(String::isNotBlank),
            playSources = sources
        )
    }

    override suspend fun loadPlayUrl(flag: String, playId: String): TvBoxPlayResult {
        val candidate = playId.trim()
        val uri = Uri.parse(candidate)
        if ((uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) && !uri.host.isNullOrBlank()) {
            return TvBoxPlayResult(candidate)
        }
        throw UnsupportedOperationException(
            "该站点返回的是解析标识（线路：$flag），尚未配置对应解析器；不会把解析标识误当成视频直链。"
        )
    }

    private suspend fun request(parameters: Map<String, String>): JSONObject = withContext(Dispatchers.IO) {
        val baseUri = runCatching { URI(config.api) }.getOrNull()
        require(
            baseUri != null &&
                (baseUri.scheme.equals("http", true) || baseUri.scheme.equals("https", true)) &&
                !baseUri.host.isNullOrBlank() &&
                baseUri.rawUserInfo.isNullOrBlank()
        ) { "站点 API 必须是有效的 HTTP(S) 地址，且不能包含账号密码" }
        val builder = Uri.parse(config.api).buildUpon()
        parameters.forEach { (key, value) -> builder.appendQueryParameter(key, value) }
        val connection = (URL(builder.build().toString()).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "HeziPlayer/0.1")
            // Do not follow redirects to unrelated hosts or local network endpoints.
            instanceFollowRedirects = false
        }
        try {
            val status = connection.responseCode
            if (status in 300..399) {
                throw TvBoxNetworkException("站点返回重定向（HTTP $status），为保护网络安全已拒绝跟随")
            }
            if (status !in 200..299) {
                throw TvBoxNetworkException("站点请求失败（HTTP $status）")
            }
            val declaredLength = connection.getHeaderFieldLong("Content-Length", -1L)
            if (declaredLength > MAX_RESPONSE_BYTES) {
                throw TvBoxNetworkException("站点响应超过 8 MiB，已拒绝读取")
            }
            val body = connection.inputStream.use { readUtf8Limited(it, MAX_RESPONSE_BYTES) }
            runCatching { JSONObject(body) }
                .getOrElse { throw TvBoxParseException("站点返回内容不是有效 JSON", it) }
        } catch (error: TvBoxNetworkException) {
            throw error
        } catch (error: IOException) {
            throw TvBoxNetworkException("无法连接站点：${error.message ?: "网络异常"}", error)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseVodList(rows: JSONArray): List<TvBoxVod> = buildList {
        for (index in 0 until rows.length()) {
            val row = rows.optJSONObject(index) ?: continue
            val id = row.optString("vod_id")
            val name = row.optString("vod_name")
            if (id.isBlank() || name.isBlank()) continue
            add(
                TvBoxVod(
                    id = id,
                    name = name,
                    poster = row.optString("vod_pic").takeIf(String::isNotBlank),
                    remarks = row.optString("vod_remarks").takeIf(String::isNotBlank),
                    year = row.optString("vod_year").takeIf(String::isNotBlank)
                )
            )
        }
    }

    private fun parsePlaySources(flagsValue: String, urlsValue: String): List<TvBoxPlaySource> {
        if (flagsValue.isBlank() || urlsValue.isBlank()) return emptyList()
        val flags = flagsValue.split("\$\$\$")
        val sourceBlocks = urlsValue.split("\$\$\$")
        return flags.mapIndexedNotNull { index, flag ->
            val block = sourceBlocks.getOrNull(index).orEmpty()
            val episodes = block.split("#").mapIndexedNotNull { episodeIndex, raw ->
                val pair = raw.split("\$", limit = 2)
                if (pair.size != 2 || pair[1].isBlank()) null
                else TvBoxEpisode(
                    name = pair[0].ifBlank { "第 ${episodeIndex + 1} 集" },
                    playId = pair[1].trim()
                )
            }
            if (episodes.isEmpty()) null else TvBoxPlaySource(flag.ifBlank { "线路 ${index + 1}" }, episodes)
        }
    }

    private companion object {
        const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024
    }
}

class TvBoxNetworkException(message: String, cause: Throwable? = null) : IOException(message, cause)
class TvBoxParseException(message: String, cause: Throwable? = null) : Exception(message, cause)
