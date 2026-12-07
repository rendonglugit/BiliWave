package com.biliwave.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.biliwave.app.state.BiliWaveAppState
import com.biliwave.app.state.formatDurationMs
import com.biliwave.app.theme.BiliWaveColors
import com.biliwave.core.model.PlaybackState
import com.biliwave.core.model.RepeatMode
import com.biliwave.core.model.SleepTimerOption
import com.biliwave.core.model.TimedTextSourceType

private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)

@Composable
fun FullPlayerScreen(
    state: BiliWaveAppState,
    playback: PlaybackState,
    onClose: () -> Unit,
) {
    val track = playback.currentTrack ?: state.queue.getOrNull(state.currentQueueIndex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BiliWaveColors.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "收起播放器",
                    tint = BiliWaveColors.TextPrimary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = playback.errorMessage ?: state.activeStreamNotice ?: "纯音频播放",
                color = if (playback.errorMessage != null) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    state.isLyricsViewVisible = !state.isLyricsViewVisible
                    if (state.isLyricsViewVisible) state.isQueuePanelVisible = false
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "字幕与歌词",
                        tint = if (state.isLyricsViewVisible) BiliWaveColors.AccentPrimary else BiliWaveColors.TextPrimary,
                    )
                }
                IconButton(onClick = {
                    state.isQueuePanelVisible = !state.isQueuePanelVisible
                    if (state.isQueuePanelVisible) state.isLyricsViewVisible = false
                }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "播放队列",
                        tint = if (state.isQueuePanelVisible) BiliWaveColors.AccentPrimary else BiliWaveColors.TextPrimary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            state.isQueuePanelVisible -> {
                QueuePanel(
                    state = state,
                    playback = playback,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
            state.isLyricsViewVisible -> {
                TimedTextPanel(
                    state = state,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = track?.coverUrl,
                        contentDescription = track?.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(260.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(BiliWaveColors.SurfaceElevated),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = track?.partTitle ?: track?.title ?: "未选择音频",
            color = BiliWaveColors.TextPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = track?.let { "${it.uploaderName} · ${it.title}" } ?: "去搜索一首歌曲或播客吧",
                color = if (track != null && track.uploaderMid > 0L) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (track != null && track.uploaderMid > 0L) {
                    Modifier.clickable {
                        onClose()
                        state.openUploaderSpace(track.uploaderMid, track.uploaderName)
                    }
                } else {
                    Modifier
                },
            )
        }

        if (track != null) {
            Spacer(modifier = Modifier.height(6.dp))
            val isDownloaded = state.offlineTracks.any { it.bvid == track.bvid && it.cid == track.cid }
            val isDownloading = state.downloadingCids.contains(track.cid)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {
                    onClose()
                    state.openCollectionDetail(track.bvid)
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = "查看原视频/分P详情",
                        tint = BiliWaveColors.TextSecondary,
                    )
                }
                IconButton(onClick = { state.playlistPickerTracks = listOf(track) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "加入本地歌单",
                        tint = BiliWaveColors.TextSecondary,
                    )
                }
                IconButton(
                    onClick = { if (!isDownloaded && !isDownloading) state.downloadTracksOffline(listOf(track)) },
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = BiliWaveColors.AccentPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                            contentDescription = if (isDownloaded) "已离线缓存" else "离线缓存",
                            tint = if (isDownloaded) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        FullPlayerProgressSection(
            positionFlow = state.positionMs,
            durationMs = playback.durationMs,
            onSeekTo = { state.seekTo(it) },
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconButton(onClick = { state.playPrevious() }) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = BiliWaveColors.TextPrimary, modifier = Modifier.size(30.dp))
            }
            IconButton(onClick = { state.seekBy(-15_000L) }) {
                Icon(Icons.Rounded.Replay10, contentDescription = "后退15秒", tint = BiliWaveColors.TextPrimary, modifier = Modifier.size(28.dp))
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(BiliWaveColors.AccentPrimary)
                    .clickable { state.togglePlayPause() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "播放/暂停",
                    tint = Color.Black,
                    modifier = Modifier.size(34.dp),
                )
            }
            IconButton(onClick = { state.seekBy(15_000L) }) {
                Icon(Icons.Rounded.Forward10, contentDescription = "前进15秒", tint = BiliWaveColors.TextPrimary, modifier = Modifier.size(28.dp))
            }
            IconButton(onClick = { state.playNext() }) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = BiliWaveColors.TextPrimary, modifier = Modifier.size(30.dp))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SPEED_OPTIONS.forEach { speed ->
                    val selected = playback.playbackSpeed == speed
                    FilterChip(
                        selected = selected,
                        onClick = { state.setPlaybackSpeed(speed) },
                        label = {
                            Text(
                                text = "${speed}x",
                                fontSize = 11.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BiliWaveColors.AccentPrimary.copy(alpha = 0.18f),
                            selectedLabelColor = BiliWaveColors.AccentPrimary,
                            containerColor = BiliWaveColors.SurfaceElevated,
                            labelColor = BiliWaveColors.TextSecondary,
                        ),
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                val timerActive = state.sleepTimerOption != SleepTimerOption.OFF
                IconButton(onClick = { state.isSleepTimerDialogVisible = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = "睡眠定时",
                        tint = if (timerActive) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
                    )
                }
                state.sleepTimerRemainingMs?.let { rem ->
                    Text(
                        text = formatDurationMs(rem),
                        color = BiliWaveColors.AccentPrimary,
                        fontSize = 11.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                IconButton(onClick = { state.toggleShuffle() }) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = if (state.shuffleEnabled) "随机播放: 开" else "随机播放: 关",
                        tint = if (state.shuffleEnabled) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
                    )
                }
                IconButton(onClick = { state.cycleRepeatMode() }) {
                    val icon = when (playback.repeatMode) {
                        RepeatMode.ONE -> Icons.Rounded.RepeatOne
                        else -> Icons.Rounded.Repeat
                    }
                    val tint = if (playback.repeatMode == RepeatMode.OFF) {
                        BiliWaveColors.TextSecondary
                    } else {
                        BiliWaveColors.AccentPrimary
                    }
                    Icon(icon, contentDescription = "循环模式: ${playback.repeatMode}", tint = tint)
                }
            }
        }
    }

    if (state.isSleepTimerDialogVisible) {
        SleepTimerDialog(
            currentOption = state.sleepTimerOption,
            remainingMs = state.sleepTimerRemainingMs,
            onSelect = { state.selectSleepTimer(it) },
            onCustomMinutes = { state.setCustomSleepTimerMinutes(it) },
            onDismiss = { state.isSleepTimerDialogVisible = false },
        )
    }
}

@Composable
fun QueuePanel(
    state: BiliWaveAppState,
    playback: PlaybackState,
    modifier: Modifier = Modifier,
) {
    val track = playback.currentTrack ?: state.queue.getOrNull(state.currentQueueIndex)
    Column(modifier = modifier) {
        Text(
            text = "当前播放队列 (${state.queue.size})",
            color = BiliWaveColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.queue, key = { "${it.bvid}_${it.cid}" }) { item ->
                val active = track?.cid == item.cid && track.bvid == item.bvid
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) BiliWaveColors.SurfaceHover else BiliWaveColors.SurfaceElevated)
                        .clickable { state.playTrack(item, state.queue) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "P${item.pageIndex}",
                        color = if (active) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.width(38.dp),
                    )
                    Text(
                        text = item.partTitle ?: item.title,
                        color = if (active) BiliWaveColors.AccentPrimary else BiliWaveColors.TextPrimary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatDurationMs(item.durationMs),
                        color = BiliWaveColors.TextSecondary,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}

@Composable
private fun FullPlayerProgressSection(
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
        modifier = Modifier.fillMaxWidth(),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = formatDurationMs(displayPos),
            color = BiliWaveColors.TextSecondary,
            fontSize = 12.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Text(
            text = formatDurationMs(durationMs),
            color = BiliWaveColors.TextSecondary,
            fontSize = 12.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
fun TimedTextPanel(
    state: BiliWaveAppState,
    modifier: Modifier = Modifier,
) {
    val positionMs by state.positionMs.collectAsState()
    val lines = when (state.activeTextSource) {
        TimedTextSourceType.CC_SUBTITLE -> state.ccSubtitleLines
        TimedTextSourceType.LRC_LYRIC -> state.lrcLyricLines
    }
    val activeIndex = lines.indexOfLast { it.startMs <= positionMs }
    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex, state.activeTextSource, lines.size) {
        if (activeIndex in lines.indices) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TimedTextSourceType.entries.forEach { source ->
                FilterChip(
                    selected = state.activeTextSource == source,
                    onClick = { state.activeTextSource = source },
                    label = { Text(source.label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BiliWaveColors.AccentPrimary.copy(alpha = 0.18f),
                        selectedLabelColor = BiliWaveColors.AccentPrimary,
                        containerColor = BiliWaveColors.SurfaceElevated,
                        labelColor = BiliWaveColors.TextSecondary,
                    ),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "点击任意行可跳转进度",
                color = BiliWaveColors.TextSecondary,
                fontSize = 11.sp,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        when {
            state.isLoadingTimedText -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BiliWaveColors.AccentPrimary)
                }
            }
            lines.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (state.activeTextSource == TimedTextSourceType.CC_SUBTITLE) {
                            state.timedTextNotice ?: "暂无 CC 字幕"
                        } else {
                            "未匹配到同步歌词"
                        },
                        color = BiliWaveColors.TextSecondary,
                        fontSize = 13.sp,
                    )
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(lines.size) { index ->
                        val line = lines[index]
                        val isActive = index == activeIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isActive) BiliWaveColors.SurfaceHover else Color.Transparent)
                                .clickable { state.seekTo(line.startMs) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = formatDurationMs(line.startMs),
                                color = if (isActive) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
                                fontSize = 11.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.width(48.dp),
                            )
                            Text(
                                text = line.text,
                                color = if (isActive) BiliWaveColors.TextPrimary else BiliWaveColors.TextSecondary,
                                fontSize = if (isActive) 15.sp else 14.sp,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepTimerDialog(
    currentOption: SleepTimerOption,
    remainingMs: Long?,
    onSelect: (SleepTimerOption) -> Unit,
    onCustomMinutes: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var customInput by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BiliWaveColors.SurfaceElevated,
        titleContentColor = BiliWaveColors.TextPrimary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("睡眠定时", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                remainingMs?.let {
                    Text(
                        text = "剩余 ${formatDurationMs(it)}",
                        color = BiliWaveColors.AccentPrimary,
                        fontSize = 13.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SleepTimerOption.entries.filter { it != SleepTimerOption.CUSTOM }.forEach { option ->
                    val selected = option == currentOption
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) BiliWaveColors.SurfaceHover else Color.Transparent)
                            .clickable { onSelect(option) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = option.label,
                            color = if (selected) BiliWaveColors.AccentPrimary else BiliWaveColors.TextPrimary,
                            fontSize = 14.sp,
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = BiliWaveColors.AccentPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = customInput,
                        onValueChange = { customInput = it.filter { ch -> ch.isDigit() } },
                        singleLine = true,
                        placeholder = { Text("自定义分钟", color = BiliWaveColors.TextSecondary, fontSize = 12.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            customInput.toIntOrNull()?.takeIf { it > 0 }?.let(onCustomMinutes)
                        },
                    ) {
                        Text("启动", color = BiliWaveColors.AccentPrimary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", color = BiliWaveColors.TextSecondary)
            }
        },
    )
}
