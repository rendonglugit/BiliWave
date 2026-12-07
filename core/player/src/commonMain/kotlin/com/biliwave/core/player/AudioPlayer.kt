package com.biliwave.core.player

import com.biliwave.core.model.BiliAudioStream
import com.biliwave.core.model.BiliAudioTrack
import com.biliwave.core.model.PlaybackState
import com.biliwave.core.model.RepeatMode
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 跨平台统一音频播放器抽象接口。
 * - Android: Media3 ExoPlayer + MediaSessionService
 * - iOS: AVPlayer (+ 按需本地代理处理 m4s/FLAC/Referer)
 * - Desktop: libmpv / vlcj
 */
interface AudioPlayer {
    val state: StateFlow<PlaybackState>
    val trackCompleted: SharedFlow<Unit>

    suspend fun play(track: BiliAudioTrack, stream: BiliAudioStream, startPositionMs: Long = 0L)
    fun pause()
    fun resume()
    fun seekTo(positionMs: Long)
    fun setPlaybackSpeed(speed: Float)
    fun setRepeatMode(mode: RepeatMode)
    fun setVolume(volume: Float)
    fun release()
}
