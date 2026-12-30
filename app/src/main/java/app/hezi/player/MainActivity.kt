package app.hezi.player

import android.content.res.Configuration
import android.os.Bundle
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.model.IptvChannel
import app.hezi.player.domain.model.MediaId
import app.hezi.player.domain.model.MediaKind
import app.hezi.player.domain.model.PlaybackUrl
import app.hezi.player.domain.preferences.PlayerPreferences
import app.hezi.player.domain.preferences.PlayerPreferencesRepository
import app.hezi.player.ui.components.EmptyState
import app.hezi.player.ui.detail.DetailScreen
import app.hezi.player.ui.home.BrowseScreen
import app.hezi.player.ui.home.HomeScreen
import app.hezi.player.ui.library.LibraryScreen
import app.hezi.player.ui.iptv.IptvScreen
import app.hezi.player.ui.player.PlayerScreen
import app.hezi.player.ui.player.PlaybackSession
import app.hezi.player.ui.navigation.BottomNavigation
import app.hezi.player.ui.navigation.Destination
import app.hezi.player.ui.navigation.NavigationRail
import app.hezi.player.ui.search.SearchScreen
import app.hezi.player.ui.settings.SettingsScreen
import app.hezi.player.ui.theme.AppBg
import app.hezi.player.ui.theme.Accent
import app.hezi.player.ui.theme.TextMain
import app.hezi.player.ui.layout.AppWindowWidth
import app.hezi.player.ui.layout.adaptiveLayoutSpec
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.koin.compose.koinInject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HeziPlayerApp(this)
        }
    }
}

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
private fun HeziPlayerApp(activity: ComponentActivity) {
    val configuration = LocalConfiguration.current
    val widthSizeClass = calculateWindowSizeClass(activity).widthSizeClass
    val isTelevision = (configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
        Configuration.UI_MODE_TYPE_TELEVISION
    val appWindowWidth = when (widthSizeClass) {
        WindowWidthSizeClass.Compact -> AppWindowWidth.COMPACT
        WindowWidthSizeClass.Medium -> AppWindowWidth.MEDIUM
        else -> AppWindowWidth.EXPANDED
    }
    val layout = adaptiveLayoutSpec(appWindowWidth, isTelevision)
    val useRail = layout.useNavigationRail
    val horizontalPadding = layout.horizontalPaddingDp.dp

    var destinationName by rememberSaveable { mutableStateOf(Destination.HOME.name) }
    var selectedItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var playbackSession by remember { mutableStateOf<PlaybackSession?>(null) }
    var searchText by rememberSaveable { mutableStateOf("") }
    val destination = Destination.valueOf(destinationName)
    val errorReporter: AppErrorReporter = koinInject()
    val preferencesRepository: PlayerPreferencesRepository = koinInject()
    val playerPreferences by preferencesRepository.preferences.collectAsStateWithLifecycle(initialValue = PlayerPreferences())
    val snackbarHostState = remember { SnackbarHostState() }

    fun createPlaybackSession(
        mediaStableId: String,
        title: String,
        posterUrl: String?,
        episodeId: String,
        episodeTitle: String,
        playbackUrl: PlaybackUrl
    ): PlaybackSession {
        val template = playerPreferences.webPlayerUrlTemplate
        val webPageUrl = if (playerPreferences.defaultEngine == "WEBVIEW" && template.isNotBlank()) {
            template.replace("{url}", Uri.encode(playbackUrl.url))
        } else null
        return PlaybackSession(mediaStableId, title, posterUrl, episodeId, episodeTitle, playbackUrl, webPageUrl)
    }

    val openIptvChannel: (IptvChannel) -> Unit = { channel ->
        val playbackUrl = PlaybackUrl(channel.streamUrl, channel.headers)
        playbackSession = createPlaybackSession(
            MediaId("iptv", channel.id).encoded,
            channel.name,
            channel.logoUrl,
            channel.id,
            "直播",
            playbackUrl
        )
    }

    LaunchedEffect(errorReporter) {
        errorReporter.errors.collect { error ->
            snackbarHostState.showSnackbar(error.message)
        }
    }

    BackHandler(enabled = selectedItemId != null || playbackSession != null) {
        if (playbackSession != null) playbackSession = null else selectedItemId = null
    }

    Surface(modifier = Modifier.fillMaxSize(), color = AppBg) {
        Box(Modifier.fillMaxSize()) {
            if (playbackSession != null) {
                PlayerScreen(playbackSession!!) { playbackSession = null }
            } else {
            if (useRail) {
                Row(Modifier.fillMaxSize()) {
                    NavigationRail(
                        selected = destination,
                        onSelect = {
                            destinationName = it.name
                            selectedItemId = null
                        }
                    )
                    Column(
                        Modifier.weight(1f).fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = horizontalPadding, vertical = 28.dp)
                    ) {
                        if (selectedItemId != null) {
                            DetailScreen(
                                selectedItemId!!,
                                twoPane = layout.useTwoPaneDetail,
                                onBack = { selectedItemId = null },
                                onPlay = { playbackUrl, media, episode ->
                                    playbackSession = createPlaybackSession(
                                        media.id,
                                        media.title,
                                        media.posterUrl,
                                        episode.id,
                                        episode.title,
                                        playbackUrl
                                    )
                                }
                            )
                        } else {
                            DestinationScreen(
                                destination,
                                searchText,
                                onSearchChange = { searchText = it },
                                onOpenDetail = { selectedItemId = it },
                                onPlayChannel = openIptvChannel
                            )
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.weight(1f).fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = horizontalPadding, vertical = 22.dp)
                    ) {
                        if (selectedItemId != null) {
                            DetailScreen(
                                selectedItemId!!,
                                twoPane = false,
                                onBack = { selectedItemId = null },
                onPlay = { playbackUrl, media, episode ->
                                    playbackSession = PlaybackSession(
                                        mediaStableId = media.id,
                                        title = media.title,
                                        posterUrl = media.posterUrl,
                                        episodeId = episode.id,
                                        episodeTitle = episode.title,
                                        playbackUrl = playbackUrl
                                    )
                                }
                            )
                        } else {
                            DestinationScreen(
                                destination,
                                searchText,
                                onSearchChange = { searchText = it },
                                onOpenDetail = { selectedItemId = it },
                                onPlayChannel = openIptvChannel
                            )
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
}

@Composable
private fun DestinationScreen(
    destination: Destination,
    searchText: String,
    onSearchChange: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onPlayChannel: (IptvChannel) -> Unit
) {
    Text(
        "HEZIPLAYER",
        color = Accent,
        fontSize = 10.sp,
        letterSpacing = 3.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(10.dp))
    Text(destination.label, color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(24.dp))

    when (destination) {
        Destination.HOME -> HomeScreen(onOpenDetail)
        Destination.IPTV -> IptvScreen(onPlayChannel)
        Destination.MOVIES -> BrowseScreen("电影", "从已启用的 TVBox 站点聚合电影内容。", MediaKind.MOVIE, onOpenDetail)
        Destination.SERIES -> BrowseScreen("剧集", "聚合剧集、综艺与动漫分类及内容。", MediaKind.SERIES, onOpenDetail)
        Destination.SEARCH -> SearchScreen(searchText, onSearchChange, onOpenDetail)
        Destination.LIBRARY -> LibraryScreen(onOpenDetail)
        Destination.SETTINGS -> SettingsScreen()
    }
}
