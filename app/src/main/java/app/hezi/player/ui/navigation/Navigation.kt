package app.hezi.player.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hezi.player.ui.theme.Accent
import app.hezi.player.ui.theme.SurfaceBg
import app.hezi.player.ui.theme.TextMain
import app.hezi.player.ui.theme.TextMuted

internal enum class Destination(val label: String, val symbol: String) {
    HOME("首页", "⌂"),
    IPTV("直播", "▶"),
    MOVIES("电影", "▣"),
    SERIES("剧集", "▤"),
    SEARCH("搜索", "⌕"),
    LIBRARY("片库", "♡"),
    SETTINGS("设置", "⚙")
}


@Composable
internal fun NavigationRail(selected: Destination, onSelect: (Destination) -> Unit) {
    Column(
        Modifier.width(218.dp).fillMaxSize().background(SurfaceBg).padding(horizontal = 17.dp, vertical = 28.dp).focusGroup()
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
internal fun BottomNavigation(selected: Destination, onSelect: (Destination) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(SurfaceBg).padding(horizontal = 4.dp, vertical = 8.dp).focusGroup(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        listOf(Destination.HOME, Destination.IPTV, Destination.MOVIES, Destination.SERIES, Destination.SEARCH, Destination.LIBRARY, Destination.SETTINGS).forEach {
            NavigationItem(it, selected == it, true) { onSelect(it) }
        }
    }
}

@Composable
internal fun NavigationItem(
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
            .fillMaxWidth(if (compact) 0.14f else 1f)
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

