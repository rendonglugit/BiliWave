package com.biliwave.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.biliwave.app.state.BiliWaveAppState
import com.biliwave.app.state.formatDurationMs
import com.biliwave.app.theme.BiliWaveColors
import com.biliwave.core.model.BiliAudioTrack

@Composable
fun MediaDetailScreen(
    state: BiliWaveAppState,
    currentPlayingCid: Long?,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BiliWaveColors.BackgroundPrimary)
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { state.closeCollectionDetail() }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = BiliWaveColors.TextPrimary,
                )
            }
            Text(
                text = "音频 / 分P 详情",
                color = BiliWaveColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        when {
            state.isLoadingDetail -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BiliWaveColors.AccentPrimary)
                }
            }
            state.detailError != null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(state.detailError ?: "", color = BiliWaveColors.AccentPrimary)
                }
            }
            state.selectedCollection != null -> {
                val collection = state.selectedCollection!!
                var showSeasonList by remember(collection.bvid) { mutableStateOf(false) }
                val sourceList = if (showSeasonList && collection.seasonEpisodes.isNotEmpty()) {
                    collection.seasonEpisodes
                } else {
                    collection.parts
                }
                val displayParts = if (state.reversePartsOrder) {
                    sourceList.reversed()
                } else {
                    sourceList
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(BiliWaveColors.SurfaceElevated)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = collection.coverUrl,
                        contentDescription = collection.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(104.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BiliWaveColors.SurfaceHover),
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = collection.title,
                            color = BiliWaveColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${collection.uploaderName}（点击查看主页） · 共 ${collection.parts.size} P · ${collection.bvid}",
                            color = BiliWaveColors.AccentPrimary,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable {
                                state.openUploaderSpace(collection.uploaderMid, collection.uploaderName)
                            },
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    displayParts.firstOrNull()?.let { first ->
                                        state.playTrack(first, displayParts)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BiliWaveColors.AccentPrimary,
                                    contentColor = Color.Black,
                                ),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("播放全部", fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { state.reversePartsOrder = !state.reversePartsOrder },
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.SwapVert,
                                    contentDescription = null,
                                    tint = BiliWaveColors.TextPrimary,
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (state.reversePartsOrder) "倒序" else "正序",
                                    color = BiliWaveColors.TextPrimary,
                                )
                            }
                            OutlinedButton(
                                onClick = { state.playlistPickerTracks = displayParts },
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = null,
                                    tint = BiliWaveColors.TextPrimary,
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("加入歌单", color = BiliWaveColors.TextPrimary)
                            }
                            OutlinedButton(
                                onClick = { state.downloadTracksOffline(displayParts) },
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = BiliWaveColors.TextPrimary,
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("离线缓存", color = BiliWaveColors.TextPrimary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (collection.seasonEpisodes.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = !showSeasonList,
                            onClick = { showSeasonList = false },
                            label = { Text("当前分P (${collection.parts.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BiliWaveColors.AccentPrimary.copy(alpha = 0.18f),
                                selectedLabelColor = BiliWaveColors.AccentPrimary,
                                containerColor = BiliWaveColors.SurfaceElevated,
                                labelColor = BiliWaveColors.TextSecondary,
                            ),
                        )
                        FilterChip(
                            selected = showSeasonList,
                            onClick = { showSeasonList = true },
                            label = { Text("${collection.seasonTitle ?: "所属合集"} (${collection.seasonEpisodes.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BiliWaveColors.AccentPrimary.copy(alpha = 0.18f),
                                selectedLabelColor = BiliWaveColors.AccentPrimary,
                                containerColor = BiliWaveColors.SurfaceElevated,
                                labelColor = BiliWaveColors.TextSecondary,
                            ),
                        )
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(displayParts, key = { "${it.bvid}_${it.cid}" }) { part ->
                        val isDownloaded = state.offlineTracks.any { it.bvid == part.bvid && it.cid == part.cid }
                        val isDownloading = state.downloadingCids.contains(part.cid)
                        val downloadPercent = state.downloadProgressMap[part.cid] ?: 0f
                        val savedPosMs = state.activeDetailProgressMap[part.cid] ?: 0L
                        PartRow(
                            part = part,
                            isCurrent = currentPlayingCid == part.cid,
                            isDownloaded = isDownloaded,
                            isDownloading = isDownloading,
                            downloadPercent = downloadPercent,
                            savedPositionMs = savedPosMs,
                            onDownload = { state.downloadTracksOffline(listOf(part)) },
                            onClick = { state.playTrack(part, displayParts) },
                        )
                    }
                }
            }
        }
    }

    state.playlistPickerTracks?.let { tracksToAdd ->
        AlertDialog(
            onDismissRequest = { state.playlistPickerTracks = null },
            containerColor = BiliWaveColors.SurfaceElevated,
            title = { Text("添加到本地歌单", color = BiliWaveColors.TextPrimary) },
            text = {
                if (state.localPlaylists.isEmpty()) {
                    Text("暂无本地歌单，请先在「曲库」页面新建", color = BiliWaveColors.TextSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.localPlaylists.forEach { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BiliWaveColors.SurfaceHover)
                                    .clickable { state.addTracksToPlaylist(playlist.id, tracksToAdd) }
                                    .padding(12.dp),
                            ) {
                                Text(playlist.name, color = BiliWaveColors.TextPrimary, fontSize = 14.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { state.playlistPickerTracks = null }) {
                    Text("关闭", color = BiliWaveColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun PartRow(
    part: BiliAudioTrack,
    isCurrent: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    downloadPercent: Float,
    savedPositionMs: Long,
    onDownload: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isCurrent) BiliWaveColors.SurfaceHover else BiliWaveColors.SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "P${part.pageIndex}",
            color = if (isCurrent) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.width(42.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = part.partTitle ?: part.title,
                color = if (isCurrent) BiliWaveColors.AccentPrimary else BiliWaveColors.TextPrimary,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (savedPositionMs > 5000L) {
                Text(
                    text = "已播至 ${formatDurationMs(savedPositionMs)}",
                    color = BiliWaveColors.AccentPrimary,
                    fontSize = 11.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        if (isCurrent) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = "播放中",
                tint = BiliWaveColors.AccentPrimary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        when {
            isDownloading -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${downloadPercent.toInt()}%",
                    color = BiliWaveColors.AccentPrimary,
                    fontSize = 11.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Spacer(modifier = Modifier.width(4.dp))
                CircularProgressIndicator(
                    color = BiliWaveColors.AccentPrimary,
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
            }
            isDownloaded -> Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "已缓存",
                tint = BiliWaveColors.AccentPrimary,
                modifier = Modifier.size(18.dp),
            )
            else -> IconButton(onClick = onDownload, modifier = Modifier.size(24.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "离线缓存",
                    tint = BiliWaveColors.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatDurationMs(part.durationMs),
            color = BiliWaveColors.TextSecondary,
            fontSize = 12.sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}
