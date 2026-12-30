package app.hezi.player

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
import app.hezi.player.data.tvbox.TvBoxConfigRepository
import app.hezi.player.domain.model.MediaItem
import app.hezi.player.domain.model.MediaDetail
import app.hezi.player.domain.repository.MediaSection
import app.hezi.player.ui.home.HomeViewModel
import app.hezi.player.ui.detail.DetailViewModel
import app.hezi.player.ui.search.SearchViewModel
import app.hezi.player.ui.settings.SettingsViewModel
import app.hezi.player.ui.library.LibraryViewModel
import app.hezi.player.ui.state.MediaScreenState
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private val AppBg = Color(0xFF090B10)
private val SurfaceBg = Color(0xFF151923)
private val SurfaceAlt = Color(0xFF202633)
private val Accent = Color(0xFFE6B85C)
private val TextMuted = Color(0xFF9299A8)
private val TextMain = Color(0xFFF4F5F7)

private enum class Destination(val label: String, val symbol: String) {
    HOME("首页", "⌂"),
    MOVIES("电影", "▣"),
    SERIES("剧集", "▤"),
    SEARCH("搜索", "⌕"),
    LIBRARY("片库", "♡"),
    SETTINGS("设置", "⚙")
}


@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
private fun HeziPlayerApp(activity: ComponentActivity) {
    val config = LocalConfiguration.current
    val widthSizeClass = calculateWindowSizeClass(activity).widthSizeClass
    val television = (config.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
        Configuration.UI_MODE_TYPE_TELEVISION
    val expanded = widthSizeClass == WindowWidthSizeClass.Expanded
    val useRail = television || widthSizeClass != WindowWidthSizeClass.Compact
    val contentHorizontalPadding = when {
        television -> 44.dp
        expanded -> 40.dp
        else -> 28.dp
    }
    var destinationName by rememberSaveable { mutableStateOf(Destination.HOME.name) }
    var selectedItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var searchText by rememberSaveable { mutableStateOf("") }
    val destination = Destination.valueOf(destinationName)

    BackHandler(enabled = selectedItemId != null) { selectedItemId = null }

    Surface(modifier = Modifier.fillMaxSize(), color = AppBg) {
        if (useRail) {
            Row(Modifier.fillMaxSize()) {
                NavigationRail(
                    selected = destination,
                    onSelect = { destinationName = it.name; selectedItemId = null }
                )
                Column(
                    Modifier.weight(1f).fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = contentHorizontalPadding, vertical = 28.dp)
                ) {
                    if (selectedItemId != null) {
                        DetailScreen(selectedItemId!!, twoPane = expanded || television, onBack = { selectedItemId = null })
                    } else {
                        DestinationScreen(destination, searchText, { searchText = it }, { selectedItemId = it })
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 22.dp)
                ) {
                    if (selectedItemId != null) {
                        DetailScreen(selectedItemId!!, twoPane = false, onBack = { selectedItemId = null })
                    } else {
                        DestinationScreen(destination, searchText, { searchText = it }, { selectedItemId = it })
                    }
                }
                BottomNavigation(destination) {
                    destinationName = it.name
                    selectedItemId = null
                }
            }
        }
    }
}

@Composable
private fun NavigationRail(selected: Destination, onSelect: (Destination) -> Unit) {
    Column(
        Modifier.width(218.dp).fillMaxSize().background(SurfaceBg).padding(horizontal = 17.dp, vertical = 28.dp)
    ) {
        Text("HEZI", color = Accent, fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
        Text("PLAYER", color = TextMuted, fontSize = 10.sp, letterSpacing = 4.sp)
        Spacer(Modifier.height(42.dp))
        Destination.entries.forEach { destination ->
            NavigationItem(destination, selected == destination, false) { onSelect(destination) }
        }
        Spacer(Modifier.weight(1f))
        Text("TVBox-powered media client", color = TextMuted, fontSize = 10.sp)
        Spacer(Modifier.height(8.dp))
        Text("HEZIPLAYER  ·  0.1.0", color = TextMuted, fontSize = 10.sp)
    }
}

@Composable
private fun BottomNavigation(selected: Destination, onSelect: (Destination) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(SurfaceBg).padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        listOf(Destination.HOME, Destination.MOVIES, Destination.SERIES, Destination.SEARCH, Destination.LIBRARY, Destination.SETTINGS).forEach {
            NavigationItem(it, selected == it, true) { onSelect(it) }
        }
    }
}

