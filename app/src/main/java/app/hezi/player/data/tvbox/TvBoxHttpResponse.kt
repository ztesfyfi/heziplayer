package app.hezi.player.data.tvbox

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

/** Reads an HTTP body with a hard byte ceiling, including chunked responses. */
internal fun readUtf8Limited(input: InputStream, maxBytes: Int): String {
    require(maxBytes > 0) { "maxBytes must be positive" }
    val output = ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
    val buffer = ByteArray(8 * 1024)
    var total = 0
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        if (total + count > maxBytes) {
            throw TvBoxNetworkException("站点响应超过允许大小（" + (maxBytes / (1024 * 1024)) + " MiB）")
        }
        output.write(buffer, 0, count)
        total += count
    }
    return output.toString(StandardCharsets.UTF_8.name())
}
