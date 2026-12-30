package app.hezi.player.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import android.util.TypedValue
import android.view.View
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.hezi.player.data.playback.Media3PlaybackCoordinator
import app.hezi.player.domain.local.LocalMediaStore
import app.hezi.player.domain.error.AppErrorCategory
import app.hezi.player.domain.error.AppErrorReporter
import app.hezi.player.domain.local.WatchProgress
import app.hezi.player.domain.model.Episode
import app.hezi.player.domain.repository.MediaRepository
import app.hezi.player.domain.model.MediaId
import app.hezi.player.domain.model.PlaybackUrl
import app.hezi.player.domain.playback.PlaybackSource
import app.hezi.player.domain.playback.PlaybackTrackType
import app.hezi.player.domain.preferences.PlayerPreferences
import app.hezi.player.domain.preferences.PlayerPreferencesRepository
import app.hezi.player.ui.theme.TextMain
import app.hezi.player.ui.theme.TextMuted
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

data class PlaybackSession(
    val mediaStableId: String,
    val title: String,
    val posterUrl: String?,
    val episodeId: String,
    val episodeTitle: String,
    val playbackUrl: PlaybackUrl,
    val webPageUrl: String? = null,
    val episodes: List<Episode> = emptyList(),
    val episodeIndex: Int = -1
)

