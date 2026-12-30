package app.hezi.player.ui.home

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
import androidx.compose.foundation.focusGroup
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
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import app.hezi.player.data.tvbox.TvBoxConfigRepository
import app.hezi.player.domain.model.MediaItem
import app.hezi.player.domain.model.MediaKind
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
import org.koin.compose.koinInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import app.hezi.player.ui.components.EmptyState
import app.hezi.player.ui.theme.*

@Composable
internal fun HomeScreen(onOpenDetail: (String) -> Unit) {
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
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).focusGroup(),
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
internal fun MediaItemCard(item: MediaItem, onClick: () -> Unit) {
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
            if (!item.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text("HEZI", color = Color.White.copy(alpha = 0.55f), fontSize = 20.sp, fontWeight = FontWeight.Black)
            }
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
internal fun BrowseScreen(
    title: String,
    description: String,
    kind: MediaKind,
    onOpenDetail: (String) -> Unit
) {
    val viewModel: BrowseViewModel = koinViewModel()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val hasMore by viewModel.hasMore.collectAsStateWithLifecycle()
    LaunchedEffect(kind) { viewModel.load(kind) }

    Text(description, color = TextMuted, fontSize = 13.sp)
    Spacer(Modifier.height(16.dp))
    when (val current = categories) {
        MediaScreenState.Loading -> Text("正在读取分类…", color = TextMuted, fontSize = 12.sp)
        MediaScreenState.Empty -> EmptyState("暂无" + title + "分类", "请检查已启用的 TVBox 数据源是否提供了对应分类。")
        is MediaScreenState.Error -> EmptyState("分类加载失败", current.message, action = "重新加载", onAction = { viewModel.load(kind) })
        is MediaScreenState.Content -> Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            current.value.forEach { category ->
                Button(onClick = { viewModel.selectCategory(category.id) }) {
                    Text(if (selectedCategory == category.id) "✓ " + category.name else category.name)
                }
            }
        }
    }
    Spacer(Modifier.height(18.dp))
    when (val current = items) {
        MediaScreenState.Loading -> EmptyState("正在加载" + title, "正在读取所选分类的影片列表。")
        MediaScreenState.Empty -> EmptyState("这个分类暂时没有内容", "可以切换其他分类，或检查数据源。")
        is MediaScreenState.Error -> EmptyState("内容加载失败", current.message)
        is MediaScreenState.Content -> {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                current.value.forEach { item -> MediaItemCard(item) { onOpenDetail(item.id) } }
            }
            if (hasMore) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = viewModel::loadNextPage) { Text("加载下一页") }
            }
        }
    }
}

@Composable
private fun FilterPill(label: String) {
    Surface(
        color = SurfaceAlt,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = label,
            color = TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}
