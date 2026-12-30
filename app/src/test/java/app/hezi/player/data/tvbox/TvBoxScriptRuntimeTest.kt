package app.hezi.player.data.tvbox

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TvBoxScriptRuntimeTest {
    private fun request(
        script: String = "function home(){ return []; }",
        input: String = "{}"
    ) = TvBoxScriptRequest(
        providerId = "test-site",
        script = script,
        operation = TvBoxScriptOperation.HOME,
        inputJson = input
    )

    @Test
    fun forwardsOperationAndReturnsFakeResponse(): Unit = runBlocking {
        val runtime = BoundedTvBoxScriptRuntime(
            FakeTvBoxScriptRuntime { call ->
                assertEquals(TvBoxScriptOperation.HOME, call.operation)
                assertEquals("test-site", call.providerId)
                TvBoxScriptResponse("""{"list":[]}""")
            }
        )

        assertEquals("""{"list":[]}""", runtime.execute(request()).outputJson)
    }

    @Test
    fun rejectsOversizedScriptBeforeCallingRuntime(): Unit = runBlocking {
        val calls = AtomicInteger()
        val runtime = BoundedTvBoxScriptRuntime(
            FakeTvBoxScriptRuntime {
                calls.incrementAndGet()
                TvBoxScriptResponse("{}")
            },
            TvBoxScriptRuntimeLimits(maxScriptChars = 8)
        )

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { runtime.execute(request(script = "0123456789")) }
        }
        assertEquals(0, calls.get())
    }

    @Test
    fun rejectsOversizedInputBeforeCallingRuntime(): Unit = runBlocking {
        val runtime = BoundedTvBoxScriptRuntime(
            FakeTvBoxScriptRuntime { TvBoxScriptResponse("{}") },
            TvBoxScriptRuntimeLimits(maxInputChars = 2)
        )

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { runtime.execute(request(input = """{"x":1}""")) }
        }
    }

    @Test
    fun rejectsOversizedRuntimeOutput(): Unit = runBlocking {
        val runtime = BoundedTvBoxScriptRuntime(
            FakeTvBoxScriptRuntime { TvBoxScriptResponse("12345") },
            TvBoxScriptRuntimeLimits(maxOutputChars = 4)
        )

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { runtime.execute(request()) }
        }
    }

    @Test
    fun appliesOperationDeadline(): Unit = runBlocking {
        val runtime = BoundedTvBoxScriptRuntime(
            FakeTvBoxScriptRuntime {
                delay(200)
                TvBoxScriptResponse("{}")
            },
            TvBoxScriptRuntimeLimits(operationTimeoutMs = 20)
        )

        assertThrows(kotlinx.coroutines.TimeoutCancellationException::class.java) {
            runBlocking { runtime.execute(request()) }
        }
    }

    @Test
    fun preservesCancellation(): Unit = runBlocking {
        val runtime = BoundedTvBoxScriptRuntime(
            FakeTvBoxScriptRuntime { throw CancellationException("cancelled") }
        )

        assertThrows(CancellationException::class.java) {
            runBlocking { runtime.execute(request()) }
        }
    }
}
