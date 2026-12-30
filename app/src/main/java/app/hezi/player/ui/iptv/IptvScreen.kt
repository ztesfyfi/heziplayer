package app.hezi.player.ui.iptv

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import app.hezi.player.data.iptv.IptvSourceSummary
import app.hezi.player.domain.model.IptvChannel
import app.hezi.player.domain.model.IptvGroup
import app.hezi.player.ui.theme.Accent
import app.hezi.player.ui.theme.SurfaceBg
import app.hezi.player.ui.theme.TextMain
import app.hezi.player.ui.theme.TextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import java.io.IOException
import java.io.ByteArrayOutputStream

private sealed interface IptvListRow {
    val key: String
    data class GroupHeader(override val key: String, val title: String) : IptvListRow
    data class ChannelRow(override val key: String, val channel: IptvChannel) : IptvListRow
}

private fun buildIptvRows(groups: List<IptvGroup>): List<IptvListRow> = buildList {
    groups.forEachIndexed { groupIndex, group ->
        add(IptvListRow.GroupHeader("group-$groupIndex-${group.name}", group.name))
        group.channels.forEachIndexed { channelIndex, channel ->
            add(IptvListRow.ChannelRow("channel-$groupIndex-$channelIndex-${channel.name}", channel))
        }
    }
}

@Composable
internal fun IptvScreen(onPlay: (IptvChannel) -> Unit) {
    val context = LocalContext.current
    val viewModel: IptvViewModel = koinViewModel()
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val epgGuide by viewModel.epgGuide.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedSourceId.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val channelRows = remember(groups) { buildIptvRows(groups) }
    var remoteUrl by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }
    var xtreamServer by remember { mutableStateOf("") }
    var xtreamUsername by remember { mutableStateOf("") }
    var xtreamPassword by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val content = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val output = ByteArrayOutputStream()
                            val buffer = ByteArray(8 * 1024)
                            var total = 0
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > 20 * 1024 * 1024) {
                                    throw IOException("播放列表超过 20 MiB 限制")
                                }
                                output.write(buffer, 0, count)
                            }
                            output.toString(Charsets.UTF_8.name())
                        } ?: throw IOException("无法读取播放列表文件")
                    }
                    val filename = uri.lastPathSegment.orEmpty().substringAfterLast('/')
                    val format = if (filename.substringBefore('?').endsWith(".txt", true)) IptvFormat.TXT else IptvFormat.M3U
                    viewModel.importPlaylist(filename.substringAfterLast(':').ifBlank { "本地 IPTV 播放列表" }, format, content)
                }.onFailure { error ->
                    viewModel.reportImportError(error.message ?: "读取 IPTV 文件失败")
                }
            }
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item(key = "iptv-import-form") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("IPTV 直播", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("导入自己的 M3U / TXT 播放列表。频道和分组保存在本机数据库中。", color = TextMuted, fontSize = 12.sp)
                Button(onClick = { filePicker.launch(arrayOf("*/*")) }) { Text("导入本地文件") }
                OutlinedTextField(
                    value = remoteUrl, onValueChange = { remoteUrl = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("HTTP(S) 播放列表地址") },
                    placeholder = { Text("http://192.168.1.10:8080/playlist.m3u") }
                )
                Text("支持 NAS、Docker 映射端口和局域网 HTTP 地址。HTTP 内容未加密，请仅使用可信网络和可信服务端。", color = TextMuted, fontSize = 10.sp)
                Button(
                    onClick = {
                        val format = if (remoteUrl.substringBefore('?').endsWith(".txt", true)) IptvFormat.TXT else IptvFormat.M3U
                        viewModel.importFromUrl("远程 IPTV 播放列表", remoteUrl.trim(), format)
                    },
                    enabled = remoteUrl.isNotBlank()
                ) { Text("从 HTTP(S) 导入") }
                Text("Xtream Codes", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = xtreamServer, onValueChange = { xtreamServer = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("服务端 HTTP(S) 地址") },
                    placeholder = { Text("http://192.168.1.10:8080") }
                )
                OutlinedTextField(
                    value = xtreamUsername, onValueChange = { xtreamUsername = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("用户名") }
                )
                OutlinedTextField(
                    value = xtreamPassword, onValueChange = { xtreamPassword = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("密码") }, visualTransformation = PasswordVisualTransformation()
                )
                Text("支持内网 HTTP(S)。HTTP 会明文传输账号密码；返回的频道地址可能包含凭据，并会保存在本机以供播放。", color = TextMuted, fontSize = 10.sp)
                Button(
                    onClick = {
                        viewModel.importFromXtreamCodes("Xtream Codes", xtreamServer.trim(), xtreamUsername.trim(), xtreamPassword)
                        xtreamPassword = ""
                    },
                    enabled = xtreamServer.isNotBlank() && xtreamUsername.isNotBlank() && xtreamPassword.isNotBlank()
                ) { Text("导入 Xtream Codes") }
                if (status.isNotBlank()) Text(status, color = Accent, fontSize = 12.sp)
                Text("已保存数据源（${sources.size}）", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                if (sources.isEmpty()) Text("尚未导入 IPTV 数据源。", color = TextMuted, fontSize = 12.sp)
            }
        }

        items(sources, key = { "source-${it.id}" }) { source ->
            SourceCard(source, selectedId == source.id, viewModel)
        }

        if (selectedId != null) {
            item(key = "iptv-epg-form") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = epgUrl, onValueChange = { epgUrl = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("XMLTV EPG HTTP(S) 地址") },
                        placeholder = { Text("http://192.168.1.10:8080/epg.xml") }
                    )
                    Button(
                        onClick = { selectedId?.let { viewModel.importEpgFromUrl(it, epgUrl.trim()) } },
                        enabled = epgUrl.isNotBlank()
                    ) { Text("导入节目单") }
                    Text("频道列表", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            items(channelRows, key = { it.key }) { row ->
                when (row) {
                    is IptvListRow.GroupHeader -> Text(
                        row.title, color = Accent, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    )
                    is IptvListRow.ChannelRow -> ChannelCard(row.channel, epgGuide, onPlay)
                }
            }
        }
    }
}

