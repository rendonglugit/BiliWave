package com.biliwave.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.biliwave.app.navigation.TopLevelDestination
import com.biliwave.app.state.BiliWaveAppState
import com.biliwave.app.state.formatDurationMs
import com.biliwave.app.theme.BiliWaveColors
import com.biliwave.app.ui.screens.QueuePanel
import com.biliwave.app.ui.screens.TimedTextPanel
import com.biliwave.core.model.PlaybackState

@Composable
fun AdaptiveShell(
    appState: BiliWaveAppState,
    playback: PlaybackState,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BiliWaveColors.BackgroundPrimary)
    ) {
        val isWideScreen = maxWidth >= 840.dp

        if (isWideScreen) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    NavigationRail(
                        containerColor = BiliWaveColors.SurfaceElevated,
                        modifier = Modifier.width(88.dp).fillMaxHeight(),
                    ) {
                        TopLevelDestination.entries.forEach { dest ->
                            NavigationRailItem(
                                selected = appState.selectedDestination == dest,
                                onClick = { appState.selectDestination(dest) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        content()
                    }
                    if (appState.isDesktopSidePanelVisible) {
                        VerticalDivider(color = BiliWaveColors.DividerSubtle, thickness = 1.dp)
                        DesktopSidePanel(
                            state = appState,
                            playback = playback,
                            modifier = Modifier
                                .width(320.dp)
                                .fillMaxHeight()
                                .background(BiliWaveColors.SurfaceElevated)
                                .padding(14.dp),
                        )
                    }
                }
                HorizontalDivider(color = BiliWaveColors.DividerSubtle, thickness = 1.dp)
                DesktopBottomPlayerBar(
                    playback = playback,
                    positionFlow = appState.positionMs,
                    fallbackTrack = appState.queue.getOrNull(appState.currentQueueIndex),
                    streamNotice = appState.activeStreamNotice,
                    shuffleEnabled = appState.shuffleEnabled,
                    isSidePanelVisible = appState.isDesktopSidePanelVisible,
                    onTogglePlayPause = { appState.togglePlayPause() },
                    onPlayNext = { appState.playNext() },
                    onPlayPrevious = { appState.playPrevious() },
                    onToggleShuffle = { appState.toggleShuffle() },
                    onSeekTo = { appState.seekTo(it) },
                    onVolumeChange = { appState.setVolume(it) },
                    onToggleSidePanel = {
                        appState.isDesktopSidePanelVisible = !appState.isDesktopSidePanelVisible
                    },
                    onOpenFullPlayer = { appState.isFullPlayerVisible = true },
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .statusBarsPadding(),
                ) {
                    content()
                }
                MobileMiniPlayer(
                    playback = playback,
                    fallbackTrack = appState.queue.getOrNull(appState.currentQueueIndex),
                    onTogglePlayPause = { appState.togglePlayPause() },
                    onOpenFullPlayer = { appState.isFullPlayerVisible = true },
                )
                NavigationBar(containerColor = BiliWaveColors.SurfaceElevated) {
                    TopLevelDestination.entries.forEach { dest ->
                        NavigationBarItem(
                            selected = appState.selectedDestination == dest,
                            onClick = { appState.selectDestination(dest) },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopSidePanel(
    state: BiliWaveAppState,
    playback: PlaybackState,
    modifier: Modifier = Modifier,
) {
    var tab by remember { mutableStateOf(0) } // 0: 队列, 1: 字幕/歌词
    Column(modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("播放队列", "字幕 / 歌词").forEachIndexed { idx, label ->
                FilterChip(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    label = { Text(label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BiliWaveColors.AccentPrimary.copy(alpha = 0.18f),
                        selectedLabelColor = BiliWaveColors.AccentPrimary,
                        containerColor = BiliWaveColors.BackgroundPrimary,
                        labelColor = BiliWaveColors.TextSecondary,
                    ),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (tab == 0) {
            QueuePanel(state = state, playback = playback, modifier = Modifier.fillMaxSize())
        } else {
            TimedTextPanel(state = state, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun MobileMiniPlayer(
    playback: PlaybackState,
    fallbackTrack: com.biliwave.core.model.BiliAudioTrack?,
    onTogglePlayPause: () -> Unit,
    onOpenFullPlayer: () -> Unit,
) {
    val track = playback.currentTrack ?: fallbackTrack
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .background(BiliWaveColors.SurfaceHover)
            .clickable(onClick = onOpenFullPlayer)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = track?.coverUrl,
                contentDescription = track?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BiliWaveColors.SurfaceElevated),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = track?.partTitle ?: track?.title ?: "未在播放",
                    color = BiliWaveColors.TextPrimary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = playback.errorMessage ?: track?.uploaderName ?: "点击搜索或选择 B站音频",
                    color = if (playback.errorMessage != null) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onTogglePlayPause) {
            Icon(
                imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = "播放/暂停",
                tint = BiliWaveColors.TextPrimary,
            )
        }
    }
}

@Composable
private fun DesktopBottomPlayerBar(
    playback: PlaybackState,
    positionFlow: StateFlow<Long>,
    fallbackTrack: com.biliwave.core.model.BiliAudioTrack?,
    streamNotice: String?,
    shuffleEnabled: Boolean,
    isSidePanelVisible: Boolean,
    onTogglePlayPause: () -> Unit,
    onPlayNext: () -> Unit,
    onPlayPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleSidePanel: () -> Unit,
    onOpenFullPlayer: () -> Unit,
) {
    val track = playback.currentTrack ?: fallbackTrack
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp)
            .background(BiliWaveColors.SurfaceElevated)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpenFullPlayer),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = track?.coverUrl,
                contentDescription = track?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BiliWaveColors.SurfaceHover),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = track?.partTitle ?: track?.title ?: "BiliWave · 极致暗色音频播放",
                    color = BiliWaveColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = playback.errorMessage ?: track?.uploaderName ?: "搜索关键词或粘贴 BV 号开始",
                    color = if (playback.errorMessage != null) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1.3f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = if (shuffleEnabled) "随机播放: 开" else "随机播放: 关",
                        tint = if (shuffleEnabled) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onPlayPrevious) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = BiliWaveColors.TextPrimary)
                }
                IconButton(onClick = onTogglePlayPause) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "播放/暂停",
                        tint = BiliWaveColors.AccentPrimary,
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = onPlayNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = BiliWaveColors.TextPrimary)
                }
            }
            DesktopSeekSlider(
                positionFlow = positionFlow,
                durationMs = playback.durationMs,
                onSeekTo = onSeekTo,
            )
        }

        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DesktopPositionDurationText(
                positionFlow = positionFlow,
                durationMs = playback.durationMs,
                playbackSpeed = playback.playbackSpeed,
                streamNotice = streamNotice,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "音量",
                tint = BiliWaveColors.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
            Slider(
                value = playback.volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = BiliWaveColors.TextPrimary,
                    activeTrackColor = BiliWaveColors.AccentPrimary,
                    inactiveTrackColor = BiliWaveColors.DividerSubtle,
                ),
                modifier = Modifier.width(86.dp),
            )
            IconButton(onClick = onToggleSidePanel) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = "队列与歌词侧栏",
                    tint = if (isSidePanelVisible) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
                )
            }
            IconButton(onClick = onOpenFullPlayer) {
                Icon(Icons.Rounded.OpenInFull, contentDescription = "展开全屏播放器", tint = BiliWaveColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun DesktopSeekSlider(
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
) {
    val positionMs by positionFlow.collectAsState()
    val duration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragPositionMs by remember { mutableStateOf(0L) }
    val displayPos = if (isDragging) dragPositionMs else positionMs.coerceIn(0L, duration)

    Slider(
        value = displayPos.toFloat(),
        onValueChange = {
            isDragging = true
            dragPositionMs = it.toLong().coerceIn(0L, duration)
        },
        onValueChangeFinished = {
            onSeekTo(dragPositionMs)
            isDragging = false
        },
        valueRange = 0f..duration.toFloat(),
        colors = SliderDefaults.colors(
            thumbColor = BiliWaveColors.AccentPrimary,
            activeTrackColor = BiliWaveColors.AccentPrimary,
            inactiveTrackColor = BiliWaveColors.DividerSubtle,
        ),
        modifier = Modifier.fillMaxWidth().height(18.dp),
    )
}

@Composable
private fun DesktopPositionDurationText(
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    playbackSpeed: Float,
    streamNotice: String?,
    modifier: Modifier = Modifier,
) {
    val positionMs by positionFlow.collectAsState()
    Text(
        text = "${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs)} · ${playbackSpeed}x${streamNotice?.let { " · $it" } ?: ""}",
        color = BiliWaveColors.TextSecondary,
        fontSize = 11.sp,
        style = TextStyle(fontFeatureSettings = "tnum"),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
