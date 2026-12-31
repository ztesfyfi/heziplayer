package app.hezi.player.data.network

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class NetworkAccessPolicy { PUBLIC_ONLY, USER_CONFIGURED }

/** HTTP response metadata needed by conditional subscription refresh. */
data class NetworkTextResponse(
    val statusCode: Int,
    val body: String?,
    val etag: String?,
    val lastModified: String?,
    val publishVersion: String?
)

interface NetworkTextClient {
    suspend fun getTextResponse(
        address: String,
        maxBytes: Int,
        readTimeoutMs: Int? = null,
        accept: String = "*/*",
        userAgent: String = "HeziPlayer/0.1",
        accessPolicy: NetworkAccessPolicy = NetworkAccessPolicy.PUBLIC_ONLY,
        requestHeaders: Map<String, String> = emptyMap(),
        acceptedStatusCodes: Set<Int> = setOf(200)
    ): NetworkTextResponse
}

/**
 * Shared HTTP client. Each redirect target is resolved and DNS-validated independently.
 * USER_CONFIGURED remains available for explicitly entered NAS/Docker/LAN endpoints.
 */
class NetworkClient internal constructor(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(true)
        .build(),
    private val dns: Dns = Dns.SYSTEM,
    private val addressAllowed: (InetAddress, NetworkAccessPolicy) -> Boolean = NetworkAddressPolicy::isAllowed
) : NetworkTextClient {
    suspend fun getText(
        address: String,
        maxBytes: Int,
        readTimeoutMs: Int? = null,
        accept: String = "*/*",
        userAgent: String = "HeziPlayer/0.1",
        accessPolicy: NetworkAccessPolicy = NetworkAccessPolicy.PUBLIC_ONLY
    ): String {
        val response = getTextResponse(
            address = address,
            maxBytes = maxBytes,
            readTimeoutMs = readTimeoutMs,
            accept = accept,
            userAgent = userAgent,
            accessPolicy = accessPolicy
        )
        if (response.statusCode !in 200..299) {
            throw IOException("远程请求失败（HTTP ${response.statusCode}）")
        }
        return response.body ?: throw IOException("服务器返回空响应")
    }

    override suspend fun getTextResponse(
        address: String,
        maxBytes: Int,
        readTimeoutMs: Int?,
        accept: String,
        userAgent: String,
        accessPolicy: NetworkAccessPolicy,
        requestHeaders: Map<String, String>,
        acceptedStatusCodes: Set<Int>
    ): NetworkTextResponse {
        require(maxBytes > 0) { "maxBytes must be positive" }
        require(requestHeaders.keys.none { it.equals("Host", true) || it.equals("Content-Length", true) }) {
            "不允许覆盖受保护的请求头"
        }
        requestHeaders.forEach { (name, value) ->
            require(name.matches(Regex("[A-Za-z0-9-]{1,64}"))) { "无效的请求头名称" }
            require(value.length <= 4096 && !value.contains('\r') && !value.contains('\n')) {
                "无效的请求头值"
            }
        }

        var currentUri = validateHttpUri(address)
        val headers = requestHeaders.toMutableMap()
        var redirectCount = 0
        val requestClient = client.newBuilder()
            .dns(PolicyDns(accessPolicy, dns, addressAllowed))
            .apply { if (readTimeoutMs != null) readTimeout(readTimeoutMs.toLong(), TimeUnit.MILLISECONDS) }
            .build()

        while (true) {
            val requestBuilder = Request.Builder()
                .url(currentUri.toString())
                .get()
                .header("Accept", accept)
                .header("User-Agent", userAgent)
            headers.forEach { (name, value) -> requestBuilder.header(name, value) }

            val response = executeOnce(requestClient.newCall(requestBuilder.build()))
            val status = response.code
            if (status in REDIRECT_CODES) {
                val location = response.header("Location")
                response.close()
                if (location.isNullOrBlank()) throw IOException("服务器重定向缺少 Location")
                if (redirectCount >= RedirectPolicy.MAX_REDIRECTS) throw IOException("服务器重定向次数超过 ${RedirectPolicy.MAX_REDIRECTS} 次")

                val nextUri = try {
                    validateHttpUri(currentUri.resolve(location).toString())
                } catch (error: IllegalArgumentException) {
                    throw IOException("服务器返回无效的重定向地址", error)
                }
                if (RedirectPolicy.isHttpsDowngrade(currentUri, nextUri)) {
                    throw IOException("已拒绝 HTTPS 降级到 HTTP 的重定向")
                }
                if (!RedirectPolicy.sameOrigin(currentUri, nextUri)) {
                    RedirectPolicy.stripSensitiveHeaders(headers)
                }
                currentUri = nextUri
                redirectCount++
                continue
            }

            return response.use { res ->
                if (status in 300..399 && status != 304) {
                    throw IOException("服务器返回不支持的重定向（HTTP $status）")
                }
                if (status !in acceptedStatusCodes) {
                    throw IOException("远程请求失败（HTTP $status）")
                }
                val text = if (status == 304) null else {
                    val body = res.body ?: throw IOException("服务器返回空响应")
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
                NetworkTextResponse(
                    statusCode = status,
                    body = text,
                    etag = res.header("ETag"),
                    lastModified = res.header("Last-Modified"),
                    publishVersion = res.header("X-MediaHub-Publish-Version")
                )
            }
        }
    }

    private suspend fun executeOnce(call: Call): Response =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, error: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (continuation.isActive) continuation.resume(response)
                    else response.close()
                }
            })
        }

    private fun validateHttpUri(value: String): URI {
        val uri = runCatching { URI(value) }.getOrNull()
        require(
            uri != null &&
                (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
                !uri.host.isNullOrBlank() &&
                uri.rawUserInfo.isNullOrBlank()
        ) { "远程地址必须是有效的 HTTP(S) URL，且不能包含账号密码" }
        return uri.normalize()
    }

    private companion object {
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}

private class PolicyDns(
    private val policy: NetworkAccessPolicy,
    private val delegate: Dns,
    private val addressAllowed: (InetAddress, NetworkAccessPolicy) -> Boolean
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = delegate.lookup(hostname)
        if (addresses.isEmpty()) throw UnknownHostException("DNS 未返回地址：$hostname")
        val rejected = addresses.firstOrNull { !addressAllowed(it, policy) }
        if (rejected != null) {
            throw UnknownHostException("目标地址不符合网络访问策略：$hostname -> ${rejected.hostAddress}")
        }
        return addresses
    }
}