@Composable
internal fun PlayerScreen(
    session: PlaybackSession,
    onBack: () -> Unit
) {
    if (session.webPageUrl != null) {
        WebViewPlayerScreen(session.title, session.webPageUrl, onBack)
        return
    }
    var activeSession by remember(session) { mutableStateOf(session) }
    var handledEndEpisodeId by remember(session) { mutableStateOf<String?>(null) }
    val mediaRepository: MediaRepository = koinInject()
    val coordinator: Media3PlaybackCoordinator = koinInject()
    val localStore: LocalMediaStore = koinInject()
    val errorReporter: AppErrorReporter = koinInject()
    val preferencesRepository: PlayerPreferencesRepository = koinInject()
    val preferences by preferencesRepository.preferences.collectAsStateWithLifecycle(initialValue = PlayerPreferences())
    val latestPreferences by rememberUpdatedState(preferences)
    val state by coordinator.state.collectAsStateWithLifecycle()
    val latestState by rememberUpdatedState(state)
    val latestActiveSession by rememberUpdatedState(activeSession)
    var seekPreview by remember(session) { mutableStateOf<Float?>(null) }

    LaunchedEffect(preferences.playbackSpeed, preferences.subtitlesEnabled, preferences.preferredQuality) {
        coordinator.setPlaybackSpeed(preferences.playbackSpeed)
        coordinator.setSubtitlesEnabled(preferences.subtitlesEnabled)
        coordinator.setPreferredQuality(preferences.preferredQuality)
    }

    suspend fun persistProgress(
        sessionToPersist: PlaybackSession,
        positionMs: Long,
        durationMs: Long
    ) {
        if (!latestPreferences.rememberPlaybackPosition || durationMs <= 0L) return
        val identity = MediaId.parse(sessionToPersist.mediaStableId)
            ?: MediaId("local", sessionToPersist.mediaStableId)
        runCatching {
            localStore.saveProgress(
                WatchProgress(
                    stableId = sessionToPersist.mediaStableId,
                    providerId = identity.providerId,
                    contentId = identity.contentId,
                    title = sessionToPersist.title,
                    posterUrl = sessionToPersist.posterUrl,
                    episodeId = sessionToPersist.episodeId,
                    episodeTitle = sessionToPersist.episodeTitle,
                    positionMs = positionMs.coerceIn(0L, durationMs),
                    durationMs = durationMs,
                    completed = positionMs >= durationMs - 15_000L,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }.onFailure { errorReporter.report(AppErrorCategory.STORAGE, "保存观看进度失败", it) }
    }

    LaunchedEffect(activeSession) {
        val previous = try {
            if (preferences.rememberPlaybackPosition) localStore.getProgress(activeSession.mediaStableId) else null
        } catch (error: Throwable) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            errorReporter.report(AppErrorCategory.STORAGE, "读取观看进度失败", error)
            null
        }
        val resumePosition = previous
            ?.takeIf { it.episodeId == activeSession.episodeId && !it.completed }
            ?.positionMs ?: 0L
        coordinator.play(PlaybackSource.NativeStream(activeSession.playbackUrl), resumePosition)
        coordinator.setPlaybackSpeed(preferences.playbackSpeed)
        coordinator.setSubtitlesEnabled(preferences.subtitlesEnabled)
        coordinator.setPreferredQuality(preferences.preferredQuality)

        try {
            while (true) {
                delay(5_000)
                val snapshot = coordinator.state.value
                persistProgress(activeSession, snapshot.positionMs, snapshot.durationMs)
            }
        } finally {
            withContext(NonCancellable) {
                // A session handoff cancels this effect. Do not let the old effect stop the
                // decoder after the next episode has already started.
                if (latestActiveSession == activeSession) {
                    persistProgress(activeSession, latestState.positionMs, latestState.durationMs)
                    coordinator.stop()
                }
            }
        }
    }

    LaunchedEffect(state.playbackEnded, preferences.autoPlayNextEpisode) {
        if (!state.playbackEnded || !preferences.autoPlayNextEpisode) return@LaunchedEffect
        if (handledEndEpisodeId == activeSession.episodeId) return@LaunchedEffect

        handledEndEpisodeId = activeSession.episodeId
        val nextIndex = activeSession.episodeIndex + 1
        val nextEpisode = activeSession.episodes.getOrNull(nextIndex) ?: return@LaunchedEffect
        try {
            val nextUrl = mediaRepository.resolvePlaybackUrl(nextEpisode.id)
            val endedState = coordinator.state.value
            persistProgress(activeSession, endedState.positionMs, endedState.durationMs)
            activeSession = activeSession.copy(
                episodeId = nextEpisode.id,
                episodeTitle = nextEpisode.title,
                playbackUrl = nextUrl,
                episodeIndex = nextIndex
            )
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Throwable) {
            errorReporter.report(
                AppErrorCategory.PLAYBACK,
                "自动播放下一集失败：${nextEpisode.title}",
                error
            )
        }
    }


    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = onBack) { Text("返回详情") }
            Column(horizontalAlignment = Alignment.End) {
                Text(activeSession.title, color = TextMain, fontSize = 16.sp)
                Text(activeSession.episodeTitle, color = TextMuted, fontSize = 12.sp)
            }
        }

        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    player = coordinator.media3Player
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    subtitleView?.apply {
                        setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * preferences.subtitleScale)
                        visibility = if (preferences.subtitlesEnabled) View.VISIBLE else View.GONE
                    }
                }
            },
            update = { view ->
                view.player = coordinator.media3Player
                view.subtitleView?.apply {
                    setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * preferences.subtitleScale)
                    visibility = if (preferences.subtitlesEnabled) View.VISIBLE else View.GONE
                }
            }
        )

        if (state.errorMessage != null) {
            Text(state.errorMessage.orEmpty(), color = Color(0xFFFF8A80))
            Button(onClick = {
                handledEndEpisodeId = null
                coordinator.play(PlaybackSource.NativeStream(activeSession.playbackUrl), state.positionMs)
            }) {
                Text("重试播放")
            }
        } else if (state.isBuffering) {
            Text("正在缓冲…", color = TextMuted)
        }

        val audioTracks = state.tracks.filter { it.type == PlaybackTrackType.AUDIO }
        if (audioTracks.size > 1) {
            Text("音轨", color = TextMuted, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                audioTracks.forEach { track ->
                    Button(onClick = { coordinator.selectTrack(PlaybackTrackType.AUDIO, track.id) }) {
                        Text(if (track.selected) "✓ ${track.label}" else track.label)
                    }
                }
            }
        }
        val subtitleTracks = state.tracks.filter { it.type == PlaybackTrackType.SUBTITLE }
        if (subtitleTracks.isNotEmpty()) {
            Text("字幕", color = TextMuted, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Button(onClick = { coordinator.selectTrack(PlaybackTrackType.SUBTITLE, null) }) {
                    Text(if (subtitleTracks.none { it.selected }) "✓ 关闭" else "关闭")
                }
                subtitleTracks.forEach { track ->
                    Button(onClick = { coordinator.selectTrack(PlaybackTrackType.SUBTITLE, track.id) }) {
                        Text(if (track.selected) "✓ ${track.label}" else track.label)
                    }
                }
            }
        }

        Slider(
            value = seekPreview ?: if (state.durationMs > 0L) {
                state.positionMs.toFloat().coerceIn(0f, state.durationMs.toFloat())
            } else 0f,
            onValueChange = { seekPreview = it },
            onValueChangeFinished = {
                seekPreview?.let { coordinator.seekTo(it.toLong()) }
                seekPreview = null
            },
            valueRange = 0f..(state.durationMs.coerceAtLeast(1L).toFloat()),
            enabled = state.durationMs > 0L
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${formatTime(seekPreview?.toLong() ?: state.positionMs)} / ${formatTime(state.durationMs)}",
                color = TextMuted,
                fontSize = 12.sp
            )
            Button(onClick = {
                val speeds = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)
                val currentIndex = speeds.indexOfFirst { it == state.playbackSpeed }
                    .takeIf { it >= 0 } ?: 0
                coordinator.setPlaybackSpeed(speeds[(currentIndex + 1) % speeds.size])
            }) { Text("${state.playbackSpeed}×") }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { coordinator.seekTo((state.positionMs - 10_000L).coerceAtLeast(0L)) },
                enabled = state.durationMs > 0L
            ) { Text("-10秒") }
            Button(
                onClick = { if (state.isPlaying) coordinator.pause() else coordinator.resume() },
                enabled = state.errorMessage == null
            ) { Text(if (state.isPlaying) "暂停" else "播放") }
            Button(
                onClick = { coordinator.seekTo((state.positionMs + 30_000L).coerceAtMost(state.durationMs)) },
                enabled = state.durationMs > 0L
            ) { Text("+30秒") }
        }
    }
}

private fun formatTime(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0L) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}
