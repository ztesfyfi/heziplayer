package app.hezi.player.ui.settings

import android.content.res.Configuration
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.hezi.player.data.tvbox.MediaHubSubscriptionRepository
import app.hezi.player.data.tvbox.SubscriptionRefreshResult
import app.hezi.player.data.tvbox.TvBoxConfigRepository
import app.hezi.player.domain.playback.WebPlayerUrlTemplate
import app.hezi.player.domain.model.MediaItem
import app.hezi.player.domain.model.MediaDetail
import app.hezi.player.domain.repository.MediaSection
import app.hezi.player.ui.navigation.Destination
import app.hezi.player.ui.navigation.NavigationRail
import app.hezi.player.ui.navigation.BottomNavigation
import app.hezi.player.ui.theme.AppBg
import app.hezi.player.ui.theme.SurfaceBg
import app.hezi.player.ui.theme.SurfaceAlt
import app.hezi.player.ui.theme.Accent
import app.hezi.player.ui.theme.TextMuted
import app.hezi.player.ui.theme.TextMain
import app.hezi.player.ui.home.HomeViewModel
import app.hezi.player.ui.detail.DetailViewModel
import app.hezi.player.ui.search.SearchViewModel
import app.hezi.player.ui.settings.SettingsViewModel
import app.hezi.player.ui.settings.SettingsScreen
import app.hezi.player.ui.library.LibraryViewModel
import app.hezi.player.ui.state.MediaScreenState
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URI
import org.json.JSONObject
import app.hezi.player.ui.theme.*

