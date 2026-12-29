package app.hezi.player

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF090B10)
private val Panel = Color(0xFF151923)
private val Accent = Color(0xFFE6B85C)
private val Muted = Color(0xFF9299A8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(9, 11, 16)
        window.navigationBarColor = android.graphics.Color.rgb(9, 11, 16)
        setContent {
            MaterialTheme {
                HeziPlayerApp()
            }
        }
    }
}

private enum class PlayerTab(val title: String, val subtitle: String) {
    Home("首页", "发现与继续观看"),
    Movies("影视", "电影、剧集与资源站"),
    Live("直播", "IPTV 频道与节目单"),
    Favorites("收藏", "喜欢的内容与频道"),
    Settings("设置", "播放、数据源与应用")
}

@Composable
private fun HeziPlayerApp() {
    val configuration = LocalConfiguration.current
    val wide = configuration.screenWidthDp >= 840
    val television = configuration.uiMode and Configuration.UI_MODE_TYPE_MASK ==
        Configuration.UI_MODE_TYPE_TELEVISION
    var selected by rememberSaveable { mutableStateOf(PlayerTab.Home.name) }
    val current = PlayerTab.valueOf(selected)

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        if (wide || television) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationPanel(
                    selected = current,
                    onSelect = { selected = it.name },
                    compact = false
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .padding(horizontal = if (television) 44.dp else 32.dp, vertical = 28.dp)
                ) {
                    PageContent(current, television)
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp)
                ) {
                    PageContent(current, false)
                }
                NavigationPanel(
                    selected = current,
                    onSelect = { selected = it.name },
                    compact = true
                )
            }
        }
    }
}

@Composable
private fun NavigationPanel(
    selected: PlayerTab,
    onSelect: (PlayerTab) -> Unit,
    compact: Boolean
) {
    if (compact) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Panel)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            PlayerTab.entries.forEach { tab ->
                NavItem(tab, selected == tab, onClick = { onSelect(tab) }, compact = true)
            }
        }
    } else {
        Column(
            modifier = Modifier
                .width(218.dp)
                .fillMaxSize()
                .background(Panel)
                .padding(horizontal = 18.dp, vertical = 30.dp)
        ) {
            Text("HEZI", color = Accent, fontSize = 25.sp, fontWeight = FontWeight.Black)
            Text("PLAYER", color = Muted, fontSize = 10.sp, letterSpacing = 3.sp)
            Spacer(Modifier.height(44.dp))
            PlayerTab.entries.forEach { tab ->
                NavItem(tab, selected == tab, onClick = { onSelect(tab) }, compact = false)
            }
            Spacer(Modifier.weight(1f))
            Text("HEZIPLAYER  ·  0.1.0", color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun NavItem(
    tab: PlayerTab,
    selected: Boolean,
    onClick: () -> Unit,
    compact: Boolean
) {
    val label = when (tab) {
        PlayerTab.Home -> "⌂"
        PlayerTab.Movies -> "▣"
        PlayerTab.Live -> "▤"
        PlayerTab.Favorites -> "♡"
        PlayerTab.Settings -> "⚙"
    }
    Surface(
        onClick = onClick,
        color = if (selected) Color(0xFF30291D) else Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .padding(vertical = if (compact) 0.dp else 5.dp)
            .focusable()
    ) {
        if (compact) {
            Column(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(label, color = if (selected) Accent else Muted, fontSize = 19.sp)
                Text(tab.title, color = if (selected) Accent else Muted, fontSize = 10.sp)
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = if (selected) Accent else Muted, fontSize = 19.sp)
                Spacer(Modifier.width(14.dp))
                Text(
                    tab.title,
                    color = if (selected) Color.White else Muted,
                    fontSize = 15.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun PageContent(tab: PlayerTab, television: Boolean) {
    Text(
        "HEZIPLAYER",
        color = Accent,
        fontSize = 11.sp,
        letterSpacing = 3.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(12.dp))
    Text(tab.title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
    Text(tab.subtitle, color = Muted, fontSize = 13.sp)
    Spacer(Modifier.height(28.dp))

    when (tab) {
        PlayerTab.Home -> HomeContent(television)
        PlayerTab.Movies -> EmptyModule("影视点播", "添加 TVBox 配置后，在这里浏览分类、搜索影片和选择播放线路。")
        PlayerTab.Live -> EmptyModule("电视直播", "支持导入 M3U、M3U8、TXT 与 XC 直播源，并逐步加入 EPG。")
        PlayerTab.Favorites -> EmptyModule("我的收藏", "收藏的影片、剧集和直播频道会集中显示在这里。")
        PlayerTab.Settings -> EmptyModule("应用设置", "管理影视源、直播源、播放内核、解码方式和数据备份。")
    }
}

@Composable
private fun HomeContent(television: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (television) 230.dp else 170.dp)
                .background(
                    brush = androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(Color(0xFF393021), Color(0xFF171B25), Color(0xFF11141B))
                    ),
                    shape = RoundedCornerShape(20.dp)
                )
                .padding(24.dp),
            contentAlignment = Alignment.BottomStart
        ) {
            Column {
                Text("YOUR SCREEN. YOUR CINEMA.", color = Accent, fontSize = 10.sp, letterSpacing = 2.sp)
                Spacer(Modifier.height(8.dp))
                Text("把喜欢的内容，\n放在一个播放器里。", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("影视点播  ·  IPTV 直播  ·  本地媒体", color = Muted, fontSize = 12.sp)
            }
        }
        Text("快速入口", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        val entries = listOf(
            "影视点播" to "TVBox 配置与影视资源站",
            "电视直播" to "M3U / TXT / XC 频道",
            "本地媒体" to "手机文件与 NAS 媒体",
            "数据源管理" to "添加、检测与整理订阅"
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (television) 4 else 2),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().height(if (television) 210.dp else 190.dp)
        ) {
            items(entries) { entry ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Panel, RoundedCornerShape(14.dp))
                        .padding(16.dp)
                        .height(76.dp)
                ) {
                    Text(entry.first, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(Modifier.height(7.dp))
                    Text(entry.second, color = Muted, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun EmptyModule(title: String, description: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Panel, RoundedCornerShape(18.dp))
            .padding(24.dp)
    ) {
        Column {
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Text(description, color = Muted, fontSize = 13.sp, lineHeight = 21.sp)
            Spacer(Modifier.height(18.dp))
            Text("功能正在分阶段接入", color = Accent, fontSize = 12.sp)
        }
    }
}
