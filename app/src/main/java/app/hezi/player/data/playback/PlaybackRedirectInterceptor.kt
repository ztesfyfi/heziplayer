package app.hezi.player.data.playback

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Applies the same redirect boundary to every Media3 HTTP request, including manifests,
 * media segments, encryption keys and external subtitle resources.
 *
 * OkHttp's automatic redirects are disabled on the playback client; this interceptor
 * resolves and validates each hop before issuing the next request.
 */
internal class PlaybackRedirectInterceptor(
    private val maxRedirects: Int = MAX_REDIRECTS
) : Interceptor {
    init {
        require(maxRedirects >= 0) { "maxRedirects must not be negative" }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        var request = chain.request()
        var redirectCount = 0

        while (true) {
            val response = chain.proceed(request)
            if (response.code !in REDIRECT_CODES) return response

            val location = response.header("Location")
            if (location.isNullOrBlank()) {
                response.close()
                throw IOException("播放服务器重定向缺少 Location")
            }
            if (redirectCount >= maxRedirects) {
                response.close()
                throw IOException("播放服务器重定向次数超过 $maxRedirects 次")
            }

            val nextUrl = request.url.resolve(location)
            if (nextUrl == null ||
                (nextUrl.scheme != "http" && nextUrl.scheme != "https") ||
                nextUrl.username.isNotEmpty() || nextUrl.password.isNotEmpty()
            ) {
                response.close()
                throw IOException("播放服务器返回无效的重定向地址")
            }
            if (PlaybackRedirectPolicy.isHttpsDowngrade(request.url, nextUrl)) {
                response.close()
                throw IOException("已拒绝播放地址从 HTTPS 降级到 HTTP")
            }

            val nextRequest = request.newBuilder().url(nextUrl).apply {
                if (!PlaybackRedirectPolicy.sameOrigin(request.url, nextUrl)) {
                    PlaybackRedirectPolicy.SENSITIVE_HEADERS.forEach { header -> removeHeader(header) }
                }
            }.build()

            response.close()
            request = nextRequest
            redirectCount++
        }
    }

    private companion object {
        const val MAX_REDIRECTS = 3
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}

internal object PlaybackRedirectPolicy {
    val SENSITIVE_HEADERS = setOf(
        "Authorization",
        "Proxy-Authorization",
        "Cookie",
        "Cookie2",
        "Api-Key",
        "X-Api-Key",
        "X-Auth-Token",
        "X-Access-Token",
        "X-Amz-Security-Token",
        "X-Goog-Api-Key",
        "X-Subscription-Token"
    )

    fun sameOrigin(first: okhttp3.HttpUrl, second: okhttp3.HttpUrl): Boolean =
        first.scheme == second.scheme &&
            first.host.equals(second.host, ignoreCase = true) &&
            first.port == second.port

    fun isHttpsDowngrade(first: okhttp3.HttpUrl, second: okhttp3.HttpUrl): Boolean =
        first.isHttps && !second.isHttps
}