@Composable
internal fun SettingsScreen() {
    val context = LocalContext.current
    val repository: TvBoxConfigRepository = koinInject()
    val subscriptionRepository: MediaHubSubscriptionRepository = koinInject()
    val subscriptions by subscriptionRepository.observeSubscriptions().collectAsStateWithLifecycle(initialValue = emptyList())
    val settingsViewModel: SettingsViewModel = koinViewModel()
    val preferences by settingsViewModel.preferences.collectAsStateWithLifecycle()
    val sites by repository.observeSites().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var configUrl by rememberSaveable { mutableStateOf("") }
    var subscriptionName by rememberSaveable { mutableStateOf("") }
    var subscriptionUrl by remember { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    var webPlayerTemplate by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(preferences.webPlayerUrlTemplate) { webPlayerTemplate = preferences.webPlayerUrlTemplate }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: throw IOException("无法读取所选配置文件")
                    }
                    repository.importJson(json)
                }.onSuccess { result ->
                    status = "导入 ${result.imported.size} 个站点：可运行 ${result.runnableCount} 个，待运行环境支持 ${result.pendingRuntimeCount} 个；无效 ${result.rejected.size} 个。"
                }.onFailure { error ->
                    status = error.message ?: "配置导入失败"
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("MediaHub 订阅", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("刷新成功只替换该订阅自己的站点；手动导入和其他订阅不会受影响。", color = TextMuted, fontSize = 11.sp)
        OutlinedTextField(
            value = subscriptionName,
            onValueChange = { subscriptionName = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("订阅名称") }
        )
        OutlinedTextField(
            value = subscriptionUrl,
            onValueChange = { subscriptionUrl = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("MediaHub 发布订阅地址") },
            placeholder = { Text("http://NAS:端口/p/TOKEN.json") }
        )
        Button(
            onClick = {
                scope.launch {
                    runCatching { subscriptionRepository.addSubscription(subscriptionName, subscriptionUrl.trim()) }
                        .onSuccess { saved ->
                            subscriptionName = ""
                            subscriptionUrl = ""
                            when (val result = subscriptionRepository.refresh(saved.id)) {
                                is SubscriptionRefreshResult.Updated -> status = "订阅已更新：${result.sourceCount} 个站点"
                                SubscriptionRefreshResult.NotModified -> status = "订阅内容没有变化"
                                is SubscriptionRefreshResult.Failed -> status = result.message
                            }
                        }
                        .onFailure { status = it.message ?: "添加订阅失败" }
                }
            },
            enabled = subscriptionName.isNotBlank() && subscriptionUrl.isNotBlank()
        ) { Text("添加并刷新订阅") }
        subscriptions.forEach { subscription ->
            Row(
                Modifier.fillMaxWidth().background(SurfaceBg, RoundedCornerShape(12.dp)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(subscription.name, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(safeSubscriptionLabel(subscription.url), color = TextMuted, fontSize = 10.sp)
                    Text(
                        if (subscription.lastSuccessAtEpochMs == null) "尚无成功快照" else "已有本地成功快照",
                        color = TextMuted,
                        fontSize = 10.sp
                    )
                    if (!subscription.lastError.isNullOrBlank()) {
                        Text("上次刷新失败，仍保留旧配置", color = Accent, fontSize = 10.sp)
                    }
                }
                Checkbox(
                    checked = subscription.enabled,
                    onCheckedChange = { enabled ->
                        scope.launch { subscriptionRepository.setEnabled(subscription.id, enabled) }
                    }
                )
                Button(onClick = {
                    scope.launch {
                        when (val result = subscriptionRepository.refresh(subscription.id)) {
                            is SubscriptionRefreshResult.Updated -> status = "订阅已更新：${result.sourceCount} 个站点"
                            SubscriptionRefreshResult.NotModified -> status = "订阅内容没有变化"
                            is SubscriptionRefreshResult.Failed -> status = result.message
                        }
                    }
                }) { Text("刷新") }
                Text(
                    "删除",
                    color = TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable {
                        scope.launch { subscriptionRepository.removeSubscription(subscription.id) }
                    }.padding(6.dp)
                )
            }
        }

        Text("TVBox 数据源管理", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = configUrl,
            onValueChange = { configUrl = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("配置 URL") },
            placeholder = { Text("https://example.com/tvbox.json") }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    scope.launch {
                        runCatching { repository.importFromUrl(configUrl.trim()) }
                            .onSuccess { result ->
                                status = "导入 ${result.imported.size} 个站点：可运行 ${result.runnableCount} 个，待运行环境支持 ${result.pendingRuntimeCount} 个；无效 ${result.rejected.size} 个。"
                            }
                            .onFailure { error -> status = error.message ?: "远程配置导入失败" }
                    }
                },
                enabled = configUrl.isNotBlank()
            ) { Text("从 URL 导入") }
            Button(onClick = { filePicker.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                Text("导入文件")
            }
        }
        Button(
            onClick = {
                scope.launch {
                    runCatching { repository.exportJson() }
                        .onSuccess { json ->
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_TEXT, json)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "导出 TVBox 配置备份"))
                        }
                        .onFailure { error -> status = error.message ?: "配置导出失败" }
                }
            },
            enabled = sites.isNotEmpty()
        ) { Text("导出配置备份") }
        if (status.isNotBlank()) {
            Text(status, color = Accent, fontSize = 12.sp)
        }
        Text("播放偏好", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("默认播放内核", color = TextMuted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("AUTO", "MEDIA3", "WEBVIEW").forEach { engine ->
                PreferenceChip(engine, preferences.defaultEngine == engine) {
                    settingsViewModel.setEngine(engine)
                }
            }
        }

        OutlinedTextField(
            value = webPlayerTemplate,
            onValueChange = { webPlayerTemplate = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("网页播放器 URL 模板") },
            placeholder = { Text("https://player.example/?url={url}") }
        )
        Text("仅接受 HTTPS 页面；模板必须包含 {url}，播放地址会先进行 URL 编码。", color = TextMuted, fontSize = 11.sp)
        Button(
            onClick = { settingsViewModel.setWebPlayerUrlTemplate(webPlayerTemplate.trim()) },
            enabled = webPlayerTemplate.isBlank() || WebPlayerUrlTemplate.isValid(webPlayerTemplate)
        ) { Text("保存网页播放器模板") }
        Text("默认倍速", color = TextMuted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                PreferenceChip("${speed}x", preferences.playbackSpeed == speed) {
                    settingsViewModel.setPlaybackSpeed(speed)
                }
            }
        }
        Text("最高画质", color = TextMuted, fontSize = 12.sp)
        Text("选择分辨率上限；自动模式不额外限制视频分辨率。实际画质仍取决于片源。", color = TextMuted, fontSize = 10.sp)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("AUTO", "2160P", "1080P", "720P", "480P", "360P").forEach { quality ->
                PreferenceChip(if (quality == "AUTO") "自动" else quality, preferences.preferredQuality == quality) {
                    settingsViewModel.setPreferredQuality(quality)
                }
            }
        }
        Text("字幕大小", color = TextMuted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.8f, 1.0f, 1.2f, 1.5f).forEach { scale ->
                PreferenceChip("${(scale * 100).toInt()}%", preferences.subtitleScale == scale) {
                    settingsViewModel.setSubtitleScale(scale)
                }
            }
        }
        Checkbox(
            checked = preferences.subtitlesEnabled,
            onCheckedChange = settingsViewModel::setSubtitlesEnabled
        )
        Text("默认启用字幕", color = TextMain, fontSize = 12.sp)
        Checkbox(
            checked = preferences.rememberPlaybackPosition,
            onCheckedChange = settingsViewModel::setRememberPlayback
        )
        Text("记住播放进度", color = TextMain, fontSize = 12.sp)
        Checkbox(
            checked = preferences.autoPlayNextEpisode,
            onCheckedChange = settingsViewModel::setAutoPlayNext
        )
        Text("自动播放下一集", color = TextMain, fontSize = 12.sp)
        Text("已保存站点（${sites.size}）", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (sites.isEmpty()) {
            Text("尚未导入站点。已支持 MacCMS JSON API；JS / Spider / JAR 会识别并保存配置，运行环境仍在开发。", color = TextMuted, fontSize = 12.sp)
        } else {
            sites.forEach { site ->
                Row(
                    Modifier.fillMaxWidth().background(SurfaceBg, RoundedCornerShape(12.dp)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(site.name, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            when (site.apiType) {
                                "MACCMS_JSON" -> "MacCMS JSON · 可运行"
                                "TVBOX_JS" -> "JavaScript API · 运行环境待实现"
                                "TVBOX_SPIDER_JAR" -> "Spider/JAR · 安全运行环境待实现"
                                else -> "暂不支持的站点类型"
                            },
                            color = Accent,
                            fontSize = 10.sp
                        )
                        Text(site.baseUrl, color = TextMuted, fontSize = 10.sp, maxLines = 2)
                        val reason = runCatching { JSONObject(site.optionsJson).optString("unsupportedReason") }.getOrDefault("")
                        if (reason.isNotBlank()) Text(reason, color = TextMuted, fontSize = 10.sp)
                    }
                    Checkbox(
                        checked = site.enabled,
                        enabled = site.apiType == "MACCMS_JSON",
                        onCheckedChange = { enabled ->
                            scope.launch { repository.setEnabled(site.id, enabled) }
                        }
                    )
                    Text(
                        "删除",
                        color = TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { scope.launch { repository.remove(site.id) } }.padding(6.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        SettingsCard("播放设置", "默认播放内核、解码方式、画面比例、字幕与音轨")
        SettingsCard("界面与操作", "主题、海报密度、TV 遥控器按键与手机手势")
        SettingsCard("数据管理", "收藏、历史记录、配置备份与恢复")
        SettingsCard("关于 HeziPlayer", "版本信息、开源许可与项目说明")
    }
}

@Composable
private fun PreferenceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Accent else TextMuted,
        fontSize = 11.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) Color(0xFF332B1F) else SurfaceBg)
            .border(1.dp, if (selected) Accent else Color(0xFF343C49), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
private fun SettingsCard(title: String, description: String) {
    Row(
        Modifier.fillMaxWidth().background(SurfaceBg, RoundedCornerShape(14.dp)).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(5.dp))
            Text(description, color = TextMuted, fontSize = 11.sp)
        }
        Text("›", color = Accent, fontSize = 24.sp)
    }
}



private fun safeSubscriptionLabel(address: String): String {
    val uri = runCatching { URI(address) }.getOrNull()
    return if (uri?.host.isNullOrBlank()) {
        "MediaHub · Token 已隐藏"
    } else {
        "${uri?.scheme}://${uri?.host} · Token 已隐藏"
    }
}
