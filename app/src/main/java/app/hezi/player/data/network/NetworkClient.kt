package app.hezi.player.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Shared HTTP client for remote media metadata and playlist requests.
 * Redirects are deliberately disabled so credentials and requests cannot be
 * forwarded to an unexpected host. Callers choose a strict response-size cap.
 */
class NetworkClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(true)
        .build()
) {
    suspend fun getText(
        address: String,
        maxBytes: Int,
        readTimeoutMs: Int? = null,
        accept: String = "*/*",
        userAgent: String = "HeziPlayer/0.1"
    ): String = withContext(Dispatchers.IO) {
        require(maxBytes > 0) { "maxBytes must be positive" }
        val uri = runCatching { URI(address) }.getOrNull()
        require(
            uri != null &&
                (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
                !uri.host.isNullOrBlank() &&
                uri.rawUserInfo.isNullOrBlank()
        ) { "远程地址必须是有效的 HTTP(S) URL，且不能包含账号密码" }

        val request = Request.Builder()
            .url(address)
            .get()
            .header("Accept", accept)
            .header("User-Agent", userAgent)
            .build()

        val requestClient = readTimeoutMs?.let { timeout ->
            client.newBuilder().readTimeout(timeout.toLong(), TimeUnit.MILLISECONDS).build()
        } ?: client
        requestClient.newCall(request).execute().use { response ->
            val status = response.code
            if (status in 300..399) {
                throw IOException("服务器返回重定向（HTTP $status），已拒绝跟随")
            }
            if (!response.isSuccessful) {
                throw IOException("远程请求失败（HTTP $status）")
            }
            val body = response.body ?: throw IOException("服务器返回空响应")
            if (body.contentLength() > maxBytes) {
                throw IOException("远程响应超过 ${maxBytes / (1024 * 1024)} MiB 限制")
            }
            body.byteStream().use { input ->
                val output = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (total + count > maxBytes) {
                        throw IOException("远程响应超过 ${maxBytes / (1024 * 1024)} MiB 限制")
                    }
                    output.write(buffer, 0, count)
                    total += count
                }
                output.toString(Charsets.UTF_8.name())
            }
        }
    }
}
