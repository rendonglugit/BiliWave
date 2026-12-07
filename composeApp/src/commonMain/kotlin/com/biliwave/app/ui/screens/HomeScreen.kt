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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
fun HomeScreen(state: BiliWaveAppState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BiliWaveColors.BackgroundPrimary)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "发现 · 音乐热榜",
                    color = BiliWaveColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "B站音乐区实时热门（支持游客与登录态）",
                    color = BiliWaveColors.TextSecondary,
                    fontSize = 12.sp,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.discoverItems.isNotEmpty()) {
                    Button(
                        onClick = {
                            val randomItem = state.discoverItems.random()
                            state.openCollectionDetail(randomItem.bvid)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BiliWaveColors.AccentPrimary,
                            contentColor = Color.Black,
                        ),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("漫游", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                IconButton(onClick = { state.loadDiscoverFeed() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "刷新", tint = BiliWaveColors.TextPrimary)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when {
            state.isLoadingDiscover -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BiliWaveColors.AccentPrimary)
                }
            }
            state.discoverError != null && state.discoverItems.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(state.discoverError ?: "加载失败", color = BiliWaveColors.AccentPrimary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { state.loadDiscoverFeed() }) {
                            Text("重试")
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(state.discoverItems.size) { index ->
                        val item = state.discoverItems[index]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(BiliWaveColors.SurfaceElevated)
                                .clickable { state.openCollectionDetail(item.bvid) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${index + 1}",
                                color = if (index < 3) BiliWaveColors.AccentPrimary else BiliWaveColors.TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.width(26.dp),
                            )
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
                                    text = if (playText.isNotEmpty()) "${item.author} · $playText 播放" else item.author,
                                    color = BiliWaveColors.TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "打开详情",
                                tint = BiliWaveColors.TextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}
