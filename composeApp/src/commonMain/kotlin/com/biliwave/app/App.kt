package com.biliwave.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import com.biliwave.app.navigation.TopLevelDestination
import com.biliwave.app.state.BiliWaveAppState
import com.biliwave.app.theme.BiliWaveTheme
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

    setSingletonImageLoaderFactory { context ->
        ImageLoader.Builder(context)
            .components {
                add(KtorNetworkFetcherFactory(httpClient = { appState.httpClient }))
            }
            .build()
    }

    BiliWaveTheme {
        BiliWaveRootContent(appState = appState)
    }
}

@Composable
private fun BiliWaveRootContent(appState: BiliWaveAppState) {
    val playback by appState.playbackState.collectAsState()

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
}
