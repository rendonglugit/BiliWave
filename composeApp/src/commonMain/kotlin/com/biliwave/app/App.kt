package com.biliwave.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import com.biliwave.app.navigation.TopLevelDestination
import com.biliwave.app.state.BiliWaveAppState
import com.biliwave.app.theme.BiliWaveColors
import com.biliwave.app.theme.BiliWaveTheme
import com.biliwave.app.ui.screens.FullPlayerScreen
import com.biliwave.app.ui.screens.HomeScreen
import com.biliwave.app.ui.screens.LibraryScreen
import com.biliwave.app.ui.screens.MediaDetailScreen
import com.biliwave.app.ui.screens.ProfileScreen
import com.biliwave.app.ui.screens.SearchScreen
import com.biliwave.app.ui.screens.UploaderScreen
import com.biliwave.app.ui.shell.AdaptiveShell
import com.biliwave.core.network.createBiliHttpClient

@Composable
fun App(externalState: BiliWaveAppState? = null) {
    setSingletonImageLoaderFactory { context ->
        ImageLoader.Builder(context)
            .components {
                add(KtorNetworkFetcherFactory(httpClient = { createBiliHttpClient() }))
            }
            .build()
    }
    BiliWaveTheme {
        val scope = rememberCoroutineScope()
        val appState = externalState ?: remember { BiliWaveAppState(scope = scope) }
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
}

@Composable
private fun PlaceholderPage(label: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, color = BiliWaveColors.TextSecondary)
    }
}
