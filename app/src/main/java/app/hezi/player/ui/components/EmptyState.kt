package app.hezi.player.ui.components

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
internal fun EmptyState(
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
