package com.biliwave.core.player

import com.biliwave.core.model.BiliAudioStream
import com.biliwave.core.model.BiliAudioTrack
import com.biliwave.core.model.PlaybackState
import com.biliwave.core.model.RepeatMode
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerItemStatusReadyToPlay
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.duration
import platform.AVFoundation.pause
import platform.AVFoundation.playImmediatelyAtRate
import platform.AVFoundation.rate
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVFoundation.setVolume
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.NSURL
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.MediaPlayer.MPRemoteCommandCenter
import platform.MediaPlayer.MPRemoteCommandHandlerStatusSuccess

/**
 * iOS 端基于 AVPlayer + AVAudioSession + MPNowPlayingInfoCenter 的纯音频播放器。
 * 通过 AVURLAssetHTTPHeaderFieldsKey 注入 B 站 Referer / User-Agent，支持锁屏控制与后台播放。
 */
@OptIn(ExperimentalForeignApi::class)
class IosAudioPlayer : AudioPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()
    private val _trackCompleted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val trackCompleted: SharedFlow<Unit> = _trackCompleted.asSharedFlow()

    private val avPlayer = AVPlayer()
    private var positionJob: Job? = null
    private val pendingBackupUrls = ArrayDeque<String>()

    init {
        configureAudioSession()
        configureRemoteCommands()
    }

    override suspend fun play(track: BiliAudioTrack, stream: BiliAudioStream, startPositionMs: Long) {
        pendingBackupUrls.clear()
        pendingBackupUrls.addAll(stream.backupUrls)
        _state.value = _state.value.copy(
            currentTrack = track,
            isPlaying = true,
            isBuffering = true,
            positionMs = startPositionMs,
            durationMs = track.durationMs,
            activeQualityLabel = "${stream.bitrateKbps}K",
            errorMessage = null,
        )
        prepareAndPlayUrl(track, stream.url, startPositionMs)
    }

    private fun prepareAndPlayUrl(track: BiliAudioTrack, url: String, startPositionMs: Long) {
        val nsUrl = if (url.startsWith("http", ignoreCase = true)) {
            NSURL.URLWithString(url)
        } else {
            NSURL.fileURLWithPath(url)
        } ?: return
        val headers = mapOf<Any?, Any?>(
            "Referer" to BILI_REFERER,
            "User-Agent" to BILI_USER_AGENT,
        )
        val options = mapOf<Any?, Any?>(
            "AVURLAssetHTTPHeaderFieldsKey" to headers,
        )
        val asset = AVURLAsset.URLAssetWithURL(nsUrl, options = options)
        val item = AVPlayerItem.playerItemWithAsset(asset)

        avPlayer.replaceCurrentItemWithPlayerItem(item)
        if (startPositionMs > 0L) {
            val targetTime = CMTimeMakeWithSeconds(startPositionMs / 1000.0, preferredTimescale = 1000)
            avPlayer.seekToTime(targetTime)
        }
        avPlayer.playImmediatelyAtRate(_state.value.playbackSpeed)
        updateNowPlayingInfo()
        startPositionTicker()
    }

    override fun pause() {
        avPlayer.pause()
        _state.value = _state.value.copy(isPlaying = false)
        stopPositionTicker()
        updateNowPlayingInfo()
    }

    override fun resume() {
        avPlayer.playImmediatelyAtRate(_state.value.playbackSpeed)
        _state.value = _state.value.copy(isPlaying = true)
        updateNowPlayingInfo()
        startPositionTicker()
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        val targetTime = CMTimeMakeWithSeconds(clamped / 1000.0, preferredTimescale = 1000)
        avPlayer.seekToTime(targetTime)
        _state.value = _state.value.copy(positionMs = clamped)
        updateNowPlayingInfo()
    }

    override fun setPlaybackSpeed(speed: Float) {
        _state.value = _state.value.copy(playbackSpeed = speed)
        if (_state.value.isPlaying) {
            avPlayer.playImmediatelyAtRate(speed)
        }
        updateNowPlayingInfo()
    }

    override fun setRepeatMode(mode: RepeatMode) {
        _state.value = _state.value.copy(repeatMode = mode)
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        avPlayer.setVolume(clamped)
        _state.value = _state.value.copy(volume = clamped)
    }

    override fun release() {
        stopPositionTicker()
        avPlayer.pause()
        avPlayer.replaceCurrentItemWithPlayerItem(null)
        scope.cancel()
    }

    private fun configureAudioSession() {
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryPlayback, error = null)
        session.setActive(true, error = null)
    }

    private fun configureRemoteCommands() {
        val center = MPRemoteCommandCenter.sharedCommandCenter()
        center.playCommand.addTargetWithHandler {
            resume()
            MPRemoteCommandHandlerStatusSuccess
        }
        center.pauseCommand.addTargetWithHandler {
            pause()
            MPRemoteCommandHandlerStatusSuccess
        }
        center.togglePlayPauseCommand.addTargetWithHandler {
            if (_state.value.isPlaying) pause() else resume()
            MPRemoteCommandHandlerStatusSuccess
        }
    }

    private fun updateNowPlayingInfo() {
        val current = _state.value
        val track = current.currentTrack ?: return
        val info = mapOf<Any?, Any?>(
            MPMediaItemPropertyTitle to (track.partTitle ?: track.title),
            MPMediaItemPropertyArtist to track.uploaderName,
            MPMediaItemPropertyPlaybackDuration to (current.durationMs / 1000.0),
            MPNowPlayingInfoPropertyElapsedPlaybackTime to (current.positionMs / 1000.0),
            MPNowPlayingInfoPropertyPlaybackRate to if (current.isPlaying) current.playbackSpeed.toDouble() else 0.0,
        )
        MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = info
    }

    private fun startPositionTicker() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (isActive && _state.value.isPlaying) {
                val item = avPlayer.currentItem
                if (item?.status == AVPlayerItemStatusFailed) {
                    val backup = pendingBackupUrls.removeFirstOrNull()
                    val current = _state.value.currentTrack
                    if (backup != null && current != null) {
                        prepareAndPlayUrl(current, backup, _state.value.positionMs)
                        return@launch
                    }
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "播放失败: ${item.error?.localizedDescription ?: "未知错误"}",
                    )
                    break
                }
                val isReady = item?.status == AVPlayerItemStatusReadyToPlay
                val sec = CMTimeGetSeconds(avPlayer.currentTime())
                val durSec = item?.duration?.let { CMTimeGetSeconds(it) } ?: Double.NaN
                val posMs = if (!sec.isNaN() && sec >= 0.0) (sec * 1000.0).toLong() else _state.value.positionMs
                val durMs = if (!durSec.isNaN() && durSec > 0.0) (durSec * 1000.0).toLong() else _state.value.durationMs
                _state.value = _state.value.copy(
                    positionMs = posMs,
                    durationMs = durMs,
                    isBuffering = !isReady,
                    isPlaying = avPlayer.rate > 0f || !isReady,
                )
                if (isReady && avPlayer.rate == 0f && durMs > 0L && posMs >= durMs - 400L) {
                    _trackCompleted.tryEmit(Unit)
                    break
                }
                delay(500L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionJob?.cancel()
        positionJob = null
    }

    private companion object {
        const val BILI_REFERER = "https://www.bilibili.com/"
        const val BILI_USER_AGENT =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"
    }
}
