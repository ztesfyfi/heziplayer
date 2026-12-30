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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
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
import app.hezi.player.domain.error.AppErrorReporter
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
import app.hezi.player.ui.home.HomeScreen
import app.hezi.player.ui.home.BrowseScreen
import app.hezi.player.ui.components.EmptyState
import app.hezi.player.ui.detail.DetailViewModel
import app.hezi.player.ui.detail.DetailScreen
import app.hezi.player.ui.search.SearchViewModel
import app.hezi.player.ui.search.SearchScreen
import app.hezi.player.ui.settings.SettingsViewModel
import app.hezi.player.ui.settings.SettingsScreen
import app.hezi.player.ui.library.LibraryViewModel
import app.hezi.player.ui.library.LibraryScreen
import app.hezi.player.ui.state.MediaScreenState
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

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
    val errorReporter: AppErrorReporter = koinInject()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(errorReporter) {
        errorReporter.errors.collect { error ->
            snackbarHostState.showSnackbar(error.message)
        }
    }

    BackHandler(enabled = selectedItemId != null) { selectedItemId = null }

    Surface(modifier = Modifier.fillMaxSize(), color = AppBg) {
        Box(Modifier.fillMaxSize()) {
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
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
        )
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

