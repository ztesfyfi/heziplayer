package app.hezi.player.data.tvbox

import kotlinx.coroutines.withTimeout

/**
 * Transport-neutral contract for an isolated TVBox JavaScript worker.
 *
 * Implementations must execute untrusted scripts outside the app process and
 * expose only host-mediated network requests. This interface alone is not a
 * sandbox; the production implementation must enforce the security boundary.
 */
interface TvBoxScriptRuntimeClient {
    suspend fun execute(request: TvBoxScriptRequest): TvBoxScriptResponse
}

enum class TvBoxScriptOperation {
    INITIALIZE,
    HOME,
    CATEGORY,
    SEARCH,
    DETAIL,
    PLAY_URL
}

data class TvBoxScriptRequest(
    val providerId: String,
    val script: String,
    val operation: TvBoxScriptOperation,
    /** Versioned JSON input; TVBox-specific serialization stays in data.tvbox. */
    val inputJson: String
)

data class TvBoxScriptResponse(
    /** JSON payload validated and normalized by the provider adapter. */
    val outputJson: String
)

data class TvBoxScriptRuntimeLimits(
    val maxScriptChars: Int = 256 * 1024,
    val maxInputChars: Int = 512 * 1024,
    val maxOutputChars: Int = 2 * 1024 * 1024,
    val operationTimeoutMs: Long = 15_000
) {
    init {
        require(maxScriptChars > 0)
        require(maxInputChars > 0)
        require(maxOutputChars > 0)
        require(operationTimeoutMs > 0)
    }
}

/**
 * Applies deterministic boundary checks around any runtime implementation.
 * A timeout cancels the coroutine; only an isolated worker implementation
 * that kills its process can provide a hard execution deadline.
 */
class BoundedTvBoxScriptRuntime(
    private val delegate: TvBoxScriptRuntimeClient,
    private val limits: TvBoxScriptRuntimeLimits = TvBoxScriptRuntimeLimits()
) : TvBoxScriptRuntimeClient {
    override suspend fun execute(request: TvBoxScriptRequest): TvBoxScriptResponse {
        require(request.providerId.isNotBlank()) { "TVBox provider ID is required" }
        require(request.script.isNotBlank()) { "TVBox script is empty" }
        require(request.script.length <= limits.maxScriptChars) { "TVBox script exceeds size limit" }
        require(request.inputJson.length <= limits.maxInputChars) { "TVBox input exceeds size limit" }

        val response = withTimeout(limits.operationTimeoutMs) {
            delegate.execute(request)
        }
        require(response.outputJson.length <= limits.maxOutputChars) {
            "TVBox runtime output exceeds size limit"
        }
        return response
    }
}

/** Deterministic test/development runtime. Never use to execute imported scripts. */
class FakeTvBoxScriptRuntime(
    private val handler: suspend (TvBoxScriptRequest) -> TvBoxScriptResponse
) : TvBoxScriptRuntimeClient {
    override suspend fun execute(request: TvBoxScriptRequest): TvBoxScriptResponse =
        handler(request)
}
