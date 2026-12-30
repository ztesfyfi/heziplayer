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
    override suspend fun getTextResponse(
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
 * Shared HTTP client. USER_CONFIGURED is for explicitly entered endpoints such as
 * NAS/Docker/LAN servers. Redirects are deliberately disabled; every request is
 * validated against the DNS addresses OkHttp will actually connect to.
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

    suspend fun getTextResponse(
        address: String,
        maxBytes: Int,
        readTimeoutMs: Int? = null,
        accept: String = "*/*",
        userAgent: String = "HeziPlayer/0.1",
        accessPolicy: NetworkAccessPolicy = NetworkAccessPolicy.PUBLIC_ONLY,
        requestHeaders: Map<String, String> = emptyMap(),
        acceptedStatusCodes: Set<Int> = setOf(200)
    ): NetworkTextResponse {
        require(maxBytes > 0) { "maxBytes must be positive" }
        val uri = runCatching { URI(address) }.getOrNull()
        require(
            uri != null &&
                (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
                !uri.host.isNullOrBlank() &&
                uri.rawUserInfo.isNullOrBlank()
        ) { "远程地址必须是有效的 HTTP(S) URL，且不能包含账号密码" }

        val requestBuilder = Request.Builder()
            .url(address)
            .get()
            .header("Accept", accept)
            .header("User-Agent", userAgent)
        requestHeaders.forEach { (name, value) ->
            require(name.matches(Regex("[A-Za-z0-9-]{1,64}"))) { "无效的请求头名称" }
            require(value.length <= 4096 && !value.contains('\r') && !value.contains('\n')) {
                "无效的请求头值"
            }
            requestBuilder.header(name, value)
        }
        val requestClient = client.newBuilder()
            .dns(PolicyDns(accessPolicy))
            .apply { if (readTimeoutMs != null) readTimeout(readTimeoutMs.toLong(), TimeUnit.MILLISECONDS) }
            .build()

        return suspendCancellableCoroutine { continuation ->
            val call = requestClient.newCall(requestBuilder.build())
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, error: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val result = response.use { res ->
                            val status = res.code
                            if (status in 300..399 && status != 304) {
                                throw IOException("服务器返回重定向（HTTP $status），已拒绝跟随")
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
                        if (continuation.isActive) continuation.resume(result)
                    } catch (error: Throwable) {
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                }
            })
        }
    }
}

private class PolicyDns(
    private val policy: NetworkAccessPolicy,
    private val delegate: Dns = Dns.SYSTEM
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = delegate.lookup(hostname)
        if (addresses.isEmpty()) throw UnknownHostException("DNS 未返回地址：$hostname")
        val rejected = addresses.firstOrNull { !NetworkAddressPolicy.isAllowed(it, policy) }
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
