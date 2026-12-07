package com.biliwave.core.player

import android.content.Context
import android.content.Intent
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

internal object BiliWaveMediaSessionHolder {
    @Volatile
    var player: Player? = null

    @Volatile
    private var audioPlayer: AndroidAudioPlayer? = null

    fun getOrCreateAudioPlayer(context: Context): AndroidAudioPlayer {
        audioPlayer?.let { return it }
        return synchronized(this) {
            audioPlayer ?: AndroidAudioPlayer(context.applicationContext).also {
                audioPlayer = it
                player = it.exoPlayer
            }
        }
    }
}

/**
 * Android 媒体前台服务：支持锁屏控制、通知栏控件与后台保活
 */
class BiliWavePlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = BiliWaveMediaSessionHolder.player
            ?: BiliWaveMediaSessionHolder.getOrCreateAudioPlayer(applicationContext).exoPlayer
        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}