@Composable
private fun SourceCard(source: IptvSourceSummary, selected: Boolean, viewModel: IptvViewModel) {
    Row(
        Modifier.fillMaxWidth().background(SurfaceBg, RoundedCornerShape(12.dp))
            .clickable(enabled = source.enabled) { viewModel.selectSource(source.id) }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(source.name, color = if (selected) Accent else TextMain, fontSize = 13.sp)
            Text(
                "${source.format} · ${source.groupCount} 组 · ${source.channelCount} 台" +
                    if (source.hasEpg) " · 已有 EPG" else "",
                color = TextMuted, fontSize = 10.sp
            )
        }
        Checkbox(checked = source.enabled, onCheckedChange = { viewModel.setEnabled(source.id, it) })
        Text("删除", color = TextMuted, modifier = Modifier.clickable { viewModel.remove(source.id) }.padding(6.dp))
    }
}

@Composable
private fun ChannelCard(
    channel: IptvChannel,
    epgGuide: app.hezi.player.data.iptv.EpgGuide,
    onPlay: (IptvChannel) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().background(SurfaceBg, RoundedCornerShape(10.dp))
            .clickable { onPlay(channel) }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(channel.name, color = TextMain, fontSize = 13.sp)
            channel.epgChannelId?.let { epgId ->
                val now = System.currentTimeMillis()
                val schedule = epgGuide.programmes[epgId].orEmpty()
                val current = schedule.firstOrNull { now >= it.startTimeMs && now < it.endTimeMs }
                val next = schedule.firstOrNull { it.startTimeMs > now }
                if (current != null) Text("正在播：${current.title}", color = Accent, fontSize = 10.sp, maxLines = 1)
                if (next != null) Text("接下来：${next.title}", color = TextMuted, fontSize = 10.sp, maxLines = 1)
            }
        }
        Text("播放  ▶", color = Accent, fontSize = 12.sp)
    }
}
