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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.biliwave.app.state.formatDurationSec
import com.biliwave.app.state.formatPlayCount
import com.biliwave.app.theme.BiliWaveColors

@Composable
fun UploaderScreen(state: BiliWaveAppState) {
    val profile = state.activeUploaderProfile
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BiliWaveColors.BackgroundPrimary)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { state.closeUploaderSpace() }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = BiliWaveColors.TextPrimary,
                )
            }
            if (profile != null && profile.faceUrl.isNotBlank()) {
                AsyncImage(
                    model = profile.faceUrl,
                    contentDescription = profile.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(CircleShape),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = BiliWaveColors.TextSecondary,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(BiliWaveColors.SurfaceElevated)
                        .padding(8.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile?.name?.ifBlank { state.activeUploaderName } ?: state.activeUploaderName.ifBlank { "UP 主音频主页" },
                    color = BiliWaveColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                val sub = profile?.sign?.takeIf { it.isNotBlank() } ?: "UID: ${state.activeUploaderMid ?: ""}"
                Text(
                    text = sub,
                    color = BiliWaveColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("pubdate" to "最新发布", "click" to "最多播放").forEach { (key, label) ->
                FilterChip(
                    selected = state.uploaderSortOrder == key,
                    onClick = { state.switchUploaderSort(key) },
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

        Spacer(modifier = Modifier.height(10.dp))

        when {
            state.isLoadingUploader -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BiliWaveColors.AccentPrimary)
                }
            }
            state.uploaderError != null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(state.uploaderError ?: "", color = BiliWaveColors.AccentPrimary)
                }
            }
            state.uploaderVideos.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("暂无投稿内容", color = BiliWaveColors.TextSecondary)
                }
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(state.uploaderVideos.size) { index ->
                        val item = state.uploaderVideos[index]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(BiliWaveColors.SurfaceElevated)
                                .clickable {
                                    state.closeUploaderSpace()
                                    state.openCollectionDetail(item.bvid)
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 88.dp, height = 56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BiliWaveColors.SurfaceHover),
                            ) {
                                AsyncImage(
                                    model = item.coverUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        text = formatDurationSec(item.durationSec),
                                        color = BiliWaveColors.TextPrimary,
                                        fontSize = 10.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = BiliWaveColors.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                val playText = formatPlayCount(item.playCount)
                                Text(
                                    text = if (playText.isNotEmpty()) "$playText 播放 · ${item.bvid}" else item.bvid,
                                    color = BiliWaveColors.TextSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = BiliWaveColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }
}
