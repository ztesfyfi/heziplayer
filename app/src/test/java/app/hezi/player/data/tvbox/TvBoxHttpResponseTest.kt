package app.hezi.player.data.tvbox

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TvBoxHttpResponseTest {
    @Test
    fun readsUtf8ResponseWithinLimit() {
        val body = "频道列表-测试"
        assertEquals(
            body,
            readUtf8Limited(ByteArrayInputStream(body.toByteArray(Charsets.UTF_8)), 128)
        )
    }

    @Test
    fun rejectsResponseThatExceedsLimit() {
        val body = ByteArray(33) { 'x'.code.toByte() }
        assertThrows(TvBoxNetworkException::class.java) {
            readUtf8Limited(ByteArrayInputStream(body), 32)
        }
    }

    @Test
    fun rejectsNonPositiveLimit() {
        assertThrows(IllegalArgumentException::class.java) {
            readUtf8Limited(ByteArrayInputStream(byteArrayOf()), 0)
        }
    }
}
