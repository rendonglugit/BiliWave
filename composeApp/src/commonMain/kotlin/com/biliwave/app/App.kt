package com.biliwave.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.network.ktor3.KtorNetworkFetcherFactory
import com.biliwave.app.navigation.TopLevelDestination
import com.biliwave.app.state.BiliWaveAppState
import com.biliwave.app.theme.BiliWaveColors
import com.biliwave.app.theme.BiliWaveTheme
import com.biliwave.app.ui.components.PlatformBackHandler
import com.biliwave.app.ui.screens.FullPlayerScreen
import com.biliwave.app.ui.screens.HomeScreen
import com.biliwave.app.ui.screens.LibraryScreen
import com.biliwave.app.ui.screens.MediaDetailScreen
import com.biliwave.app.ui.screens.ProfileScreen
import com.biliwave.app.ui.screens.SearchScreen
import com.biliwave.app.ui.screens.UploaderScreen
import com.biliwave.app.ui.shell.AdaptiveShell

@Composable
fun App(externalState: BiliWaveAppState? = null) {
    val scope = rememberCoroutineScope()
    val appState = externalState ?: remember { BiliWaveAppState(scope = scope) }

    if (externalState == null) {
        DisposableEffect(appState) {
            onDispose {
                appState.dispose()
            }
        }
    }

    val platformContext = LocalPlatformContext.current
    LaunchedEffect(appState) {
        SingletonImageLoader.setSafe {
            ImageLoader.Builder(platformContext)
                .components {
                    add(KtorNetworkFetcherFactory(httpClient = { appState.httpClient }))
                }
                .build()
        }
    }

    BiliWaveTheme {
        BiliWaveRootContent(appState = appState)
    }
}

@Composable
private fun BiliWaveRootContent(appState: BiliWaveAppState) {
    val playback by appState.uiPlaybackState.collectAsState()

    PlatformBackHandler(enabled = appState.canNavigateBack) {
        appState.handleBackPress()
    }

    if (appState.isFullPlayerVisible) {
        FullPlayerScreen(
            state = appState,
            playback = playback,
            onClose = { appState.isFullPlayerVisible = false },
        )
    } else {
        AdaptiveShell(
            appState = appState,
            playback = playback,
        ) {
            when {
                appState.activeUploaderMid != null -> UploaderScreen(state = appState)
                appState.activeDetailBvid != null -> MediaDetailScreen(
                    state = appState,
                    currentPlayingCid = playback.currentTrack?.cid,
                )
                else -> when (appState.selectedDestination) {
                    TopLevelDestination.SEARCH -> SearchScreen(state = appState)
                    TopLevelDestination.HOME -> HomeScreen(state = appState)
                    TopLevelDestination.LIBRARY -> LibraryScreen(state = appState)
                    TopLevelDestination.PROFILE -> ProfileScreen(state = appState)
                }
            }
        }
    }

    appState.playlistPickerTracks?.let { tracksToAdd ->
        AlertDialog(
            onDismissRequest = { appState.playlistPickerTracks = null },
            containerColor = BiliWaveColors.SurfaceElevated,
            title = { Text("添加到本地歌单", color = BiliWaveColors.TextPrimary) },
            text = {
                if (appState.localPlaylists.isEmpty()) {
                    Text("暂无本地歌单，请先在「曲库」页面新建", color = BiliWaveColors.TextSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        appState.localPlaylists.forEach { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BiliWaveColors.SurfaceHover)
                                    .clickable { appState.addTracksToPlaylist(playlist.id, tracksToAdd) }
                                    .padding(12.dp),
                            ) {
                                Text(playlist.name, color = BiliWaveColors.TextPrimary, fontSize = 14.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { appState.playlistPickerTracks = null }) {
                    Text("关闭", color = BiliWaveColors.TextSecondary)
                }
            },
        )
    }
}
