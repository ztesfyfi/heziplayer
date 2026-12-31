package app.hezi.player.ui.detail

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
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.hezi.player.data.tvbox.TvBoxConfigRepository
import app.hezi.player.domain.model.MediaItem
import app.hezi.player.domain.model.MediaDetail
import app.hezi.player.domain.model.Episode
import app.hezi.player.domain.model.PlaybackUrl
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
internal fun DetailScreen(
    itemId: String,
    twoPane: Boolean,
    onBack: () -> Unit,
    onPlay: (PlaybackUrl, MediaItem, Episode, List<Episode>, Int) -> Unit
) {
    val viewModel: DetailViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val playbackError by viewModel.playbackError.collectAsStateWithLifecycle()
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
    playbackError?.let { message ->
        Text(message, color = Color(0xFFFF8A80), fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
    }
    Spacer(Modifier.height(18.dp))
    when (val current = state) {
        MediaScreenState.Loading -> EmptyState("正在加载详情", "正在读取影片元数据和播放线路。")
        MediaScreenState.Empty -> EmptyState("没有找到影片详情", "该内容可能已从站点移除，或所属站点已停用。")
        is MediaScreenState.Error -> EmptyState("详情加载失败", current.message)
        is MediaScreenState.Content -> DetailContent(current.value, twoPane) { episode, episodes, episodeIndex ->
            viewModel.resolvePlaybackUrl(episode.id) { playbackUrl ->
                onPlay(playbackUrl, current.value.media, episode, episodes, episodeIndex)
            }
        }
    }
}

@Composable
private fun DetailContent(detail: MediaDetail, twoPane: Boolean, onPlay: (Episode, List<Episode>, Int) -> Unit) {
    if (twoPane) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f)) {
                DetailHero(detail.media.title, detail.media.posterUrl)
                Spacer(Modifier.height(18.dp))
                DetailMetadata(detail)
            }
            Column(Modifier.weight(1f)) {
                DetailOverview(detail)
                Spacer(Modifier.height(24.dp))
                DetailSources(detail, onPlay)
            }
        }
    } else {
        Column {
            DetailHero(detail.media.title, detail.media.posterUrl)
            Spacer(Modifier.height(18.dp))
            DetailMetadata(detail)
            Spacer(Modifier.height(22.dp))
            DetailOverview(detail)
            Spacer(Modifier.height(22.dp))
            DetailSources(detail, onPlay)
        }
    }
}

@Composable
private fun DetailHero(title: String, posterUrl: String?) {
    Box(
        Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF51402D), Color(0xFF1C2430), AppBg))),
        contentAlignment = Alignment.BottomStart
    ) {
        if (!posterUrl.isNullOrBlank()) {
            AsyncImage(
                model = posterUrl,
                contentDescription = "$title 海报",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9000000))))
        )
        Text(
            title,
            color = Color.White,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(22.dp)
        )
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
private fun DetailSources(detail: MediaDetail, onPlay: (Episode, List<Episode>, Int) -> Unit) {
    Text("播放线路与选集", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(10.dp))
    if (detail.playSources.isEmpty()) {
        Text("站点尚未提供播放线路。", color = TextMuted, fontSize = 12.sp)
    } else {
        detail.playSources.forEach { source ->
            Column(
                Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    .background(SurfaceBg, RoundedCornerShape(12.dp)).padding(14.dp).focusGroup()
            ) {
                Text(source.name, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                source.episodes.forEachIndexed { episodeIndex, episode ->
                    var focused by rememberSaveable("episode-" + episode.id) { mutableStateOf(false) }
                    Text(
                        "▶  ${episode.title}",
                        color = if (focused) Accent else TextMain,
                        fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth()
                            .onFocusChanged { focused = it.isFocused }
                            .border(
                                width = if (focused) 1.5.dp else 1.dp,
                                color = if (focused) Accent else Color.Transparent,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { onPlay(episode, source.episodes, episodeIndex) }
                            .focusable()
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    )
                }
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

