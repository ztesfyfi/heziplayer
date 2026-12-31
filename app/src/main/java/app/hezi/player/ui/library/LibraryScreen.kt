package app.hezi.player.ui.library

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
import app.hezi.player.ui.theme.*

@Composable
internal fun LibraryScreen(onOpenDetail: (String) -> Unit) {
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
                    var focused by rememberSaveable("continue-" + progress.stableId) { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            .onFocusChanged { focused = it.isFocused }
                            .border(2.dp, if (focused) Accent else Color.Transparent, RoundedCornerShape(12.dp))
                            .background(SurfaceBg, RoundedCornerShape(12.dp))
                            .clickable { onOpenDetail(progress.stableId) }
                            .focusable()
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
                    var focused by rememberSaveable("favorite-" + favorite.stableId) { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            .onFocusChanged { focused = it.isFocused }
                            .border(2.dp, if (focused) Accent else Color.Transparent, RoundedCornerShape(12.dp))
                            .background(SurfaceBg, RoundedCornerShape(12.dp))
                            .clickable { onOpenDetail(favorite.stableId) }
                            .focusable()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(favorite.title, color = TextMain, fontSize = 14.sp)
                            when (favorite.sourceState) {
                                app.hezi.player.domain.local.FavoriteSourceState.AVAILABLE -> Unit
                                app.hezi.player.domain.local.FavoriteSourceState.DISABLED -> Text("数据源已停用", color = TextMuted, fontSize = 11.sp)
                                app.hezi.player.domain.local.FavoriteSourceState.REMOVED -> Text("数据源已删除", color = TextMuted, fontSize = 11.sp)
                                app.hezi.player.domain.local.FavoriteSourceState.UNSUPPORTED -> Text("当前数据源类型暂不支持播放", color = TextMuted, fontSize = 11.sp)
                            }
                        }
                        Text("›", color = Accent, fontSize = 22.sp)
                    }
                }
            }
        }
    }
}

