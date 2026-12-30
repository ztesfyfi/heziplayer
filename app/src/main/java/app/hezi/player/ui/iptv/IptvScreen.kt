package app.hezi.player.ui.iptv

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.hezi.player.data.iptv.IptvFormat
import app.hezi.player.domain.model.IptvChannel
import app.hezi.player.ui.theme.Accent
import app.hezi.player.ui.theme.SurfaceBg
import app.hezi.player.ui.theme.TextMain
import app.hezi.player.ui.theme.TextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import java.io.IOException

@Composable
internal fun IptvScreen(onPlay: (IptvChannel) -> Unit) {
    val context = LocalContext.current
    val viewModel: IptvViewModel = koinViewModel()
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedSourceId.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var remoteUrl by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val content = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: throw IOException("无法读取播放列表文件")
                    }
                    val filename = uri.lastPathSegment.orEmpty().substringAfterLast('/')
                    val format = if (filename.substringBefore('?').endsWith(".txt", true)) IptvFormat.TXT else IptvFormat.M3U
                    viewModel.import(filename.substringAfterLast(':').ifBlank { "本地 IPTV 播放列表" }, format, content)
                }.onFailure { statusError ->
                    // The ViewModel reports parser and persistence errors; this branch is for file I/O only.
                    viewModel.import("本地 IPTV 播放列表", IptvFormat.M3U, "")
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("IPTV 直播", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("导入自己的 M3U / TXT 播放列表。频道和分组保存在本机数据库中。", color = TextMuted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { filePicker.launch(arrayOf("*/*")) }) { Text("导入本地文件") }
        }
        OutlinedTextField(
            value = remoteUrl,
            onValueChange = { remoteUrl = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("HTTPS 播放列表地址") },
            placeholder = { Text("https://example.com/playlist.m3u") }
        )
        Button(
            onClick = {
                val format = if (remoteUrl.substringBefore('?').endsWith(".txt", true)) IptvFormat.TXT else IptvFormat.M3U
                viewModel.importFromUrl("远程 IPTV 播放列表", remoteUrl.trim(), format)
            },
            enabled = remoteUrl.isNotBlank()
        ) { Text("从 HTTPS 导入") }
        if (status.isNotBlank()) Text(status, color = Accent, fontSize = 12.sp)

        Text("已保存数据源（${sources.size}）", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (sources.isEmpty()) {
            Text("尚未导入 IPTV 数据源。", color = TextMuted, fontSize = 12.sp)
        }
        sources.forEach { source ->
            Row(
                Modifier.fillMaxWidth().background(SurfaceBg, RoundedCornerShape(12.dp))
                    .clickable(enabled = source.enabled) { viewModel.selectSource(source.id) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(source.name, color = if (selectedId == source.id) Accent else TextMain, fontSize = 13.sp)
                    Text("${source.format} · ${source.groupCount} 组 · ${source.channelCount} 台", color = TextMuted, fontSize = 10.sp)
                }
                Checkbox(checked = source.enabled, onCheckedChange = { viewModel.setEnabled(source.id, it) })
                Text("删除", color = TextMuted, modifier = Modifier.clickable { viewModel.remove(source.id) }.padding(6.dp))
            }
        }

        if (selectedId != null) {
            Spacer(Modifier.height(4.dp))
            Text("频道列表", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            groups.forEach { group ->
                Text(group.name, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                group.channels.forEach { channel ->
                    Row(
                        Modifier.fillMaxWidth().background(SurfaceBg, RoundedCornerShape(10.dp))
                            .clickable { onPlay(channel) }.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(channel.name, color = TextMain, fontSize = 13.sp)
                            if (channel.epgChannelId != null) {
                                Text("EPG：${channel.epgChannelId}", color = TextMuted, fontSize = 10.sp)
                            }
                        }
                        Text("播放  ▶", color = Accent, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