@Composable
private fun NavigationItem(
    destination: Destination,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit
) {
    var focused by rememberSaveable(destination.name) { mutableStateOf(false) }
    val active = selected || focused
    Surface(
        color = if (active) Color(0xFF332B1F) else Color.Transparent,
        shape = RoundedCornerShape(13.dp),
        modifier = Modifier
            .padding(vertical = if (compact) 0.dp else 4.dp)
            .fillMaxWidth(if (compact) 0.16f else 1f)
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer {
                val scale = if (focused) 1.06f else 1f
                scaleX = scale
                scaleY = scale
            }
            .border(if (focused) 1.5.dp else 0.dp, if (focused) Accent else Color.Transparent, RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
    ) {
        if (compact) {
            Column(
                Modifier.padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(destination.symbol, color = if (active) Accent else TextMuted, fontSize = 20.sp)
                Text(destination.label, color = if (active) Accent else TextMuted, fontSize = 10.sp)
            }
        } else {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(destination.symbol, color = if (active) Accent else TextMuted, fontSize = 19.sp)
                Spacer(Modifier.width(14.dp))
                Text(
                    destination.label,
                    color = if (active) TextMain else TextMuted,
                    fontSize = 15.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun DestinationScreen(
    destination: Destination,
    searchText: String,
    onSearchChange: (String) -> Unit,
    onOpenDetail: (String) -> Unit
) {
    Text("HEZIPLAYER", color = Accent, fontSize = 10.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(10.dp))
    Text(destination.label, color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(24.dp))

    when (destination) {
        Destination.HOME -> HomeScreen(onOpenDetail)
        Destination.MOVIES -> BrowseScreen("电影", "从已启用的 TVBox 站点聚合电影内容。", onOpenDetail)
        Destination.SERIES -> BrowseScreen("剧集", "剧集、综艺与动漫将由 TVBox 站点提供。", onOpenDetail)
        Destination.SEARCH -> SearchScreen(searchText, onSearchChange, onOpenDetail)
        Destination.LIBRARY -> LibraryScreen(onOpenDetail)
        Destination.SETTINGS -> SettingsScreen()
    }
}

@Composable
private fun HomeScreen(onOpenDetail: (String) -> Unit) {
    val viewModel: HomeViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    Box(
        Modifier.fillMaxWidth().height(250.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF4A3924), Color(0xFF202632), Color(0xFF11151D))))
            .padding(25.dp),
        contentAlignment = Alignment.BottomStart
    ) {
        Column {
            Text("YOUR CONTENT, ONE HOME", color = Accent, fontSize = 10.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(10.dp))
            Text("发现下一部\n值得观看的作品", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("内容来自你导入并启用的 TVBox 站点", color = Color(0xFFD0D1D4), fontSize = 12.sp)
        }
    }
    Spacer(Modifier.height(24.dp))
    when (val current = state) {
        MediaScreenState.Loading -> EmptyState("正在加载内容", "正在读取已启用站点的分类和内容。")
        MediaScreenState.Empty -> EmptyState(
            "还没有可用内容源",
            "请先在数据源管理中导入 TVBox JSON 配置，并启用至少一个 type=1 JSON API 站点。"
        )
        is MediaScreenState.Error -> EmptyState(
            "内容加载失败",
            current.message,
            action = "重新加载",
            onAction = viewModel::refresh
        )
        is MediaScreenState.Content -> current.value.forEach { section ->
            MediaSectionRow(section, onOpenDetail)
        }
    }
}

@Composable
private fun MediaSectionRow(section: MediaSection, onOpenDetail: (String) -> Unit) {
    Column {
        Text(section.title, color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            section.items.forEach { item ->
                MediaItemCard(item) { onOpenDetail(item.id) }
            }
        }
    }
    Spacer(Modifier.height(26.dp))
}

@Composable
private fun MediaItemCard(item: MediaItem, onClick: () -> Unit) {
    var focused by rememberSaveable(item.id) { mutableStateOf(false) }
    Column(
        Modifier.width(142.dp)
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer { val scale = if (focused) 1.05f else 1f; scaleX = scale; scaleY = scale }
            .border(if (focused) 2.dp else 0.dp, if (focused) Accent else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .focusable()
    ) {
        Box(
            Modifier.fillMaxWidth().height(190.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF343D4E), Color(0xFF171B24)))),
            contentAlignment = Alignment.Center
        ) {
            Text("HEZI", color = Color.White.copy(alpha = 0.55f), fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(8.dp))
        Text(item.title, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(
            listOf(item.year, item.subtitle).filter(String::isNotBlank).joinToString(" · "),
            color = TextMuted,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun BrowseScreen(title: String, description: String, onOpenDetail: (String) -> Unit) {
    Text(description, color = TextMuted, fontSize = 13.sp)
    Spacer(Modifier.height(20.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("推荐", "最新", "评分", "分类").forEach { FilterPill(it) }
    }
    Spacer(Modifier.height(24.dp))
    EmptyState(
        title = "${title}内容等待接入",
        message = "此页面将展示 TVBox 站点返回的分类、影片列表和筛选条件。解析逻辑放在数据层，界面不直接处理源格式。",
        action = "查看示例详情",
        onAction = { onOpenDetail("TVBox 内容详情示例") }
    )
}

@Composable
private fun SearchScreen(value: String, onValueChange: (String) -> Unit, onOpenDetail: (String) -> Unit) {
    val viewModel: SearchViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(value) { viewModel.search(value) }

    Text("搜索已启用的 TVBox 站点，结果统一呈现。", color = TextMuted, fontSize = 13.sp)
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("搜索影片、剧集") },
        placeholder = { Text("输入片名或关键词") }
    )
    Spacer(Modifier.height(18.dp))
    when (val current = state) {
        MediaScreenState.Loading -> EmptyState("正在搜索", "正在查询已启用的站点。")
        MediaScreenState.Empty -> EmptyState(
            if (value.isBlank()) "搜索影视内容" else "没有找到结果",
            if (value.isBlank()) "输入关键词后，将并发查询已启用的 TVBox 站点。" else "尝试更换关键词，或检查站点是否支持搜索。"
        )
        is MediaScreenState.Error -> EmptyState("搜索失败", current.message)
        is MediaScreenState.Content -> {
            current.value.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp)
                        .background(SurfaceBg, RoundedCornerShape(12.dp))
                        .clickable { onOpenDetail(item.id) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            listOf(item.year, item.subtitle).filter(String::isNotBlank).joinToString(" · "),
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(onOpenDetail: (String) -> Unit) {
    val viewModel: LibraryViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val current = state) {
        MediaScreenState.Loading -> EmptyState("正在读取片库", "正在加载本地收藏和观看记录。")
        MediaScreenState.Empty -> EmptyState(
            "你的片库还是空的",
            "收藏的影片和观看进度会保存在设备本地。"
        )
        is MediaScreenState.Error -> EmptyState("片库加载失败", current.message)
        is MediaScreenState.Content -> {
            if (current.value.continueWatching.isNotEmpty()) {
                Text("继续观看", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                current.value.continueWatching.forEach { progress ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            .background(SurfaceBg, RoundedCornerShape(12.dp))
                            .clickable { onOpenDetail(progress.stableId) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(progress.title, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                progress.episodeTitle.orEmpty().ifBlank { "继续播放" },
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            if (progress.durationMs > 0L) "${(progress.positionMs * 100 / progress.durationMs).coerceIn(0L, 100L)}%" else "未完成",
                            color = Accent,
                            fontSize = 12.sp
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
            if (current.value.favorites.isNotEmpty()) {
                Text("我的收藏", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                current.value.favorites.forEach { favorite ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            .background(SurfaceBg, RoundedCornerShape(12.dp))
                            .clickable { onOpenDetail(favorite.stableId) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(favorite.title, color = TextMain, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("›", color = Accent, fontSize = 22.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    val repository: TvBoxConfigRepository = koinInject()
    val settingsViewModel: SettingsViewModel = koinViewModel()
    val preferences by settingsViewModel.preferences.collectAsStateWithLifecycle()
    val sites by repository.observeSites().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var configUrl by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }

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
                    status = "导入成功：${result.imported.size} 个站点；跳过 ${result.rejected.size} 个不支持或无效站点。"
                }.onFailure { error ->
                    status = error.message ?: "配置导入失败"
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                status = "导入成功：${result.imported.size} 个站点；跳过 ${result.rejected.size} 个不支持或无效站点。"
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
        Text("默认倍速", color = TextMuted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                PreferenceChip("${speed}x", preferences.playbackSpeed == speed) {
                    settingsViewModel.setPlaybackSpeed(speed)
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
            Text("尚未导入站点。当前支持 type=1 的 MacCMS 风格 JSON API。", color = TextMuted, fontSize = 12.sp)
        } else {
            sites.forEach { site ->
                Row(
                    Modifier.fillMaxWidth().background(SurfaceBg, RoundedCornerShape(12.dp)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(site.name, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(site.baseUrl, color = TextMuted, fontSize = 10.sp, maxLines = 2)
                    }
                    Checkbox(
                        checked = site.enabled,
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

@Composable
private fun DetailScreen(itemId: String, twoPane: Boolean, onBack: () -> Unit) {
    val viewModel: DetailViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    LaunchedEffect(itemId) { viewModel.load(itemId) }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("‹  返回", color = Accent, modifier = Modifier.clickable(onClick = onBack).focusable())
        Text(
            if (isFavorite) "♥ 已收藏" else "＋ 收藏",
            color = if (isFavorite) Accent else TextMain,
            modifier = Modifier.clickable(onClick = viewModel::toggleFavorite).focusable()
                .background(SurfaceBg, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
    Spacer(Modifier.height(18.dp))
    when (val current = state) {
        MediaScreenState.Loading -> EmptyState("正在加载详情", "正在读取影片元数据和播放线路。")
        MediaScreenState.Empty -> EmptyState("没有找到影片详情", "该内容可能已从站点移除，或所属站点已停用。")
        is MediaScreenState.Error -> EmptyState("详情加载失败", current.message)
        is MediaScreenState.Content -> DetailContent(current.value, twoPane)
    }
}

@Composable
private fun DetailContent(detail: MediaDetail, twoPane: Boolean) {
    if (twoPane) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f)) {
                DetailHero(detail.media.title)
                Spacer(Modifier.height(18.dp))
                DetailMetadata(detail)
            }
            Column(Modifier.weight(1f)) {
                DetailOverview(detail)
                Spacer(Modifier.height(24.dp))
                DetailSources(detail)
            }
        }
    } else {
        Column {
            DetailHero(detail.media.title)
            Spacer(Modifier.height(18.dp))
            DetailMetadata(detail)
            Spacer(Modifier.height(22.dp))
            DetailOverview(detail)
            Spacer(Modifier.height(22.dp))
            DetailSources(detail)
        }
    }
}

@Composable
private fun DetailHero(title: String) {
    Box(
        Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF51402D), Color(0xFF1C2430), AppBg))),
        contentAlignment = Alignment.BottomStart
    ) {
        Text(title, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(22.dp))
    }
}

@Composable
private fun DetailMetadata(detail: MediaDetail) {
    Text("影片详情", color = TextMain, fontSize = 21.sp, fontWeight = FontWeight.Bold)
    val metadata = buildList {
        if (detail.media.year.isNotBlank()) add(detail.media.year)
        if (detail.genres.isNotEmpty()) add(detail.genres.joinToString(" / "))
        if (detail.directors.isNotEmpty()) add("导演：${detail.directors.joinToString("、")}")
        if (detail.actors.isNotEmpty()) add("主演：${detail.actors.joinToString("、")}")
    }
    Spacer(Modifier.height(8.dp))
    Text(metadata.joinToString(" · ").ifBlank { "暂无更多元数据" }, color = TextMuted, fontSize = 12.sp)
}

@Composable
private fun DetailOverview(detail: MediaDetail) {
    Text("内容简介", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    Text(
        detail.media.overview.ifBlank { "该站点没有提供内容简介。" },
        color = TextMuted, fontSize = 13.sp, lineHeight = 21.sp
    )
}

@Composable
private fun DetailSources(detail: MediaDetail) {
    Text("播放线路与选集", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(10.dp))
    if (detail.playSources.isEmpty()) {
        Text("站点尚未提供播放线路。", color = TextMuted, fontSize = 12.sp)
    } else {
        detail.playSources.forEach { source ->
            Column(
                Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    .background(SurfaceBg, RoundedCornerShape(12.dp)).padding(14.dp)
            ) {
                Text(source.name, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    source.episodes.joinToString("  ·  ") { it.title },
                    color = TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
private fun FilterPill(label: String) {
    Box(
        Modifier.clip(RoundedCornerShape(30.dp))
            .background(SurfaceAlt)
            .border(1.dp, Color(0xFF343C49), RoundedCornerShape(30.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(label, color = TextMain, fontSize = 11.sp)
    }
}

@Composable
private fun EmptyState(
    title: String,
    message: String,
    action: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        Modifier.fillMaxWidth().background(SurfaceBg, RoundedCornerShape(18.dp)).padding(22.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text(title, color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(message, color = TextMuted, fontSize = 12.sp, lineHeight = 19.sp)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Text(action, color = Accent, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onAction).focusable())
        }
    }
}
