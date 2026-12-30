package app.hezi.player.data.tvbox

import androidx.room.withTransaction
import app.hezi.player.data.local.HeziDatabase
import app.hezi.player.data.local.entity.ConfigSnapshotEntity
import app.hezi.player.data.local.entity.ConfigSubscriptionEntity
import app.hezi.player.data.local.entity.TvBoxSiteEntity
import app.hezi.player.data.network.NetworkAccessPolicy
import app.hezi.player.data.network.NetworkTextClient
import app.hezi.player.domain.local.SavedTvBoxSite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.net.URI
import java.security.MessageDigest
import java.util.UUID

sealed interface SubscriptionRefreshResult {
    data class Updated(val sourceCount: Int, val version: String?) : SubscriptionRefreshResult
    data object NotModified : SubscriptionRefreshResult
    data class Failed(val message: String) : SubscriptionRefreshResult
}

/**
 * Owns only sites linked to one ConfigSubscription. A successful 200 response
 * atomically replaces that subscription's sites and stores its immutable payload
 * snapshot. A failure never changes the last good site set or snapshot.
 */
class MediaHubSubscriptionRepository(
    private val database: HeziDatabase,
    private val networkClient: NetworkTextClient,
    private val parser: TvBoxJsonConfigParser,
    private val maxConcurrentRefreshes: Int = MAX_CONCURRENT_REFRESHES,
    private val refreshTimeoutMs: Long = REFRESH_TIMEOUT_MS
) {
    init {
        require(maxConcurrentRefreshes > 0) { "maxConcurrentRefreshes must be positive" }
        require(refreshTimeoutMs > 0) { "refreshTimeoutMs must be positive" }
    }
    private val subscriptions get() = database.configSubscriptionDao()
    private val snapshots get() = database.configSnapshotDao()
    private val sites get() = database.tvBoxSiteDao()

    fun observeSubscriptions(): Flow<List<ConfigSubscriptionEntity>> = subscriptions.observeAll()

    fun observeSites(subscriptionId: String): Flow<List<SavedTvBoxSite>> =
        sites.observeAll().map { rows ->
            rows.filter { it.subscriptionId == subscriptionId }.map(TvBoxSiteEntity::toSavedSite)
        }

    suspend fun addSubscription(name: String, address: String): ConfigSubscriptionEntity {
        val safeName = name.trim()
        require(safeName.isNotEmpty() && safeName.length <= 120) { "订阅名称长度必须为 1-120 个字符" }
        validateSubscriptionUrl(address)
        val now = System.currentTimeMillis()
        val entity = ConfigSubscriptionEntity(
            id = UUID.randomUUID().toString(),
            name = safeName,
            url = address.trim(),
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        subscriptions.upsert(entity)
        return entity
    }

    suspend fun setEnabled(subscriptionId: String, enabled: Boolean) {
        subscriptions.setEnabled(subscriptionId, enabled, System.currentTimeMillis())
    }

    suspend fun removeSubscription(subscriptionId: String) {
        database.withTransaction {
            sites.removeForSubscription(subscriptionId)
            subscriptions.remove(subscriptionId)
        }
    }

    /**
     * Refresh enabled subscriptions concurrently but with a strict upper bound.
     * A slow or unavailable endpoint is isolated and cannot delay every other
     * subscription indefinitely.
     */
    suspend fun refreshEnabled(): Map<String, SubscriptionRefreshResult> {
        val enabled = subscriptions.getEnabled()
        if (enabled.isEmpty()) return emptyMap()
        val semaphore = Semaphore(permits = maxConcurrentRefreshes)
        return supervisorScope {
            enabled.map { subscription ->
                async {
                    semaphore.withPermit {
                        try {
                            subscription.id to withTimeout(refreshTimeoutMs) {
                                refresh(subscription.id)
                            }
                        } catch (_: TimeoutCancellationException) {
                            // refresh() rethrows cancellation so the timeout can cancel its HTTP call.
                            runCatching {
                                subscriptions.markError(
                                    id = subscription.id,
                                    error = "timeout",
                                    updatedAt = System.currentTimeMillis()
                                )
                            }
                            subscription.id to SubscriptionRefreshResult.Failed(
                                "订阅刷新超时，已保留上次成功配置"
                            )
                        }
                    }
                }
            }.awaitAll().toMap()
        }
    }

    suspend fun refresh(subscriptionId: String): SubscriptionRefreshResult {
        val subscription = subscriptions.getById(subscriptionId)
            ?: return SubscriptionRefreshResult.Failed("订阅不存在")
        if (!subscription.enabled) return SubscriptionRefreshResult.Failed("订阅已停用")

        return try {
            val headers = buildMap {
                subscription.etag?.takeIf(String::isNotBlank)?.let { put("If-None-Match", it) }
                subscription.lastModified?.takeIf(String::isNotBlank)?.let { put("If-Modified-Since", it) }
            }
            val response = networkClient.getTextResponse(
                address = subscription.url,
                maxBytes = MAX_SUBSCRIPTION_BYTES,
                readTimeoutMs = SUBSCRIPTION_READ_TIMEOUT_MS,
                accept = "application/json",
                accessPolicy = NetworkAccessPolicy.USER_CONFIGURED,
                requestHeaders = headers,
                acceptedStatusCodes = setOf(200, 304)
            )
            when (response.statusCode) {
                304 -> {
                    database.withTransaction {
                        val current = subscriptions.getById(subscriptionId)
                            ?: error("订阅已删除")
                        require(!current.lastSuccessSnapshotId.isNullOrBlank()) {
                            "服务器返回 304，但本地没有可用快照"
                        }
                        val updated = subscriptions.markNotModified(
                            id = subscriptionId,
                            etag = response.etag,
                            lastModified = response.lastModified,
                            successAtEpochMs = System.currentTimeMillis(),
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                        check(updated == 1) { "订阅状态更新失败" }
                    }
                    SubscriptionRefreshResult.NotModified
                }
                200 -> {
                    val payload = response.body ?: error("订阅响应为空")
                    val parsed = parser.parse(payload)
                    require(parsed.rejected.isEmpty()) {
                        "订阅包含无效站点，已拒绝整份更新"
                    }
                    val runnableSites = parsed.imported.filter {
                        it.runtimeKind == TvBoxRuntimeKind.MACCMS_JSON && it.type == 1
                    }
                    require(runnableSites.isNotEmpty()) { "订阅没有可运行的 JSON API 站点" }
                    require(runnableSites.size <= MAX_SUBSCRIPTION_SITES) {
                        "订阅站点数量超过限制"
                    }

                    val now = System.currentTimeMillis()
                    val digest = sha256(payload)
                    val snapshotId = UUID.randomUUID().toString()
                    val snapshot = ConfigSnapshotEntity(
                        id = snapshotId,
                        subscriptionId = subscriptionId,
                        payloadJson = payload,
                        etag = response.etag,
                        lastModified = response.lastModified,
                        sha256 = digest,
                        sourceCount = runnableSites.size,
                        createdAtEpochMs = now
                    )
                    val siteEntities = runnableSites.mapIndexed { index, site ->
                        val stableId = subscriptionSiteId(subscriptionId, site.id, site.api)
                        val options = JSONObject()
                            .put("rawType", site.type)
                            .put("searchable", site.searchable)
                            .put("quickSearch", site.quickSearch)
                            .put("runtimeKind", site.runtimeKind.name)
                            .put("subscriptionSourceKey", site.id)
                            .toString()
                        TvBoxSiteEntity(
                            id = stableId,
                            name = site.name,
                            baseUrl = site.api,
                            apiType = "MACCMS_JSON",
                            enabled = site.enabled,
                            sortOrder = index,
                            subscriptionId = subscriptionId,
                            optionsJson = options,
                            updatedAtEpochMs = now
                        )
                    }

                    database.withTransaction {
                        val current = subscriptions.getById(subscriptionId)
                            ?: error("订阅已删除")
                        require(current.enabled) { "订阅已停用，取消应用更新" }
                        snapshots.upsert(snapshot)
                        sites.removeForSubscription(subscriptionId)
                        sites.upsertAll(siteEntities)
                        val updated = subscriptions.markSuccess(
                            id = subscriptionId,
                            etag = response.etag,
                            lastModified = response.lastModified,
                            snapshotId = snapshotId,
                            successAtEpochMs = now,
                            updatedAtEpochMs = now
                        )
                        check(updated == 1) { "订阅状态更新失败" }
                        snapshots.trimHistory(subscriptionId, SNAPSHOT_HISTORY_LIMIT)
                    }
                    SubscriptionRefreshResult.Updated(runnableSites.size, response.publishVersion)
                }
                else -> error("不支持的订阅响应")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            // Never persist or expose the full URL: MediaHub token is embedded in its path.
            runCatching {
                subscriptions.markError(
                    id = subscriptionId,
                    error = failure::class.simpleName ?: "refresh_failed",
                    updatedAt = System.currentTimeMillis()
                )
            }
            SubscriptionRefreshResult.Failed("刷新失败，已保留上次成功配置")
        }
    }

    suspend fun restoreLatestSnapshot(subscriptionId: String): Boolean {
        val snapshot = snapshots.getLatest(subscriptionId) ?: return false
        val parsed = runCatching { parser.parse(snapshot.payloadJson) }.getOrNull() ?: return false
        val runnableSites = parsed.imported.filter {
            it.runtimeKind == TvBoxRuntimeKind.MACCMS_JSON && it.type == 1
        }
        if (runnableSites.isEmpty() || runnableSites.size > MAX_SUBSCRIPTION_SITES) return false
        val now = System.currentTimeMillis()
        val rows = runnableSites.mapIndexed { index, site ->
            TvBoxSiteEntity(
                id = subscriptionSiteId(subscriptionId, site.id, site.api),
                name = site.name,
                baseUrl = site.api,
                apiType = "MACCMS_JSON",
                enabled = site.enabled,
                sortOrder = index,
                subscriptionId = subscriptionId,
                optionsJson = JSONObject()
                    .put("rawType", site.type)
                    .put("searchable", site.searchable)
                    .put("quickSearch", site.quickSearch)
                    .put("runtimeKind", site.runtimeKind.name)
                    .put("subscriptionSourceKey", site.id)
                    .toString(),
                updatedAtEpochMs = now
            )
        }
        database.withTransaction {
            sites.removeForSubscription(subscriptionId)
            sites.upsertAll(rows)
        }
        return true
    }

    private fun validateSubscriptionUrl(address: String) {
        val uri = runCatching { URI(address.trim()) }.getOrNull()
        require(
            uri != null &&
                (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
                !uri.host.isNullOrBlank() &&
                uri.rawUserInfo.isNullOrBlank() &&
                address.length <= 2048
        ) { "订阅地址必须是有效的 HTTP(S) URL，不能在 URL 中嵌入账号密码" }
    }

    private fun subscriptionSiteId(subscriptionId: String, sourceId: String, api: String): String =
        "sub-" + sha256("$subscriptionId|$sourceId|$api").take(40)

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val MAX_SUBSCRIPTION_BYTES = 8 * 1024 * 1024
        const val MAX_CONCURRENT_REFRESHES = 3
        const val REFRESH_TIMEOUT_MS = 25_000L
        const val MAX_SUBSCRIPTION_SITES = 500
        const val SUBSCRIPTION_READ_TIMEOUT_MS = 20_000
        const val SNAPSHOT_HISTORY_LIMIT = 5
    }
}

private fun TvBoxSiteEntity.toSavedSite() = SavedTvBoxSite(
    id = id,
    name = name,
    baseUrl = baseUrl,
    apiType = apiType,
    enabled = enabled,
    sortOrder = sortOrder,
    optionsJson = optionsJson,
    updatedAtEpochMs = updatedAtEpochMs,
    subscriptionId = subscriptionId
)
