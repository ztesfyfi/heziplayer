package app.hezi.player

import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.material3.Text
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
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.model.Episode
import app.hezi.player.domain.model.IptvChannel
import app.hezi.player.domain.model.MediaId
import app.hezi.player.domain.model.MediaKind
import app.hezi.player.domain.model.PlaybackUrl
import app.hezi.player.domain.preferences.PlayerPreferences
import app.hezi.player.domain.preferences.PlayerPreferencesRepository
import app.hezi.player.domain.playback.WebPlayerUrlTemplate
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.koin.compose.koinInject

private object AppRoute {
    const val HOME = "home"
    const val IPTV = "iptv"
    const val MOVIES = "movies"
    const val SERIES = "series"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val DETAIL = "detail/{itemId}"
    const val PLAYER = "player"

    fun detail(itemId: String): String = "detail/${Uri.encode(itemId)}"

    fun destination(route: String?): Destination = when (route) {
        IPTV -> Destination.IPTV
        MOVIES -> Destination.MOVIES
        SERIES -> Destination.SERIES
        SEARCH -> Destination.SEARCH
        LIBRARY -> Destination.LIBRARY
        SETTINGS -> Destination.SETTINGS
        else -> Destination.HOME
    }

    fun route(destination: Destination): String = when (destination) {
        Destination.HOME -> HOME
        Destination.IPTV -> IPTV
        Destination.MOVIES -> MOVIES
        Destination.SERIES -> SERIES
        Destination.SEARCH -> SEARCH
        Destination.LIBRARY -> LIBRARY
        Destination.SETTINGS -> SETTINGS
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { HeziPlayerApp(this) }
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
    val errorReporter: AppErrorReporter = koinInject()
    val preferencesRepository: PlayerPreferencesRepository = koinInject()
    val playerPreferences by preferencesRepository.preferences.collectAsStateWithLifecycle(
        initialValue = PlayerPreferences()
    )
    val snackbarHostState = remember { SnackbarHostState() }
    var playbackSession by remember { mutableStateOf<PlaybackSession?>(null) }
    var searchText by rememberSaveable { mutableStateOf("") }
    var selectedDestinationName by rememberSaveable { mutableStateOf(Destination.HOME.name) }

    LaunchedEffect(errorReporter) {
        errorReporter.errors.collect { error -> snackbarHostState.showSnackbar(error.message) }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = AppBg) {
        Box(Modifier.fillMaxSize()) {
            HeziPlayerNavigation(
                useRail = layout.useNavigationRail,
                horizontalPadding = layout.horizontalPaddingDp.dp,
                twoPaneDetail = layout.useTwoPaneDetail,
                searchText = searchText,
                onSearchChange = { searchText = it },
                selectedDestination = Destination.valueOf(selectedDestinationName),
                onDestinationSelected = { selectedDestinationName = it.name },
                createPlaybackSession = { mediaId, title, poster, episodeId, episodeTitle, url, episodes, episodeIndex ->
                    val webPageUrl = if (playerPreferences.defaultEngine == "WEBVIEW") {
                        WebPlayerUrlTemplate.expand(playerPreferences.webPlayerUrlTemplate, url.url)
                    } else null
                    PlaybackSession(mediaId, title, poster, episodeId, episodeTitle, url, webPageUrl, episodes, episodeIndex)
                },
                playbackSession = playbackSession,
                onPlaybackSessionChange = { playbackSession = it }
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
            )
        }
    }
}

@Composable
private fun HeziPlayerNavigation(
    useRail: Boolean,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    twoPaneDetail: Boolean,
    searchText: String,
    onSearchChange: (String) -> Unit,
    selectedDestination: Destination,
    onDestinationSelected: (Destination) -> Unit,
    createPlaybackSession: (String, String, String?, String, String, PlaybackUrl, List<Episode>, Int) -> PlaybackSession,
    playbackSession: PlaybackSession?,
    onPlaybackSessionChange: (PlaybackSession?) -> Unit
) {
    val navController = androidx.navigation.compose.rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isPlayer = currentRoute == AppRoute.PLAYER

    // Keep the selected top-level destination in sync when Back restores a saved tab.
    // Detail and player routes intentionally do not replace the active tab selection.
    LaunchedEffect(currentRoute) {
        val destination = when (currentRoute) {
            AppRoute.HOME,
            AppRoute.IPTV,
            AppRoute.MOVIES,
            AppRoute.SERIES,
            AppRoute.SEARCH,
            AppRoute.LIBRARY,
            AppRoute.SETTINGS -> AppRoute.destination(currentRoute)
            else -> null
        }
        destination?.let(onDestinationSelected)
    }

    val openDetail: (String) -> Unit = { itemId ->
        navController.navigate(AppRoute.detail(itemId))
    }
    val openChannel: (IptvChannel) -> Unit = { channel ->
        onPlaybackSessionChange(
            createPlaybackSession(
                MediaId("iptv", channel.id).encoded,
                channel.name,
                channel.logoUrl,
                channel.id,
                "直播",
                PlaybackUrl(channel.streamUrl, channel.headers),
                emptyList(),
                -1
            )
        )
        navController.navigate(AppRoute.PLAYER)
    }
    val openPlayback: (PlaybackUrl, app.hezi.player.domain.model.MediaItem, app.hezi.player.domain.model.Episode, List<Episode>, Int) -> Unit =
        { url, media, episode, episodes, episodeIndex ->
            onPlaybackSessionChange(
                createPlaybackSession(media.id, media.title, media.posterUrl, episode.id, episode.title, url, episodes, episodeIndex)
            )
            navController.navigate(AppRoute.PLAYER)
        }

    fun selectDestination(destination: Destination) {
        onDestinationSelected(destination)
        navController.navigate(AppRoute.route(destination)) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (isPlayer) {
        val session = playbackSession
        if (session != null) {
            PlayerScreen(session) {
                navController.popBackStack()
                onPlaybackSessionChange(null)
            }
        } else {
            LaunchedEffect(Unit) { navController.popBackStack() }
        }
        return
    }

    if (useRail) {
        Row(Modifier.fillMaxSize()) {
            NavigationRail(selectedDestination, ::selectDestination)
            NavHost(
                navController = navController,
                startDestination = AppRoute.HOME,
                modifier = Modifier.weight(1f).fillMaxSize()
            ) {
                addAppDestinations(
                    searchText = searchText,
                    onSearchChange = onSearchChange,
                    onOpenDetail = openDetail,
                    onPlayChannel = openChannel,
                    onPlay = openPlayback,
                    navController = navController,
                    horizontalPadding = horizontalPadding,
                    twoPaneDetail = twoPaneDetail
                )
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = AppRoute.HOME,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                addAppDestinations(
                    searchText = searchText,
                    onSearchChange = onSearchChange,
                    onOpenDetail = openDetail,
                    onPlayChannel = openChannel,
                    onPlay = openPlayback,
                    navController = navController,
                    horizontalPadding = horizontalPadding,
                    twoPaneDetail = false
                )
            }
            BottomNavigation(selectedDestination, ::selectDestination)
        }
    }
}

private fun androidx.navigation.NavGraphBuilder.addAppDestinations(
    searchText: String,
    onSearchChange: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onPlayChannel: (IptvChannel) -> Unit,
    onPlay: (PlaybackUrl, app.hezi.player.domain.model.MediaItem, app.hezi.player.domain.model.Episode, List<Episode>, Int) -> Unit,
    navController: NavHostController,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    twoPaneDetail: Boolean
) {
    fun androidx.navigation.NavGraphBuilder.addDestination(destination: Destination) {
        composable(AppRoute.route(destination)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = horizontalPadding, vertical = if (twoPaneDetail) 28.dp else 22.dp)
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
        }
    }

    Destination.entries.forEach { destination -> addDestination(destination) }

    composable(
        route = AppRoute.DETAIL,
        arguments = listOf(navArgument("itemId") { type = NavType.StringType })
    ) { entry ->
        val itemId = entry.arguments?.getString("itemId").orEmpty()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = 22.dp)
        ) {
            DetailScreen(
                itemId = itemId,
                twoPane = twoPaneDetail,
                onBack = { navController.popBackStack() },
                onPlay = onPlay
            )
        }
    }
}