internal object NetworkAddressPolicy {
    fun isAllowed(address: InetAddress, policy: NetworkAccessPolicy): Boolean {
        val bytes = address.address
        val ipv4 = when {
            address is Inet4Address -> bytes
            address is Inet6Address && isIpv4Mapped(bytes) -> bytes.copyOfRange(12, 16)
            else -> null
        }
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isMulticastAddress) return false
        if (ipv4 != null) {
            val a = ipv4[0].toInt() and 0xff
            val b = ipv4[1].toInt() and 0xff
            val c = ipv4[2].toInt() and 0xff
            if (a == 0 || a == 127 || a >= 224 || (a == 100 && b in 64..127) ||
                (a == 192 && b == 0 && c == 0) || (a == 192 && b == 0 && c == 2) ||
                (a == 198 && b in 18..19) || (a == 198 && b == 51 && c == 100) ||
                (a == 203 && b == 0 && c == 113) ||
                (a == 255 && b == 255 && c == 255 && (ipv4[3].toInt() and 0xff) == 255)
            ) return false
            val privateOrLinkLocal = a == 10 || (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) || (a == 169 && b == 254)
            return policy == NetworkAccessPolicy.USER_CONFIGURED || !privateOrLinkLocal
        }
        if (address is Inet6Address) {
            val first = bytes[0].toInt() and 0xff
            val second = bytes[1].toInt() and 0xff
            val uniqueLocal = (first and 0xfe) == 0xfc
            val documentation = first == 0x20 && second == 0x01 &&
                (bytes[2].toInt() and 0xff) == 0x0d && (bytes[3].toInt() and 0xff) == 0xb8
            val transition = (first == 0x20 && second == 0x01 && (bytes[2].toInt() and 0xff) == 0x00) ||
                (first == 0x20 && second == 0x02)
            val linkLocal = first == 0xfe && (second and 0xc0) == 0x80
            val siteLocal = first == 0xfe && (second and 0xc0) == 0xc0
            if (documentation || transition) return false
            if (policy == NetworkAccessPolicy.PUBLIC_ONLY && (uniqueLocal || linkLocal || siteLocal)) return false
            if (policy == NetworkAccessPolicy.USER_CONFIGURED && siteLocal) return false
        }
        return true
    }

    private fun isIpv4Mapped(bytes: ByteArray): Boolean =
        bytes.size == 16 && (0 until 10).all { bytes[it].toInt() == 0 } &&
            bytes[10].toInt() == -1 && bytes[11].toInt() == -1
}

/** Pure redirect rules are internal so security behavior can be regression-tested. */
internal object RedirectPolicy {
    const val MAX_REDIRECTS = 3
    private val sensitiveHeaders = setOf(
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

    fun sameOrigin(first: URI, second: URI): Boolean =
        first.scheme.equals(second.scheme, true) &&
            first.host.equals(second.host, true) &&
            effectivePort(first) == effectivePort(second)

    fun isHttpsDowngrade(first: URI, second: URI): Boolean =
        first.scheme.equals("https", true) && second.scheme.equals("http", true)

    fun stripSensitiveHeaders(headers: MutableMap<String, String>) {
        headers.keys.filter { it.lowercase() in sensitiveHeaders }.toList().forEach(headers::remove)
    }

    private fun effectivePort(uri: URI): Int =
        if (uri.port != -1) uri.port else if (uri.scheme.equals("https", true)) 443 else 80
}
