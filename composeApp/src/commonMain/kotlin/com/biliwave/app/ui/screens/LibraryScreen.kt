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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import com.biliwave.app.state.formatDurationSec
import com.biliwave.app.theme.BiliWaveColors
import com.biliwave.core.model.BiliAudioTrack

@Composable
fun LibraryScreen(state: BiliWaveAppState) {
    var selectedTab by remember { mutableStateOf(0) } // 0: 本地歌单, 1: B站收藏夹
    var isNewPlaylistDialogVisible by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BiliWaveColors.BackgroundPrimary)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "我的曲库",
                color = BiliWaveColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (selectedTab == 0 && state.selectedPlaylistId == null) {
                Button(
                    onClick = { isNewPlaylistDialogVisible = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BiliWaveColors.AccentPrimary,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("新建歌单", fontWeight = FontWeight.SemiBold)
                }
            } else if (selectedTab == 1 && state.userSession != null && state.selectedFavFolder == null) {
                IconButton(onClick = { state.refreshFavFolders() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "刷新收藏夹", tint = BiliWaveColors.TextPrimary)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("本地歌单", "B站收藏夹", "离线缓存", "最近播放").forEachIndexed { idx, label ->
                FilterChip(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    label = { Text(label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BiliWaveColors.AccentPrimary.copy(alpha = 0.18f),
                        selectedLabelColor = BiliWaveColors.AccentPrimary,
                        containerColor = BiliWaveColors.SurfaceElevated,
                        labelColor = BiliWaveColors.TextSecondary,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (selectedTab) {
            0 -> LocalPlaylistsTab(state = state)
            1 -> BiliFavFoldersTab(state = state)
            2 -> OfflineCacheTab(state = state)
            else -> RecentPlaysTab(state = state)
        }
    }

    if (isNewPlaylistDialogVisible) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { isNewPlaylistDialogVisible = false },
            containerColor = BiliWaveColors.SurfaceElevated,
            title = { Text("新建本地歌单", color = BiliWaveColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("输入歌单名称", color = BiliWaveColors.TextSecondary) },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    state.createLocalPlaylist(name)
                    isNewPlaylistDialogVisible = false
                }) {
                    Text("创建", color = BiliWaveColors.AccentPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { isNewPlaylistDialogVisible = false }) {
                    Text("取消", color = BiliWaveColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun LocalPlaylistsTab(state: BiliWaveAppState) {
    val activePlaylistId = state.selectedPlaylistId
    if (activePlaylistId != null) {
        val playlistName = state.localPlaylists.firstOrNull { it.id == activePlaylistId }?.name ?: "歌单详情"
        val tracks = state.selectedPlaylistTracks.map { entity ->
            BiliAudioTrack(
                bvid = entity.bvid,
                aid = entity.aid,
                cid = entity.cid,
                pageIndex = entity.pageIndex,
                title = entity.title,
                partTitle = entity.partTitle,
                uploaderName = entity.uploaderName,
                uploaderMid = entity.uploaderMid,
                coverUrl = entity.coverUrl,
                durationMs = entity.durationMs,
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { state.closeLocalPlaylist() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = BiliWaveColors.TextPrimary)
                }
                Text(playlistName, color = BiliWaveColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.weight(1f))
                if (tracks.isNotEmpty()) {
                    Button(
                        onClick = { state.playTrack(tracks.first(), tracks) },
                        colors = ButtonDefaults.buttonColors(containerColor = BiliWaveColors.AccentPrimary, contentColor = Color.Black),
                    ) {
                        Text("播放全部", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (tracks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("歌单暂无曲目，可在分P详情页添加", color = BiliWaveColors.TextSecondary)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tracks, key = { "${it.bvid}_${it.cid}" }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(BiliWaveColors.SurfaceElevated)
                                .clickable { state.playTrack(track, tracks) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.partTitle ?: track.title, color = BiliWaveColors.TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.uploaderName, color = BiliWaveColors.TextSecondary, fontSize = 12.sp)
                            }
                            Text(
                                text = formatDurationMs(track.durationMs),
                                color = BiliWaveColors.TextSecondary,
                                fontSize = 12.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                            IconButton(onClick = { state.removeTrackFromPlaylist(activePlaylistId, track.bvid, track.cid) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "移出歌单", tint = BiliWaveColors.TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
        return
    }

    var renamingPlaylistId by remember { mutableStateOf<Long?>(null) }
    var renameInput by remember { mutableStateOf("") }

    if (state.localPlaylists.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("还没有本地歌单，点击右上角新建一个吧", color = BiliWaveColors.TextSecondary)
        }
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(state.localPlaylists, key = { it.id }) { playlist ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BiliWaveColors.SurfaceElevated)
                        .clickable { state.openLocalPlaylist(playlist.id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = BiliWaveColors.AccentPrimary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = playlist.name,
                        color = BiliWaveColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = {
                        renamingPlaylistId = playlist.id
                        renameInput = playlist.name
                    }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "重命名", tint = BiliWaveColors.TextSecondary)
                    }
                    IconButton(onClick = { state.deleteLocalPlaylist(playlist.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "删除", tint = BiliWaveColors.TextSecondary)
                    }
                }
            }
        }
    }

    renamingPlaylistId?.let { targetId ->
        AlertDialog(
            onDismissRequest = { renamingPlaylistId = null },
            containerColor = BiliWaveColors.SurfaceElevated,
            title = { Text("重命名歌单", color = BiliWaveColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    state.renameLocalPlaylist(targetId, renameInput)
                    renamingPlaylistId = null
                }) {
                    Text("保存", color = BiliWaveColors.AccentPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingPlaylistId = null }) {
                    Text("取消", color = BiliWaveColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun BiliFavFoldersTab(state: BiliWaveAppState) {
    if (state.userSession == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("登录后即可同步查看你的 B站个人收藏夹", color = BiliWaveColors.TextSecondary)
        }
        return
    }

    val activeFolder = state.selectedFavFolder
    if (activeFolder != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { state.closeFavFolder() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = BiliWaveColors.TextPrimary)
                }
                Text(
                    text = activeFolder.title,
                    color = BiliWaveColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (state.favMedias.isNotEmpty()) {
                    TextButton(onClick = { state.exportFavFolderToLocalPlaylist(activeFolder, state.favMedias) }) {
                        Text("转存歌单", color = BiliWaveColors.AccentPrimary, fontSize = 12.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (state.isLoadingFavs) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BiliWaveColors.AccentPrimary)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(state.favMedias, key = { it.bvid }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(BiliWaveColors.SurfaceElevated)
                                .clickable { state.openCollectionDetail(item.bvid) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = item.coverUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 84.dp, height = 52.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(BiliWaveColors.SurfaceHover),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, color = BiliWaveColors.TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${item.uploaderName} · ${formatDurationSec(item.durationSec)}",
                                    color = BiliWaveColors.TextSecondary,
                                    fontSize = 12.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = BiliWaveColors.TextSecondary)
                        }
                    }
                }
            }
        }
        return
    }

    if (state.isLoadingFavs) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = BiliWaveColors.AccentPrimary)
        }
    } else if (state.favFolders.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("未获取到收藏夹，请点击右上角刷新", color = BiliWaveColors.TextSecondary)
        }
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(state.favFolders, key = { it.mediaId }) { folder ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BiliWaveColors.SurfaceElevated)
                        .clickable { state.openFavFolder(folder) }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(folder.title, color = BiliWaveColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(
                        text = "${folder.mediaCount} 个内容",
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
private fun OfflineCacheTab(state: BiliWaveAppState) {
    if (state.offlineTracks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("暂无离线缓存音频，可在分P详情页点击「离线缓存」", color = BiliWaveColors.TextSecondary)
        }
        return
    }

    val tracks = state.offlineTracks.map { entity ->
        BiliAudioTrack(
            bvid = entity.bvid,
            aid = entity.aid,
            cid = entity.cid,
            pageIndex = entity.pageIndex,
            title = entity.title,
            partTitle = entity.partTitle,
            uploaderName = entity.uploaderName,
            uploaderMid = entity.uploaderMid,
            coverUrl = entity.coverUrl,
            durationMs = entity.durationMs,
        )
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.offlineTracks.size) { index ->
            val entity = state.offlineTracks[index]
            val track = tracks[index]
            val sizeMb = ((entity.fileSizeBytes / 1024.0 / 1024.0) * 10).toInt() / 10.0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(BiliWaveColors.SurfaceElevated)
                    .clickable { state.playTrack(track, tracks) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entity.partTitle ?: entity.title,
                        color = BiliWaveColors.TextPrimary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${entity.uploaderName} · ${entity.bitrateKbps}K · ${sizeMb}MB",
                        color = BiliWaveColors.TextSecondary,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                IconButton(onClick = { state.deleteOfflineTrack(entity) }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "删除缓存", tint = BiliWaveColors.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun RecentPlaysTab(state: BiliWaveAppState) {
    if (state.recentPlays.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("暂无最近播放记录", color = BiliWaveColors.TextSecondary)
        }
        return
    }

    val tracks = state.recentPlays.map { item ->
        BiliAudioTrack(
            bvid = item.bvid,
            aid = item.aid,
            cid = item.cid,
            pageIndex = item.pageIndex,
            title = item.title,
            partTitle = item.partTitle,
            uploaderName = item.uploaderName,
            uploaderMid = item.uploaderMid,
            coverUrl = item.coverUrl,
            durationMs = item.durationMs,
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = { state.clearRecentPlays() }) {
                Text("清空记录", color = BiliWaveColors.TextSecondary, fontSize = 12.sp)
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tracks, key = { "${it.bvid}_${it.cid}" }) { track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BiliWaveColors.SurfaceElevated)
                        .clickable { state.playTrack(track, tracks) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.partTitle ?: track.title,
                            color = BiliWaveColors.TextPrimary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(track.uploaderName, color = BiliWaveColors.TextSecondary, fontSize = 12.sp)
                    }
                    Text(
                        text = formatDurationMs(track.durationMs),
                        color = BiliWaveColors.TextSecondary,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}
