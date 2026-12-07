package com.biliwave.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.biliwave.app.state.BiliWaveAppState
import com.biliwave.app.state.formatDurationSec
import com.biliwave.app.state.formatPlayCount
import com.biliwave.app.theme.BiliWaveColors
import com.biliwave.core.model.BiliSearchVideoItem

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(state: BiliWaveAppState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BiliWaveColors.BackgroundPrimary)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text(
            text = "搜索 B站音频",
            color = BiliWaveColors.TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { state.searchQuery = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = {
                    Text(
                        "输入关键词、BV号、av号或 B站分享链接",
                        color = BiliWaveColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = BiliWaveColors.TextSecondary)
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { state.searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清空", tint = BiliWaveColors.TextSecondary)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { state.submitSearch() }),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = BiliWaveColors.SurfaceElevated,
                    unfocusedContainerColor = BiliWaveColors.SurfaceElevated,
                    focusedBorderColor = BiliWaveColors.AccentPrimary,
                    unfocusedBorderColor = BiliWaveColors.DividerSubtle,
                    focusedTextColor = BiliWaveColors.TextPrimary,
                    unfocusedTextColor = BiliWaveColors.TextPrimary,
                ),
            )
            Button(
                onClick = { state.submitSearch() },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BiliWaveColors.AccentPrimary,
                    contentColor = Color.Black,
                ),
                modifier = Modifier.height(52.dp),
            ) {
                Text("搜索", fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilterChip(
                selected = state.onlyMusicZone,
                onClick = {
                    state.onlyMusicZone = !state.onlyMusicZone
                    if (state.searchQuery.isNotBlank()) state.submitSearch()
                },
                label = { Text("仅看音乐区") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BiliWaveColors.AccentPrimary.copy(alpha = 0.18f),
                    selectedLabelColor = BiliWaveColors.AccentPrimary,
                    containerColor = BiliWaveColors.SurfaceElevated,
                    labelColor = BiliWaveColors.TextSecondary,
                ),
            )
            Text(
                text = "支持直接粘贴 BV1... 直达分P列表",
                color = BiliWaveColors.TextSecondary,
                fontSize = 12.sp,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            state.isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BiliWaveColors.AccentPrimary)
                }
            }
            state.searchError != null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = state.searchError ?: "",
                        color = BiliWaveColors.AccentPrimary,
                    )
                }
            }
            state.searchResults.isEmpty() -> {
                if (state.searchHistory.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "最近搜索",
                                color = BiliWaveColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            TextButton(onClick = { state.clearSearchHistory() }) {
                                Text("清空", color = BiliWaveColors.TextSecondary, fontSize = 12.sp)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.searchHistory.forEach { keyword ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        state.searchQuery = keyword
                                        state.submitSearch()
                                    },
                                    label = { Text(keyword, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "删除历史",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { state.deleteSearchHistory(keyword) },
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = BiliWaveColors.SurfaceElevated,
                                        labelColor = BiliWaveColors.TextPrimary,
                                    ),
                                )
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "搜一首歌、播客或粘贴 BV 号开始纯音频播放",
                            color = BiliWaveColors.TextSecondary,
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(state.searchResults, key = { "${it.bvid}_${it.aid}" }) { item ->
                        SearchResultRow(
                            item = item,
                            onClick = { state.openCollectionDetail(item.bvid) },
                        )
                    }
                    if (state.hasMoreSearchResults || state.isLoadingMoreSearch) {
                        item(key = "search_load_more") {
                            LaunchedEffect(state.searchResults.size) {
                                state.loadMoreSearchResults()
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (state.isLoadingMoreSearch) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                        color = BiliWaveColors.AccentPrimary,
                                    )
                                } else {
                                    TextButton(onClick = { state.loadMoreSearchResults() }) {
                                        Text("加载更多", color = BiliWaveColors.AccentPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    item: BiliSearchVideoItem,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BiliWaveColors.SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 96.dp, height = 60.dp)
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
            Spacer(modifier = Modifier.height(4.dp))
            val playText = formatPlayCount(item.playCount)
            val meta = buildString {
                append(item.author)
                if (playText.isNotEmpty()) append(" · $playText 播放")
                append(" · ${item.bvid}")
            }
            Text(
                text = meta,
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
