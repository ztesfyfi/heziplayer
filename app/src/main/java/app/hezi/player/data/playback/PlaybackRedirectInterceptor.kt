package app.hezi.player.data.playback

import java.io.IOException
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Applies the configured stream headers only to the stream's origin (sensitive headers)
 * and safe headers to external hosts. The same policy covers manifests, segments, keys,
 * and subtitle requests because they all use the Media3 OkHttp DataSource.
 */
internal class PlaybackRedirectInterceptor(
    private val streamOrigin: HttpUrl,
    private val streamHeaders: Map<String, String>,
    private val maxRedirects: Int = MAX_REDIRECTS
) : Interceptor {
    init {
        require(maxRedirects >= 0) { "maxRedirects must not be negative" }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        var request = applyStreamHeaders(chain.request())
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

            response.close()
            request = applyStreamHeaders(request.newBuilder().url(nextUrl).build())
            redirectCount++
        }
    }

    private fun applyStreamHeaders(request: okhttp3.Request): okhttp3.Request {
        val sameAsStreamOrigin = PlaybackRedirectPolicy.sameOrigin(streamOrigin, request.url)
        return request.newBuilder().apply {
            streamHeaders.forEach { (name, value) ->
                if (sameAsStreamOrigin || name.lowercase() !in PlaybackRedirectPolicy.SENSITIVE_HEADERS) {
                    header(name, value)
                } else {
                    removeHeader(name)
                }
            }
        }.build()
    }

    private companion object {
        const val MAX_REDIRECTS = 3
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}

internal object PlaybackRedirectPolicy {
    val SENSITIVE_HEADERS = setOf(
        "authorization",
        "proxy-authorization",
        "cookie",
        "cookie2",
        "api-key",
        "x-api-key",
        "x-auth-token",
        "x-access-token",
        "x-amz-security-token",
        "x-goog-api-key",
        "x-subscription-token"
    )

    fun sameOrigin(first: HttpUrl, second: HttpUrl): Boolean =
        first.scheme == second.scheme &&
            first.host.equals(second.host, ignoreCase = true) &&
            first.port == second.port

    fun isHttpsDowngrade(first: HttpUrl, second: HttpUrl): Boolean =
        first.isHttps && !second.isHttps
}
