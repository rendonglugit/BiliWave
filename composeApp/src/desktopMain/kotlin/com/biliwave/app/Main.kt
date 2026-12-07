package com.biliwave.app

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.biliwave.app.state.BiliWaveAppState
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Taskbar
import javax.imageio.ImageIO

fun main() {
    applyDockIcon()
    application {
        val scope = rememberCoroutineScope()
        val appState = remember { BiliWaveAppState(scope = scope) }
        val playback by appState.playbackState.collectAsState()
        var isWindowVisible by remember { mutableStateOf(true) }
        val windowIcon = remember { loadDesktopIconPainter() }

        Tray(
            icon = windowIcon ?: TrayIconPainter,
        tooltip = playback.currentTrack?.let { "${it.partTitle ?: it.title} - ${it.uploaderName}" } ?: "BiliWave",
        onAction = { isWindowVisible = true },
        menu = {
            Item(if (isWindowVisible) "隐藏主窗口" else "显示主窗口") {
                isWindowVisible = !isWindowVisible
            }
            Separator()
            Item(if (playback.isPlaying) "暂停播放" else "继续播放") {
                appState.togglePlayPause()
            }
            Item("上一首") { appState.playPrevious() }
            Item("下一首") { appState.playNext() }
            Separator()
            Item("退出 BiliWave") {
                appState.dispose()
                exitApplication()
            }
        },
    )

    if (isWindowVisible) {
        Window(
            onCloseRequest = { isWindowVisible = false },
            title = "BiliWave",
            icon = windowIcon,
            state = rememberWindowState(width = 1120.dp, height = 740.dp),
            onKeyEvent = { event ->
                if (event.type != KeyEventType.KeyDown) return@Window false
                val cmdOrCtrl = event.isMetaPressed || event.isCtrlPressed
                when {
                    event.key == Key.Spacebar -> {
                        appState.togglePlayPause()
                        true
                    }
                    event.key == Key.DirectionLeft && cmdOrCtrl -> {
                        appState.playPrevious()
                        true
                    }
                    event.key == Key.DirectionRight && cmdOrCtrl -> {
                        appState.playNext()
                        true
                    }
                    event.key == Key.DirectionLeft -> {
                        appState.seekBy(-10_000L)
                        true
                    }
                    event.key == Key.DirectionRight -> {
                        appState.seekBy(10_000L)
                        true
                    }
                    event.key == Key.Escape && appState.canNavigateBack -> {
                        appState.handleBackPress()
                    }
                    else -> false
                }
            },
        ) {
            App(externalState = appState)
        }
    }
    }
}

private fun applyDockIcon() {
    runCatching {
        if (!Taskbar.isTaskbarSupported()) return
        val taskbar = Taskbar.getTaskbar()
        if (!taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) return
        val stream = object {}.javaClass.getResourceAsStream("/biliwave_icon.png") ?: return
        stream.use { input ->
            ImageIO.read(input)?.let { taskbar.iconImage = it }
        }
    }
}

private fun loadDesktopIconPainter(): Painter? {
    return runCatching {
        val stream = object {}.javaClass.getResourceAsStream("/biliwave_icon.png") ?: return null
        val bytes = stream.use { it.readBytes() }
        BitmapPainter(SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap())
    }.getOrNull()
}

private object TrayIconPainter : Painter() {
    override val intrinsicSize = Size(32f, 32f)
    override fun DrawScope.onDraw() {
        drawCircle(color = Color(0xFF141418))
        drawCircle(color = Color(0xFFFB7299), radius = size.minDimension * 0.28f)
    }
}
