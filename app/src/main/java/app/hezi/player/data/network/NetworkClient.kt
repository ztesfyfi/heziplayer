package app.hezi.player.data.network

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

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
    ): String {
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

        return suspendCancellableCoroutine { continuation ->
            val call = requestClient.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, error: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val text = response.use { result ->
                            val status = result.code
                            if (status in 300..399) {
                                throw IOException("服务器返回重定向（HTTP $status），已拒绝跟随")
                            }
                            if (!result.isSuccessful) {
                                throw IOException("远程请求失败（HTTP $status）")
                            }
                            val body = result.body ?: throw IOException("服务器返回空响应")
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
                        if (continuation.isActive) continuation.resume(text)
                    } catch (error: Throwable) {
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                }
            })
        }
    }
}
